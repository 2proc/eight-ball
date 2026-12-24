package dev.eightball.physics

import kotlin.math.sqrt

/**
 * A regular icosahedron, the 20-sided die that floats inside the ball. Each face carries one
 * answer, printed upright toward the face's [Face.up] vertex.
 */
class Icosahedron(val circumradius: Double) {

    class Face(
        /** Outward unit normal in die space. */
        val normal: Vec3,
        /** Unit vector in the face plane from its centre toward the vertex the text points at. */
        val up: Vec3,
        val vertices: List<Vec3>,
    )

    val vertices: List<Vec3>
    val faces: List<Face>

    /** Distance from the centre to each face plane. */
    val inradius: Double

    /** Length of each triangle side. */
    val edge: Double

    init {
        val phi = (1 + sqrt(5.0)) / 2
        val raw = buildList {
            for (a in listOf(-1.0, 1.0)) for (b in listOf(-phi, phi)) {
                add(Vec3(0.0, a, b))
                add(Vec3(a, b, 0.0))
                add(Vec3(b, 0.0, a))
            }
        }
        vertices = raw.map { it.normalized() * circumradius }
        edge = (vertices[0] - vertices.drop(1).minBy { (it - vertices[0]).length }).length

        val found = mutableListOf<Face>()
        val n = vertices.size
        for (i in 0 until n) for (j in i + 1 until n) for (k in j + 1 until n) {
            val a = vertices[i]
            var b = vertices[j]
            var c = vertices[k]
            if (!isEdge(a, b) || !isEdge(b, c) || !isEdge(a, c)) continue
            val centre = (a + b + c) / 3.0
            if (((b - a) cross (c - a)) dot centre < 0) b = c.also { c = b }
            found += Face(normal = centre.normalized(), up = (a - centre).normalized(), vertices = listOf(a, b, c))
        }
        check(found.size == 20) { "expected 20 faces, found ${found.size}" }
        // Order faces so neighbours in the list sit far apart on the die; answers are assigned
        // round-robin, so short answer lists still spread around the whole die.
        faces = spreadOut(found)
        inradius = faces[0].normal dot faces[0].vertices[0]
    }

    private fun isEdge(a: Vec3, b: Vec3): Boolean = kotlin.math.abs((a - b).length - edge) < edge * 1e-6

    /** Index of the face whose outward normal (rotated by [orientation]) best matches [direction]. */
    fun faceToward(orientation: Quat, direction: Vec3): Int {
        val local = orientation.inverseRotate(direction)
        return faces.indices.maxBy { faces[it].normal dot local }
    }

    private companion object {
        /** Greedy farthest-point ordering, starting from the face that points most toward +z. */
        fun spreadOut(faces: List<Face>): List<Face> {
            val remaining = faces.sortedByDescending { it.normal.z }.toMutableList()
            val ordered = mutableListOf(remaining.removeAt(0))
            while (remaining.isNotEmpty()) {
                val next = remaining.maxBy { f -> ordered.minOf { (it.normal - f.normal).length } }
                remaining.remove(next)
                ordered += next
            }
            return ordered
        }
    }
}
