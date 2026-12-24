package dev.eightball.render

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.SystemClock
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import dev.eightball.physics.BallSimulation
import dev.eightball.physics.MotionInput
import dev.eightball.physics.Vec3
import kotlin.math.min

/**
 * The 3D ball. Feed it phone motion with [setMotion]; drag it to turn it, double-tap it to give
 * it a shake. Stops rendering while nothing moves and wakes up on motion or touch.
 */
@SuppressLint("ViewConstructor")
class BallView(context: Context, seed: Long = System.nanoTime()) : GLSurfaceView(context) {

    private val simulation = BallSimulation(seed)
    private val renderer = BallRenderer(simulation)

    /** Called on the main thread when the die comes to rest on a face, or with null when it starts moving. */
    var onSettledChange: ((face: Int?) -> Unit)? = null

    @Volatile private var awake = true
    private var lastInput = MotionInput()
    private var lastHapticMillis = 0L

    private val gestures = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                shake()
                return true
            }
        },
    )

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        isHapticFeedbackEnabled = true

        renderer.onFrameDrawn = { resting ->
            // Also undoes a sleep that raced with a wake-up from another thread.
            if (resting == awake) {
                awake = !resting
                renderMode = if (resting) RENDERMODE_WHEN_DIRTY else RENDERMODE_CONTINUOUSLY
            }
        }
        simulation.onSettledChange = { face ->
            post {
                if (face != null) haptic(settled = true)
                onSettledChange?.invoke(face)
            }
        }
        simulation.onImpact = { strength -> post { if (strength > 0.3) haptic(settled = false) } }
    }

    val settledFace: Int? get() = synchronized(simulation) { simulation.settledFace }

    var style: BallStyle?
        get() = renderer.style
        set(value) {
            if (value == renderer.style) return
            renderer.style = value
            wake()
        }

    var backdrop: Backdrop
        get() = renderer.backdrop
        set(value) {
            if (value == renderer.backdrop) return
            renderer.backdrop = value
            wake()
        }

    fun setMotion(input: MotionInput) {
        synchronized(simulation) { simulation.setInput(input) }
        // Hand tremor shouldn't keep the GPU busy, but a tilt or a jolt should.
        val moved = input.linearAcceleration.length > 0.4 || input.angularVelocity.length > 0.15 ||
            (input.up dot lastInput.up) < 0.9995
        if (moved) {
            lastInput = input
            wake()
        }
    }

    fun shake() {
        synchronized(simulation) { simulation.shake() }
        wake()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestures.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouch = event.x to event.y
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                val (x, y) = lastTouch ?: (event.x to event.y)
                lastTouch = event.x to event.y
                // Trackball: moving the finger right turns the front of the ball right.
                val radius = 0.42 * min(width, height)
                val turn = Vec3((event.y - y).toDouble(), (event.x - x).toDouble(), 0.0) / radius
                synchronized(simulation) { simulation.drag(turn) }
                wake()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                lastTouch = null
                synchronized(simulation) { simulation.endDrag() }
                if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
                wake()
            }
        }
        return true
    }

    private var lastTouch: Pair<Float, Float>? = null

    override fun performClick(): Boolean = super.performClick()

    private fun wake() {
        if (!awake) {
            awake = true
            renderMode = RENDERMODE_CONTINUOUSLY
        }
        requestRender()
    }

    private fun haptic(settled: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (!settled && now - lastHapticMillis < 90) return
        lastHapticMillis = now
        val constant = when {
            settled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
            settled -> HapticFeedbackConstants.VIRTUAL_KEY
            else -> HapticFeedbackConstants.CLOCK_TICK
        }
        performHapticFeedback(constant)
    }
}
