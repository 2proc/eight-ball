package dev.eightball.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class BallSimulationTest {

    private val flatOnTable = MotionInput(up = Vec3.Z)
    private val upright = MotionInput(up = Vec3.Y)

    @Test
    fun `starts at rest showing a face flat against the window`() {
        val sim = BallSimulation(seed = 1)
        val face = assertNotNull(sim.settledFace).let { sim.settledFace!! }
        sim.setInput(flatOnTable)
        repeat(240) { sim.step(BallSimulation.STEP) }
        assertEquals(face, sim.settledFace)
        assertFaceFlatAndUpright(sim, face)
    }

    @Test
    fun `shaking tumbles the die and it settles on a face again`() {
        val sim = BallSimulation(seed = 7)
        sim.setInput(upright)
        shake(sim, seconds = 1.0)
        assertNull("die should be moving after a shake", sim.settledFace)
        val settled = settle(sim, upright)
        assertNotNull("die should settle within 8 s", settled)
        assertFaceFlatAndUpright(sim, settled!!)
    }

    @Test
    fun `die never leaves the chamber`() {
        val sim = BallSimulation(seed = 3)
        var t = 0.0
        repeat(240 * 4) {
            t += BallSimulation.STEP
            // Violent shaking on all axes plus twisting.
            sim.setInput(
                MotionInput(
                    up = Vec3.Y,
                    linearAcceleration = Vec3(40 * sin(t * 47), 30 * sin(t * 31), 25 * sin(t * 23)),
                    angularVelocity = Vec3(6 * sin(t * 13), 8 * sin(t * 17), 10 * sin(t * 19)),
                ),
            )
            sim.step(BallSimulation.STEP)
            assertInsideChamber(sim, tolerance = 0.02)
        }
    }

    @Test
    fun `different shakes land on different faces`() {
        val faces = (1L..12L).map { seed ->
            val sim = BallSimulation(seed)
            sim.setInput(upright)
            shake(sim, seconds = 0.8)
            settle(sim, upright)
        }
        assertTrue("faces were $faces", faces.filterNotNull().distinct().size >= 5)
    }

    @Test
    fun `turning the ball over sends the die away from the window`() {
        val sim = BallSimulation(seed = 5)
        sim.setInput(flatOnTable)
        // Drag the ball half a turn and hold it there.
        repeat(60) {
            sim.drag(Vec3(0.0, Math.PI / 60, 0.0))
            sim.advance(1.0 / 60)
        }
        repeat(120) { sim.advance(1.0 / 60) .also { sim.drag(Vec3.Zero) } }
        assertNull(sim.settledFace)
        assertTrue("die should sink toward the back", sim.pose.diePosition.z < -0.05)
        // Let go: the ball springs back and the die floats up to the window again.
        sim.endDrag()
        assertNotNull(settle(sim, flatOnTable))
    }

    @Test
    fun `turning the ball by finger leaves the die lagging behind`() {
        val sim = BallSimulation(seed = 2)
        sim.setInput(flatOnTable)
        repeat(60) { sim.advance(1.0 / 60) }
        val before = sim.pose
        // A quarter turn in 0.3 s, finger held down.
        repeat(18) {
            sim.drag(Vec3(0.0, Math.PI / 2 / 18, 0.0))
            sim.advance(1.0 / 60)
        }
        val after = sim.pose
        val q = after.dieRotation * before.dieRotation.conjugate()
        val lagDegrees = Math.toDegrees(2 * kotlin.math.acos(minOf(1.0, abs(q.w))))
        assertTrue("die only turned $lagDegrees° against the ball", lagDegrees > 30)
        assertNull("a turned ball shouldn't count as settled", sim.settledFace)
        sim.endDrag()
        assertNotNull(settle(sim, flatOnTable))
    }

    @Test
    fun `double-tap shake works without sensors`() {
        val sim = BallSimulation(seed = 11)
        sim.shake()
        sim.advance(0.05)
        assertNull(sim.settledFace)
        assertNotNull(settle(sim, MotionInput()))
    }

    @Test
    fun `repeated double-tap shakes give varied answers`() {
        val sim = BallSimulation(seed = 21)
        val faces = (1..20).map {
            sim.shake()
            sim.advance(0.05)
            settle(sim, upright)
        }
        assertTrue("faces were $faces", faces.filterNotNull().distinct().size >= 8)
        assertTrue("every shake should settle: $faces", faces.none { it == null })
    }

    private fun shake(sim: BallSimulation, seconds: Double) {
        var t = 0.0
        while (t < seconds) {
            t += BallSimulation.STEP
            sim.setInput(upright.copy(linearAcceleration = Vec3(30 * sin(t * 2 * Math.PI * 4), 12 * sin(t * 2 * Math.PI * 3), 0.0)))
            sim.step(BallSimulation.STEP)
        }
    }

    /** Runs until the die settles, up to 8 simulated seconds. */
    private fun settle(sim: BallSimulation, input: MotionInput): Int? {
        sim.setInput(input)
        repeat(60 * 8) {
            sim.advance(1.0 / 60)
            sim.settledFace?.let { return it }
        }
        return null
    }

    private fun assertFaceFlatAndUpright(sim: BallSimulation, face: Int) {
        val pose = sim.pose
        val f = sim.die.faces[face]
        val normal = pose.ballRotation.rotate(pose.dieRotation.rotate(f.normal))
        assertTrue("face should point at the viewer, normal $normal", normal.z > 0.99)
        val up = pose.ballRotation.rotate(pose.dieRotation.rotate(f.up))
        assertTrue("text should read upright, up $up", up.y > 0.97)
        assertInsideChamber(sim, tolerance = 0.01)
    }

    private fun assertInsideChamber(sim: BallSimulation, tolerance: Double) {
        val pose = sim.pose
        assertTrue(pose.diePosition.isFinite())
        sim.die.vertices.forEach { v ->
            val p = pose.diePosition + pose.dieRotation.rotate(v)
            assertTrue("vertex $p beyond window", p.z <= BallSimulation.WINDOW_Z + tolerance)
            assertTrue("vertex $p beyond back", p.z >= BallSimulation.BACK_Z - tolerance)
            assertTrue("vertex $p beyond wall", sqrt(p.x * p.x + p.y * p.y) <= BallSimulation.CHAMBER_RADIUS + tolerance)
        }
        assertTrue(abs(pose.ballOffset.length) <= 0.31)
    }
}
