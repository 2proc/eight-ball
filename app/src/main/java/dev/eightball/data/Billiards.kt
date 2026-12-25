package dev.eightball.data

/** The standard pool set a ball's shell can be: solids 1–7, the black 8, stripes 9–15 and the cue ball, 0. */
object Billiards {
    const val CUE = 0
    const val EIGHT = 8

    /** The ivory of the cue ball and of the stripes' white. */
    const val IVORY = 0xFFF2EFE6.toInt()

    // 1 and 9 yellow, 2 and 10 blue, and so on; sRGB.
    private val colors = intArrayOf(
        0xFFF4C20D.toInt(), // yellow
        0xFF1D4FB8.toInt(), // blue
        0xFFD62A1E.toInt(), // red
        0xFF4B2A85.toInt(), // purple
        0xFFF27A1A.toInt(), // orange
        0xFF117A3D.toInt(), // green
        0xFF7B1E22.toInt(), // maroon
        0xFF1C1C1F.toInt(), // black
    )
    private val colorNames = listOf("yellow", "blue", "red", "purple", "orange", "green", "maroon", "black")

    val all: List<Int> = (0..15).toList()

    /** The rack for 8-ball: 1 at the apex, 8 in the middle, a solid and a stripe in the back corners. */
    val rack: List<List<Int>> = listOf(
        listOf(1),
        listOf(9, 2),
        listOf(10, 8, 3),
        listOf(11, 7, 14, 4),
        listOf(5, 13, 15, 6, 12),
    )

    fun isStripe(number: Int) = number in 9..15

    /** The solid's color, or the stripe's band; ivory for the cue ball. */
    fun color(number: Int): Int = if (number == CUE) IVORY else colors[(number - 1) % 8]

    fun name(number: Int): String = when {
        number == CUE -> "Cue ball"
        number == EIGHT -> "8 ball"
        else -> "$number ball, ${colorNames[(number - 1) % 8]} ${if (isStripe(number)) "stripe" else "solid"}"
    }
}
