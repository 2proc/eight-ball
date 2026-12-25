package dev.eightball.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.math.pow

@Entity(tableName = "balls")
data class Ball(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Color of the floating die, sRGB ARGB. */
    val prismColor: Int,
    /** Color of the liquid it floats in, sRGB ARGB. */
    val liquidColor: Int,
    val answers: List<String>,
    val createdAt: Long = System.currentTimeMillis(),
    /** Which [Billiards] ball the shell is: 1–15, or 0 for the cue ball. */
    @ColumnInfo(defaultValue = "8") val billiard: Int = Billiards.EIGHT,
) {
    /** Answers spread round-robin over the die's faces, so any number up to [faceCount] works. */
    fun faceTexts(faceCount: Int = FACE_COUNT): List<String> {
        val usable = answers.map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("?") }
        return List(faceCount) { usable[it % usable.size] }
    }

    val textColor: Int get() = textColorOn(prismColor)

    companion object {
        const val FACE_COUNT = 20
        const val MAX_ANSWERS = FACE_COUNT
        const val MAX_ANSWER_LENGTH = 40
        const val MAX_NAME_LENGTH = 30
    }
}

/** White or near-black, whichever reads better on a die of [prismColor]. */
fun textColorOn(prismColor: Int): Int = if (relativeLuminance(prismColor) > 0.4) 0xFF141414.toInt() else 0xFFFFFFFF.toInt()

/** WCAG relative luminance of an sRGB ARGB color, 0–1. */
fun relativeLuminance(argb: Int): Double {
    fun channel(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF) / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}
