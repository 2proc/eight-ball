package dev.eightball.physics

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Phone motion in screen coordinates: x right, y up, z out of the screen toward the viewer.
 */
data class MotionInput(
    /** Unit vector pointing away from the ground. */
    val up: Vec3 = Vec3(0.0, 0.77, 0.64).normalized(),
    /** Acceleration of the phone itself with gravity removed, m/s². */
    val linearAcceleration: Vec3 = Vec3.Zero,
    /** Rotation rate of the phone, rad/s. */
    val angularVelocity: Vec3 = Vec3.Zero,
)

/** Everything the renderer needs for one frame. */
data class BallPose(
    /** Offset of the ball from its rest position, in ball radii. */
    val ballOffset: Vec3,
    /** Maps ball space to screen space. */
    val ballRotation: Quat,
    /** Die centre in ball space. */
    val diePosition: Vec3,
    /** Maps die space to ball space. */
    val dieRotation: Quat,
    /** Maps screen-space directions into the fixed studio lighting, so highlights stay put as the phone tilts. */
    val lightRotation: Quat,
)

/**
 * The ball and the die floating inside it.
 *
 * The ball's position is in ball radii (one radius is about 5 cm); the die and its chamber use
 * their own units, scaled to fit behind the glass (see [CHAMBER_SCALE]). The ball hangs from the
 * phone on a soft spring, so shaking the phone visibly jostles it, and the die is a rigid
 * icosahedron in a cylindrical chamber of liquid behind the window. The die is slightly lighter
 * than the liquid: in the ball's accelerating frame it is pushed along the phone's specific force
 * (gravity's reaction plus whatever the hand adds, plus the swing of the chamber when the ball
 * turns), slowed by drag, stirred by turbulence after hard shakes, and stopped by the chamber
 * walls through impulses at its 12 vertices. It keeps its own spin when the ball turns, and the
 * liquid lags the turn too, so the shell rotates around it. When it floats against the window,
 * contact torques lay one face flat on the glass; that face is the answer.
 *
 * Not thread safe; the renderer steps it on the GL thread.
 */
class BallSimulation(seed: Long = System.nanoTime()) {

    val die = Icosahedron(DIE_RADIUS)

    private val random = Random(seed)
    private val inertia = 0.2894 * DIE_RADIUS * DIE_RADIUS // solid regular icosahedron, unit mass

    // Ball on its spring, in screen space.
    private var ballOffset = Vec3.Zero
    private var ballVelocity = Vec3.Zero
    private var ballRotation = Quat.Identity
    private var ballSpin = Vec3.Zero // world angular velocity of the ball, screen axes
    private var ballSpinChange = Vec3.Zero
    private var frameSpin = Vec3.Zero // the same two, in ball space
    private var frameSpinChange = Vec3.Zero

    // Die, in ball space.
    private var diePosition = Vec3.Zero
    private var dieVelocity = Vec3.Zero
    private var dieRotation = Quat.Identity
    private var dieSpin = Vec3.Zero

    // Liquid.
    private var liquidSpin = Vec3.Zero // relative to the ball, ball space
    private var turbulence = 0.0
    private var noiseForce = Vec3.Zero
    private var noiseTorque = Vec3.Zero

    private var input = MotionInput()
    private var lightUp = input.up

    private var pendingDrag = Vec3.Zero
    private var dragging = false
    private var dragRate = Vec3.Zero // finger rotation rate this frame
    private var dragSpin = Vec3.Zero // smoothed, carried on as momentum when released

    private var calmTime = 0.0
    private val touchingWindow = BooleanArray(12)
    private var lastTouchTime = -1.0
    private var time = 0.0

    /** Face lying flat against the window, once the die has come to rest; null while it moves. */
    var settledFace: Int? = null
        private set

    /** Called from [step] when a vertex of the die comes down on the window, with a 0–1 strength. */
    var onWindowTouch: ((strength: Double) -> Unit)? = null

    /** Called from [step] when the die settles on a face, or with null when it is disturbed. */
    var onSettledChange: ((face: Int?) -> Unit)? = null

    init {
        placeAtRest(random.nextInt(die.faces.size))
    }

