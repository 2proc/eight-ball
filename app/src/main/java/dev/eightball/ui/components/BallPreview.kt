package dev.eightball.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.eightball.data.Ball
import dev.eightball.data.Billiards
import dev.eightball.render.FaceAtlas
import kotlin.math.sqrt

/**
 * A flat, head-on picture of a ball's window, for lists and the editor. [zoom] above 1 draws the
 * ball bigger than the space it's given, like the main screen; the caller clips it.
 */
@Composable
fun BallPreview(ball: Ball, modifier: Modifier = Modifier, text: String? = null) {
    BallPreview(ball.prismColor, ball.liquidColor, ball.textColor, modifier, text, billiard = ball.billiard)
}

@Composable
fun BallPreview(
    prismColor: Int,
    liquidColor: Int,
    textColor: Int,
    modifier: Modifier = Modifier,
    text: String? = null,
    zoom: Float = 1f,
    billiard: Int = Billiards.EIGHT,
) {
    val paint = remember { FaceAtlas.textPaint() }
    Canvas(modifier.semantics { if (text != null) contentDescription = "Preview showing: $text" }) {
        val r = size.minDimension / 2 * zoom
        val c = center
        // Glossy shell, then the flat cut, then the inset window: half the ball's diameter, with a
        // thin frame.
        drawBilliardShell(billiard, c, r, r, glossy = true)
        drawBilliardShell(billiard, c, r, r * 0.56f, glossy = false)
        drawCircle(Color(0xFF020203), radius = r * 0.5f, center = c)
        val window = r * 0.47f
        val liquid = Color(liquidColor)
        drawCircle(
            Brush.radialGradient(listOf(liquid.lighten(0.25f), liquid, liquid.darken(0.5f)), center = c, radius = window),
            radius = window,
            center = c,
        )
        // Die face: an upward triangle centred on its centroid, a little larger than in 3D.
        val side = window * 0.75f * sqrt(3f)
        val height = side * sqrt(3f) / 2
        val top = c.y - height * 2 / 3
        val triangle = Path().apply {
            moveTo(c.x, top)
            lineTo(c.x + side / 2, top + height)
            lineTo(c.x - side / 2, top + height)
            close()
        }
        drawPath(triangle, Color(prismColor))
        if (text != null) {
            paint.color = textColor
            drawIntoCanvas { FaceAtlas.drawFaceText(it.nativeCanvas, paint, text, c.x, top, side) }
        }
        // Glass glare.
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.18f), Color.Transparent),
                center = c + Offset(-window * 0.35f, -window * 0.45f),
                radius = window * 0.6f,
            ),
            radius = window,
            center = c,
        )
    }
}

/**
 * Paints a disc of radius [radius] at [c] as [billiard]'s shell, for a ball of radius [ballRadius]:
 * shaded like a sphere when [glossy], flat otherwise (the cut face around the window).
 */
fun DrawScope.drawBilliardShell(billiard: Int, c: Offset, ballRadius: Float, radius: Float, glossy: Boolean) {
    fun shade(color: Color): Brush = when {
        !glossy -> SolidColor(if (billiard == Billiards.EIGHT) EightFlat else color.darken(0.15f))
        billiard == Billiards.EIGHT -> Brush.radialGradient(EightGloss, center = c + Offset(-ballRadius * 0.35f, -ballRadius * 0.4f), radius = ballRadius * 1.3f)
        else -> Brush.radialGradient(
            listOf(color.lighten(0.25f), color, color.darken(0.55f)),
            center = c + Offset(-ballRadius * 0.35f, -ballRadius * 0.4f),
            radius = ballRadius * 1.3f,
        )
    }
    val stripe = Billiards.isStripe(billiard)
    drawCircle(shade(Color(if (stripe) Billiards.IVORY else Billiards.color(billiard))), radius = radius, center = c)
    if (stripe) {
        clipPath(Path().apply { addOval(Rect(c, radius)) }) {
            drawRect(
                shade(Color(Billiards.color(billiard))),
                topLeft = Offset(c.x - radius, c.y - ballRadius * STRIPE_HALF),
                size = Size(radius * 2, ballRadius * STRIPE_HALF * 2),
            )
        }
    }
}

/** Half-height of a stripe's band, as a fraction of the ball's radius; matches the shader's. */
private const val STRIPE_HALF = 0.52f
private val EightGloss = listOf(Color(0xFF3A3A40), Color(0xFF0B0B0E), Color(0xFF050506))
private val EightFlat = Color(0xFF16161A)

private fun Color.lighten(amount: Float) = Color(
    red + (1 - red) * amount, green + (1 - green) * amount, blue + (1 - blue) * amount, alpha,
)

private fun Color.darken(amount: Float) = Color(red * (1 - amount), green * (1 - amount), blue * (1 - amount), alpha)
