package dev.eightball.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class FaceTextLayoutTest {
    // Monospace stand-in: every character is 0.6 em wide.
    private val measure = { s: String, size: Float -> s.length * size * 0.6f }
    private val side = 400f
    private val height = side * sqrt(3f) / 2

    @Test
    fun `short answers get a big single line`() {
        val layout = layoutFaceText("YES", side, measure)
        assertEquals(listOf("YES"), layout.lines)
        assertEquals(side * 0.2f, layout.fontSize, 0.01f)
    }

    @Test
    fun `long answers wrap and every line fits the triangle`() {
        for (text in listOf("IT'S A SURE THING", "THE STARS SAY YES", "TOO FOGGY TO TELL", "DON'T BET ON IT", "COOK AT HOME")) {
            val layout = layoutFaceText(text, side, measure)
            assertEquals(text, layout.lines.joinToString(" "))
            layout.lines.forEachIndexed { i, line ->
                val top = layout.top + i * layout.lineHeight
                val available = side * top / height
                assertTrue("'$line' of '$text' overflows", measure(line, layout.fontSize) <= available)
            }
            assertTrue(layout.top + layout.lines.size * layout.lineHeight <= height)
        }
    }

    @Test
    fun `longer words shrink the font`() {
        val short = layoutFaceText("NO", side, measure)
        val long = layoutFaceText("ABSOLUTELY", side, measure)
        assertTrue(long.fontSize < short.fontSize)
    }
}