    /** Puts the die flat against the window showing [face], upright, with everything at rest. */
    fun placeAtRest(face: Int) {
        val f = die.faces[face]
        val toWindow = Quat.fromTo(f.normal, Vec3.Z)
        val up = toWindow.rotate(f.up)
        val twist = Quat.fromAxisAngle(Vec3.Z, atan2(up.x, up.y))
        dieRotation = (twist * toWindow).normalized()
        diePosition = Vec3(0.0, 0.0, WINDOW_Z - die.inradius - 1e-4)
        dieVelocity = Vec3.Zero
        dieSpin = Vec3.Zero
        liquidSpin = Vec3.Zero
        turbulence = 0.0
        ballOffset = Vec3.Zero
        ballVelocity = Vec3.Zero
        ballRotation = Quat.Identity
        ballSpin = input.angularVelocity
        settledFace = face
        calmTime = SETTLE_TIME
        die.vertices.forEachIndexed { i, v ->
            touchingWindow[i] = (diePosition + dieRotation.rotate(v)).z > WINDOW_Z - TOUCH_RELEASE
        }
    }

    fun setInput(motion: MotionInput) {
        input = motion
    }

    /** Rotates the ball by a finger drag; [rotation] is a rotation vector in screen space. */
    fun drag(rotation: Vec3) {
        dragging = true
        pendingDrag += rotation
    }

    fun endDrag() {
        dragging = false
    }

    /** A vigorous shake, for when the phone itself can't be shaken (no sensors, accessibility). */
    fun shake() {
        turbulence = 2.0
        dieVelocity += randomUnit() * 1.2
        dieSpin += randomUnit() * 14.0
        ballVelocity += Vec3(randomSign() * 1.4, randomSign() * 0.8, 0.0)
        disturb()
    }

    val pose: BallPose
        get() = BallPose(
            ballOffset = ballOffset,
            ballRotation = ballRotation,
            diePosition = diePosition,
            dieRotation = dieRotation,
            lightRotation = Quat.fromTo(lightUp, REFERENCE_UP),
        )

    /** True when nothing will visibly move until the input changes, so rendering can pause. */
    val isResting: Boolean
        get() = settledFace != null && !dragging && turbulence < 1e-3 &&
            ballOffset.length < 1e-3 && ballVelocity.length < 1e-3 &&
            ballRotation.toRotationVector().length < 1e-3 && (ballSpin - input.angularVelocity).length < 1e-3

    /** Advances by [elapsed] seconds in fixed substeps. */
    fun advance(elapsed: Double) {
        var remaining = elapsed.coerceAtMost(MAX_FRAME_TIME)
        if (remaining <= 0) return
        // Spread the frame's finger movement evenly over its substeps.
        dragRate = pendingDrag / remaining
        pendingDrag = Vec3.Zero
        while (remaining > 1e-9) {
            val dt = minOf(STEP, remaining)
            step(dt)
            remaining -= dt
        }
    }

    fun step(dt: Double) {
        time += dt
        stepBall(dt)
        stepLiquid(dt)
        stepDie(dt)
        repeat(CONTACT_ITERATIONS) { resolveContacts() }
        updateSettled(dt)
        lightUp = (lightUp + (input.up - lightUp) * (1 - exp(-dt / LIGHT_SMOOTHING))).normalized()
    }

    private fun stepBall(dt: Double) {
        // Position: the ball lags the hand's acceleration, then springs back.
        val acceleration = -input.linearAcceleration * HANG_GAIN - ballOffset * HANG_STIFFNESS - ballVelocity * HANG_DAMPING
        ballVelocity += acceleration * dt
        ballOffset = (ballOffset + ballVelocity * dt).clampLength(MAX_OFFSET)

        // Orientation relative to the phone: a torsion spring, so twisting the phone makes the
        // ball lag and wobble. A drag turns it directly and leaves it spinning when released.
        val previousSpin = ballSpin
        val phoneSpin = input.angularVelocity
        if (dragging || dragRate != Vec3.Zero) {
            dragSpin += (dragRate - dragSpin) * (1 - exp(-dt / 0.04))
            ballSpin = phoneSpin + dragSpin
            ballRotation = ballRotation.integrate(dragRate, dt)
        } else {
            dragSpin = Vec3.Zero
            val relative = ballRotation.toRotationVector()
            val angularAcceleration = -relative * TWIST_STIFFNESS - (ballSpin - phoneSpin) * TWIST_DAMPING
            ballSpin += angularAcceleration * dt
            ballRotation = ballRotation.integrate(ballSpin - phoneSpin, dt)
        }
        ballSpinChange = (ballSpin - previousSpin) / dt
    }

