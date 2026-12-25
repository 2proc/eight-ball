package dev.eightball.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.eightball.data.Billiards
import kotlin.math.sqrt

/** The set racked for 8-ball, 1 at the apex and 8 in the middle, in flat colors; tap one to pick it. */
@Composable
fun BilliardRack(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val frameColor = MaterialTheme.colorScheme.outline
    BoxWithConstraints(modifier.fillMaxWidth().selectableGroup()) {
        val d = min(maxWidth / 7, 48.dp)
        val rowStep = d * (sqrt(3f) / 2)
        val top = d * 0.6f
        val centreX = maxWidth / 2
        Box(Modifier.fillMaxWidth().height(top * 2 + d + rowStep * 4)) {
            Canvas(Modifier.matchParentSize()) {
                // The rack: the triangle of ball centres pushed out to just clear the balls.
                val r = d.toPx() / 2
                val apex = Offset(centreX.toPx(), top.toPx() + r)
                val left = Offset(apex.x - 4 * r, apex.y + 4 * rowStep.toPx())
                val right = Offset(apex.x + 4 * r, left.y)
                val centroid = Offset(apex.x, (apex.y + 2 * left.y) / 3)
                val out = (r + 4.dp.toPx()) * 2
                fun push(v: Offset): Offset = v + (v - centroid) / (v - centroid).getDistance() * out
                val frame = Path().apply {
                    push(apex).let { moveTo(it.x, it.y) }
                    push(right).let { lineTo(it.x, it.y) }
                    push(left).let { lineTo(it.x, it.y) }
                    close()
                }
                drawPath(
                    frame,
                    frameColor,
                    style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round, pathEffect = PathEffect.cornerPathEffect(12.dp.toPx())),
                )
            }
            Billiards.rack.forEachIndexed { row, numbers ->
                numbers.forEachIndexed { i, number ->
                    RackBall(
                        number,
                        number == selected,
                        onSelect,
                        x = centreX - d / 2 + d * (i - row / 2f),
                        y = top + rowStep * row,
                        d = d,
                    )
                }
            }
        }
    }
}

@Composable
private fun RackBall(number: Int, selected: Boolean, onSelect: (Int) -> Unit, x: Dp, y: Dp, d: Dp) {
    val measurer = rememberTextMeasurer()
    val ring = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        Modifier
            .offset(x, y)
            .size(d)
            .clip(CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = { onSelect(number) })
            .semantics { contentDescription = Billiards.name(number) },
    ) {
        val r = size.minDimension / 2 - if (selected) 4.dp.toPx() else 1.dp.toPx()
        val stripe = Billiards.isStripe(number)
        drawCircle(Color(if (stripe) Billiards.IVORY else Billiards.color(number)), radius = r)
        if (stripe) {
            clipPath(Path().apply { addOval(Rect(center, r)) }) {
                drawRect(
                    Color(Billiards.color(number)),
                    topLeft = Offset(0f, center.y - r * Billiards.STRIPE_HALF),
                    size = Size(size.width, r * Billiards.STRIPE_HALF * 2),
                )
            }
        }
        val disc = r * 0.5f
        drawCircle(Color(Billiards.IVORY), radius = disc)
        val text = measurer.measure(
            "$number",
            TextStyle(color = Color(0xFF101012), fontWeight = FontWeight.Bold, fontSize = (disc * if (number < 10) 1.2f else 0.95f).toSp()),
        )
        drawText(text, topLeft = center - Offset(text.size.width / 2f, text.size.height / 2f))
        // A hairline keeps dark balls, the 8 above all, visible on a dark card.
        drawCircle(outline, radius = r, style = Stroke(width = 1.dp.toPx()))
        if (selected) drawCircle(ring, radius = size.minDimension / 2 - 1.5.dp.toPx(), style = Stroke(width = 3.dp.toPx()))
    }
}
