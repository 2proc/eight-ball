package dev.eightball.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import dev.eightball.data.Billiards
import kotlin.math.sqrt

/**
 * Texture with each face's answer printed in its own cell, as coverage in the alpha channel; the
 * shader tints it with the ball's text color. Cells are laid out [COLUMNS] × [ROWS], face i in
 * cell (i % COLUMNS, i / COLUMNS), each holding an upward-pointing triangle with sides
 * [SIDE_FRACTION] of the cell, centred in the cell.
 */
object FaceAtlas {
    const val COLUMNS = 5
    const val ROWS = 4
    const val CELL = 512
    const val SIDE_FRACTION = 0.95f

    private val triangleHeight = SIDE_FRACTION * sqrt(3f) / 2

    /** Top of the triangle within a cell, as a fraction of the cell. */
    private val triangleTop = (1 - triangleHeight) / 2

    /** Where the triangle's centroid sits in its cell, measured down from the top (0–1). */
    val centroidV: Float = triangleTop + triangleHeight * 2 / 3

    val typeface: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)

    fun build(faceTexts: List<String>): Bitmap {
        val bitmap = createBitmap(COLUMNS * CELL, ROWS * CELL, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(bitmap)
        val paint = textPaint()
        val side = SIDE_FRACTION * CELL
        val top = triangleTop * CELL
        faceTexts.forEachIndexed { i, text ->
            val left = (i % COLUMNS) * CELL.toFloat()
            val cellTop = (i / COLUMNS) * CELL.toFloat()
            drawFaceText(canvas, paint, text, left + CELL / 2f, cellTop + top, side)
        }
        return bitmap
    }

    fun textPaint() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = Color.WHITE
        typeface = this@FaceAtlas.typeface
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.02f
    }

    /** Draws [text] fitted into the triangle with top vertex at ([centreX], [top]) and sides [side]. */
    fun drawFaceText(canvas: Canvas, paint: Paint, text: String, centreX: Float, top: Float, side: Float) {
        val layout = layoutFaceText(text.uppercase(), side, measure = { s, size ->
            paint.textSize = size
            paint.measureText(s)
        })
        paint.textSize = layout.fontSize
        val metrics = paint.fontMetrics
        val glyphHeight = metrics.descent - metrics.ascent
        layout.lines.forEachIndexed { line, s ->
            val lineTop = top + layout.top + line * layout.lineHeight
            val baseline = lineTop + (layout.lineHeight - glyphHeight) / 2 - metrics.ascent
            canvas.drawText(s, centreX, baseline, paint)
        }
    }

    /** The white number disc on the far side of the ball; blank for the cue ball, which has none. */
    fun buildNumberDecal(number: Int, size: Int = 512): Bitmap {
        val bitmap = createBitmap(size, size)
        if (number == Billiards.CUE) return bitmap
        val canvas = Canvas(bitmap)
        val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(242, 240, 234) }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 2, disc)
        val digits = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 16, 18)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = size * if (number < 10) 0.66f else 0.5f
        }
        val metrics = digits.fontMetrics
        canvas.drawText("$number", size / 2f, size / 2f - (metrics.ascent + metrics.descent) / 2, digits)
        return bitmap
    }
}