    private fun stepLiquid(dt: Double) {
        // The liquid and the die both resist changes in the ball's rotation: the shell turns
        // around them. Viscosity, and the walls, slowly bring them round with it.
        frameSpin = ballRotation.inverseRotate(ballSpin)
        val spinChange = ballRotation.inverseRotate(ballSpinChange).clampLength(MAX_SPIN_CHANGE)
        frameSpinChange = spinChange
        liquidSpin = (liquidSpin - spinChange * dt) * exp(-dt / LIQUID_SPIN_UP)
        dieSpin -= spinChange * dt

        val handAcceleration = input.linearAcceleration.length
        val stirring = max(handAcceleration - 2.0, 0.0) * 0.12 + spinChange.length * 0.002
        // A jolt sloshes the liquid straight away; sustained shaking builds on that.
        val slosh = max(handAcceleration - 2.0, 0.0) * 0.04
        turbulence = maxOf(turbulence * exp(-dt / TURBULENCE_DECAY) + stirring * dt, slosh).coerceAtMost(TURBULENCE_MAX)

        // Smoothly varying random stirring (Ornstein–Uhlenbeck).
        val keep = exp(-dt / NOISE_CORRELATION)
        val kick = sqrt(1 - keep * keep)
        noiseForce = noiseForce * keep + gaussian() * kick
        noiseTorque = noiseTorque * keep + gaussian() * kick
    }

    private fun stepDie(dt: Double) {
        val toBall = { v: Vec3 -> ballRotation.inverseRotate(v) }

        // Effective "up" leans toward the window so the die faces you however the phone is held.
        val up = toBall((input.up + Vec3.Z * WINDOW_BIAS).normalized())
        // The chamber sits in front of the ball's centre, so turning the ball swings it around:
        // a push from starting and stopping (Euler) and an inward pull while it spins
        // (centripetal), which the die feels like the hand's own acceleration.
        val arm = (diePosition - Vec3(0.0, 0.0, BALL_CENTRE_Z)) * (CHAMBER_SCALE * METERS_PER_BALL_RADIUS)
        val swing = (frameSpinChange cross arm) + (frameSpin cross (frameSpin cross arm))
        val hand = (toBall(input.linearAcceleration) + swing * SWING_GAIN) / STANDARD_GRAVITY * SHAKE_GAIN
        // Lagging liquid swirls about the middle of the chamber.
        val liquidVelocity = liquidSpin cross (diePosition - Vec3(0.0, 0.0, (WINDOW_Z + BACK_Z) / 2))
        val stir = sqrt(turbulence)
        // Churning liquid mixes the die down into the chamber, overpowering its float toward the
        // window until the shaking stops.
        val churn = turbulence.coerceAtMost(1.0)
        val churnDepth = WINDOW_Z - die.inradius - CHURN_DEPTH

        val force = up * (BUOYANCY * (1 - CHURN_LIFT_LOSS * churn)) + hand * BUOYANCY +
            Vec3.Z * (-(diePosition.z - churnDepth) * CHURN_PULL * churn) +
            (liquidVelocity - dieVelocity) * LINEAR_DRAG +
            noiseForce * (TURBULENT_FORCE * stir)
        var torque = (liquidSpin - dieSpin) * (ANGULAR_DRAG * inertia) +
            noiseTorque * (TURBULENT_TORQUE * stir * inertia)
        torque += presentingTorque()

        dieVelocity += force * dt
        dieSpin += torque / inertia * dt
        diePosition += dieVelocity * dt
        dieRotation = dieRotation.integrate(dieSpin, dt)
    }

    /**
     * Presents the answer the way a person tilts and turns the ball to read it: once a face is
     * nearly flat against the window, rocks it flush (freeing a die wedged on an edge, which real
     * balls also suffer from) and turns it about the window axis so the text reads upright.
     */
    private fun presentingTorque(): Vec3 {
        val faceIndex = die.faceToward(dieRotation, Vec3.Z)
        val face = die.faces[faceIndex]
        val normal = dieRotation.rotate(face.normal)
        if (normal.z < 0.85) return Vec3.Zero
        val gap = WINDOW_Z - (diePosition.z + die.inradius * normal.z)
        // Lets go the moment the phone moves or the ball is turned, so it never fights a shake or
        // a finger, and comes back once everything is still again.
        if (dragging) return Vec3.Zero
        val weight = smoothstep(0.85, 0.95, normal.z) * (1 - smoothstep(0.02, 0.2, turbulence)) *
            (1 - smoothstep(1.0, 3.0, input.linearAcceleration.length)) *
            (1 - smoothstep(0.5, 2.0, input.angularVelocity.length)) *
            (1 - smoothstep(0.3, 1.2, (ballSpin - input.angularVelocity).length)) *
            (1 - smoothstep(0.08, 0.25, ballRotation.toRotationVector().length)) *
            (1 - smoothstep(0.05, 0.15, gap))
        if (weight <= 0) return Vec3.Zero

        val textUp = dieRotation.rotate(face.up)
        val screenUp = ballRotation.inverseRotate(Vec3.Y)
        val error = atan2(textUp.x * screenUp.y - textUp.y * screenUp.x, textUp.x * screenUp.x + textUp.y * screenUp.y)
        val upright = Vec3.Z * (error * READING_STIFFNESS - dieSpin.z * READING_DAMPING)
        val tiltSpin = dieSpin - Vec3.Z * dieSpin.z
        val flush = (normal cross Vec3.Z) * SETTLING_STIFFNESS - tiltSpin * SETTLING_DAMPING
        return (upright + flush) * (weight * inertia)
    }

