package dev.eightball.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class IcosahedronTest {
    private val die = Icosahedron(1.0)

    @Test
    fun `has 12 vertices and 20 outward faces`() {
        assertEquals(12, die.vertices.size)
        assertEquals(20, die.faces.size)
        die.faces.forEach { face ->
            assertEquals(1.0, face.normal.length, 1e-9)
            assertEquals(1.0, face.up.length, 1e-9)
            assertEquals(0.0, face.up dot face.normal, 1e-9)
            face.vertices.forEach { assertEquals(die.inradius, it dot face.normal, 1e-9) }
        }
        assertEquals(20, die.faces.map { it.normal }.distinct().size)
    }

    @Test
    fun `matches regular icosahedron proportions`() {
        // Edge a = R / sin(2π/5); inradius = a·φ²/(2√3).
        assertEquals(1.0514622, die.edge, 1e-6)
        assertEquals(0.7946545, die.inradius, 1e-6)
    }

    @Test
    fun `faces toward a direction are found under rotation`() {
        val rotation = Quat.fromAxisAngle(Vec3(0.3, -1.0, 0.4), 1.1)
        die.faces.forEachIndexed { i, face ->
            assertEquals(i, die.faceToward(rotation, rotation.rotate(face.normal)))
        }
    }

    @Test
    fun `consecutive faces sit apart so short answer lists spread out`() {
        // Faces 0 and 1 carry different answers on a two-answer ball; they shouldn't be neighbours.
        val adjacentAngle = die.faces.drop(1).maxOf { it.normal dot die.faces[0].normal }
        assertTrue(abs((die.faces[0].normal dot die.faces[1].normal) - adjacentAngle) > 0.1)
    }
}
