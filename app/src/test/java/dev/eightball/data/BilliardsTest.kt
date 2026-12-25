package dev.eightball.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BilliardsTest {
    @Test
    fun `the rack holds 1 to 15 once each, in rows of 1 to 5`() {
        assertEquals((1..15).toList(), Billiards.rack.flatten().sorted())
        assertEquals(listOf(1, 2, 3, 4, 5), Billiards.rack.map { it.size })
    }

    @Test
    fun `it's racked for 8-ball`() {
        assertEquals(listOf(1), Billiards.rack.first())
        assertEquals(8, Billiards.rack[2][1])
        val back = Billiards.rack.last()
        assertNotEquals(Billiards.isStripe(back.first()), Billiards.isStripe(back.last()))
    }

    @Test
    fun `stripes share their solid's color`() {
        for (n in 1..7) {
            assertEquals(Billiards.color(n), Billiards.color(n + 8))
            assertTrue(Billiards.isStripe(n + 8))
        }
        assertEquals(Billiards.IVORY, Billiards.color(Billiards.CUE))
    }

    @Test
    fun `balls have spoken names`() {
        assertEquals("Cue ball", Billiards.name(0))
        assertEquals("8 ball", Billiards.name(8))
        assertEquals("3 ball, red solid", Billiards.name(3))
        assertEquals("11 ball, red stripe", Billiards.name(11))
    }

    @Test
    fun `balls default to the 8`() {
        assertEquals(Billiards.EIGHT, Ball(name = "x", prismColor = 0, liquidColor = 0, answers = listOf("y")).billiard)
    }
}