    private fun resolveContacts() {
        die.vertices.forEachIndexed { i, local ->
            val arm = dieRotation.rotate(local)
            val p = diePosition + arm
            val radial = sqrt(p.x * p.x + p.y * p.y)
            if (radial > CHAMBER_RADIUS) {
                contact(arm, Vec3(-p.x / radial, -p.y / radial, 0.0), radial - CHAMBER_RADIUS, WALL_FRICTION)
            }
            if (p.z > WINDOW_Z) {
                // A film of liquid keeps the die sliding easily on the glass.
                val speed = contact(arm, -Vec3.Z, p.z - WINDOW_Z, WINDOW_FRICTION)
                if (!touchingWindow[i] && speed > TOUCH_SPEED) {
                    touchingWindow[i] = true
                    if (time - lastTouchTime > TOUCH_INTERVAL) {
                        lastTouchTime = time
                        onWindowTouch?.invoke(((speed - TOUCH_SPEED) / 1.2).coerceIn(0.0, 1.0))
                    }
                }
            } else if (p.z < WINDOW_Z - TOUCH_RELEASE) {
                // Only a vertex that has properly left the glass can tick again, so resting
                // contact doesn't buzz.
                touchingWindow[i] = false
            }
            if (p.z < BACK_Z) contact(arm, Vec3.Z, BACK_Z - p.z, WALL_FRICTION)
        }
    }

    /**
     * Impulse response at a vertex [arm] from the die centre, pushed along inward [normal].
     * Returns the speed at which the vertex was approaching the surface.
     */
    private fun contact(arm: Vec3, normal: Vec3, penetration: Double, friction: Double): Double {
        diePosition += normal * (penetration * 0.9)
        val velocity = dieVelocity + (dieSpin cross arm)
        val approach = velocity dot normal
        if (approach >= 0) return 0.0

        val armCrossN = arm cross normal
        val restitution = if (approach < -0.4) RESTITUTION else 0.0
        val j = -(1 + restitution) * approach / (1 + (armCrossN dot armCrossN) / inertia)
        dieVelocity += normal * j
        dieSpin += armCrossN * (j / inertia)

        // Coulomb friction: the die grips the walls and rolls, which is what makes it tumble.
        val after = dieVelocity + (dieSpin cross arm)
        val slip = after - normal * (after dot normal)
        val slipSpeed = slip.length
        if (slipSpeed > 1e-9) {
            val t = slip / slipSpeed
            val armCrossT = arm cross t
            val jt = minOf(slipSpeed / (1 + (armCrossT dot armCrossT) / inertia), friction * j)
            dieVelocity -= t * jt
            dieSpin -= armCrossT * (jt / inertia)
        }
        return -approach
    }

    private fun updateSettled(dt: Double) {
        val face = die.faceToward(dieRotation, Vec3.Z)
        val alignment = dieRotation.rotate(die.faces[face].normal).z
        val gap = WINDOW_Z - (diePosition.z + die.inradius * alignment)
        val calm = alignment > 0.995 && gap < 0.01 && dieVelocity.length < 0.03 &&
            dieSpin.length < 0.1 && turbulence < 0.05
        val disturbed = dieVelocity.length > 0.15 || dieSpin.length > 0.8 || gap > 0.03 || turbulence > 0.3

        if (settledFace != null) {
            if (disturbed) disturb()
        } else if (calm) {
            calmTime += dt
            if (calmTime >= SETTLE_TIME) {
                settledFace = face
                onSettledChange?.invoke(face)
            }
        } else {
            calmTime = 0.0
        }
    }

