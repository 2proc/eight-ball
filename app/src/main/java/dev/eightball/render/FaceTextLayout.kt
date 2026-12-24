package dev.eightball.render

import kotlin.math.sqrt

/** Answer text fitted inside an upward-pointing equilateral triangle. */
data class FaceText(val lines: List<String>, val fontSize: Float, val lineHeight: Float, val top: Float)

/**
 * Fits [text] into an upward-pointing equilateral triangle with sides [side] whose top vertex
 * sits at y = 0, using the largest font size that fits. Lines are centred a little below the
 * triangle's centroid, where it is wider, and wrapped to the width available at each line's top
 * edge, which is where the triangle is narrowest. [measure] returns the advance width of a string at a font size.
 * Long single words that cannot fit even alone are what drive the font size down.
 */
fun layoutFaceText(
    text: String,
    side: Float,
    measure: (String, Float) -> Float,
    maxFontSize: Float = side * 0.2f,
    minFontSize: Float = side * 0.05f,
    padding: Float = side * 0.05f,
): FaceText {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val height = side * sqrt(3f) / 2
    val centreY = height * 0.7f
    if (words.isEmpty()) return FaceText(emptyList(), maxFontSize, maxFontSize, centreY)

    var size = maxFontSize
    while (true) {
        val lineHeight = size * LINE_SPACING
        for (lineCount in 1..MAX_LINES) {
            val top = centreY - lineCount * lineHeight / 2 + size * 0.08f
            // Width available at the top of each line, inset from the two slanted sides.
            val widths = List(lineCount) { i ->
                val y = top + i * lineHeight
                side * (y / height) - 2 * padding * 2 / sqrt(3f)
            }
            if (top < padding * 2 || top + lineCount * lineHeight > height - padding || widths.any { it <= 0f }) break
            val lines = wrap(words, widths) { measure(it, size) } ?: continue
            return FaceText(lines, size, lineHeight, top)
        }
        if (size <= minFontSize) {
            // Give up and let it overflow; the editor caps answer length, so this needs an absurd word.
            return FaceText(listOf(text.trim()), minFontSize, minFontSize * LINE_SPACING, centreY - minFontSize / 2)
        }
        size = maxOf(minFontSize, size * 0.92f)
    }
}

/** Greedy word wrap into exactly the given line [widths], or null if the words don't fit. */
private fun wrap(words: List<String>, widths: List<Float>, width: (String) -> Float): List<String>? {
    val lines = mutableListOf<String>()
    var index = 0
    for (available in widths) {
        if (index == words.size) break
        var line = words[index]
        if (width(line) > available) return null
        index++
        while (index < words.size) {
            val candidate = "$line ${words[index]}"
            if (width(candidate) > available) break
            line = candidate
            index++
        }
        lines += line
    }
    return if (index == words.size) lines else null
}

private const val LINE_SPACING = 1.08f
private const val MAX_LINES = 5
