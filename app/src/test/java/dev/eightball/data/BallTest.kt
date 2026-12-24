package dev.eightball.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BallTest {
    private fun ball(vararg answers: String, prism: Int = 0xFF3D5AFE.toInt()) =
        Ball(id = 1, name = "Test", prismColor = prism, liquidColor = 0, answers = answers.toList())

    @Test
    fun `answers repeat round-robin over 20 faces, skipping blanks`() {
        val faces = ball("Yes", " ", "No").faceTexts()
        assertEquals(20, faces.size)
        assertEquals(10, faces.count { it == "Yes" })
        assertEquals(10, faces.count { it == "No" })
        assertEquals(listOf("Yes", "No", "Yes"), faces.take(3))
    }

    @Test
    fun `a ball with no answers still prints something`() {
        assertEquals(List(20) { "?" }, ball().faceTexts())
    }

    @Test
    fun `text is dark on light dice and white on dark ones`() {
        assertEquals(0xFFFFFFFF.toInt(), ball("x").textColor)
        assertEquals(0xFF141414.toInt(), ball("x", prism = 0xFFFFD600.toInt()).textColor)
    }

    @Test
    fun `answers survive the database round trip`() {
        val converters = Converters()
        val answers = listOf("Yes, \"really\"", "Nö ✨", "")
        assertEquals(answers, converters.answersFromJson(converters.answersToJson(answers)))
    }

    @Test
    fun `current ball falls back to the first when the selection is gone`() {
        val a = ball("a").copy(id = 1)
        val b = ball("b").copy(id = 2)
        assertEquals(b, pickCurrent(listOf(a, b), 2))
        assertEquals(a, pickCurrent(listOf(a, b), 9))
        assertEquals(a, pickCurrent(listOf(a, b), null))
        assertNull(pickCurrent(emptyList(), 1))
    }

    @Test
    fun `default balls fit the editor limits`() {
        DefaultBalls.all.forEach { ball ->
            assert(ball.answers.size <= Ball.MAX_ANSWERS)
            ball.answers.forEach { assert(it.length <= Ball.MAX_ANSWER_LENGTH) }
        }
        assertEquals(20, DefaultBalls.classicAnswers.size)
    }
}