    private fun disturb() {
        calmTime = 0.0
        if (settledFace != null) {
            settledFace = null
            onSettledChange?.invoke(null)
        }
    }

    private fun gaussian() = Vec3(gaussian1(), gaussian1(), gaussian1())

    private fun gaussian1(): Double {
        // Box–Muller.
        val u = 1.0 - random.nextDouble()
        val v = random.nextDouble()
        return sqrt(-2.0 * kotlin.math.ln(u)) * kotlin.math.cos(2 * Math.PI * v)
    }

    private fun randomUnit(): Vec3 {
        while (true) {
            val v = Vec3(random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0))
            if (v.lengthSquared in 0.01..1.0) return v.normalized()
        }
    }

    private fun randomSign() = if (random.nextBoolean()) 1.0 else -1.0

    companion object {
        // Geometry, shared with the shader (see BallShader). The die and its chamber use their
        // own units; the shell is a unit sphere.
        const val DIE_RADIUS = 0.66
        const val CHAMBER_RADIUS = 0.78
        const val WINDOW_Z = 0.54
        const val BACK_Z = -1.1

        // The shell, in ball radii: a flat cut, the window opening in it (half the ball's
        // diameter) and the clear glass, inset a little below the cut.
        const val CUT_RADIUS = 0.56
        const val RECESS_RADIUS = 0.5
        const val GLASS_RADIUS = 0.47
        const val GLASS_INSET = 0.035
        val CUT_Z = sqrt(1 - CUT_RADIUS * CUT_RADIUS)
        val GLASS_Z = CUT_Z - GLASS_INSET

        /** Ball radii per chamber unit, so the chamber's opening matches the glass. */
        const val CHAMBER_SCALE = GLASS_RADIUS / CHAMBER_RADIUS

        /** The ball's centre in chamber units, with the chamber's window plane on the glass. */
        val BALL_CENTRE_Z = WINDOW_Z - GLASS_Z / CHAMBER_SCALE

        /** A real 8 ball is about 10 cm across. */
        private const val METERS_PER_BALL_RADIUS = 0.05

        const val STEP = 1.0 / 240
        private const val MAX_FRAME_TIME = 0.05
        private const val CONTACT_ITERATIONS = 3
        private const val STANDARD_GRAVITY = 9.81

        // Ball hanging from the phone.
        private const val HANG_GAIN = 0.6
        private const val HANG_STIFFNESS = 110.0
        private const val HANG_DAMPING = 9.0
        private const val MAX_OFFSET = 0.3
        private const val TWIST_STIFFNESS = 45.0
        private const val TWIST_DAMPING = 8.0

        // Die in liquid.
        private const val BUOYANCY = 5.0
        private const val SHAKE_GAIN = 2.0
        // Exaggerates the swing of the chamber when the ball is turned: at true scale it is too
        // gentle to lift the die off the glass, which then drags it round with the ball.
        private const val SWING_GAIN = 4.0
        private const val WINDOW_BIAS = 2.5
        private const val LINEAR_DRAG = 4.0
        private const val ANGULAR_DRAG = 1.6
        private const val LIQUID_SPIN_UP = 2.0
        private const val MAX_SPIN_CHANGE = 400.0
        private const val TURBULENCE_DECAY = 0.25
        private const val TURBULENCE_MAX = 3.0
        private const val TURBULENT_FORCE = 10.0
        private const val TURBULENT_TORQUE = 45.0
        private const val CHURN_DEPTH = 0.35
        private const val CHURN_PULL = 25.0
        private const val CHURN_LIFT_LOSS = 0.85
        private const val NOISE_CORRELATION = 0.08
        private const val READING_STIFFNESS = 60.0
        private const val READING_DAMPING = 12.0
        private const val SETTLING_STIFFNESS = 80.0
        private const val SETTLING_DAMPING = 8.0
        private const val RESTITUTION = 0.4
        private const val WALL_FRICTION = 0.3
        private const val WINDOW_FRICTION = 0.03
        private const val TOUCH_SPEED = 0.05
        private const val TOUCH_RELEASE = 0.01
        private const val TOUCH_INTERVAL = 0.03
        private const val SETTLE_TIME = 0.25

        private const val LIGHT_SMOOTHING = 0.06
        private val REFERENCE_UP = Vec3(0.0, 0.77, 0.64).normalized()

        private fun smoothstep(edge0: Double, edge1: Double, x: Double): Double {
            val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0.0, 1.0)
            return t * t * (3 - 2 * t)
        }
    }
}
