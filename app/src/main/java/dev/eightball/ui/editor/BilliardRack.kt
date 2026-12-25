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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import dev.eightball.ui.components.drawBilliardShell
import kotlin.math.sqrt

/** The set racked on felt, 1 at the apex and 8 in the middle, with the cue ball below; tap one to pick it. */
@Composable
fun BilliardRack(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .selectableGroup(),
    ) {
        val d = min(maxWidth / 7, 48.dp)
        val rowStep = d * (sqrt(3f) / 2)
        val top = d * 0.9f
        val cueTop = top + rowStep * 4 + d * 2.1f
        val centreX = maxWidth / 2
        Box(Modifier.fillMaxWidth().height(cueTop + d * 1.5f)) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(Brush.verticalGradient(listOf(Felt, Felt.copy(red = Felt.red * 0.8f, green = Felt.green * 0.8f, blue = Felt.blue * 0.8f))))
                // The wooden rack: the triangle of ball centres pushed out past the balls' edges.
                val r = d.toPx() / 2
                val apex = Offset(centreX.toPx(), top.toPx() + r)
                val left = Offset(apex.x - 4 * r, apex.y + 4 * rowStep.toPx())
                val right = Offset(apex.x + 4 * r, left.y)
                val centroid = Offset(apex.x, (apex.y + 2 * left.y) / 3)
                val out = (r + 5.dp.toPx()) * 2
                fun push(v: Offset): Offset = v + (v - centroid) / (v - centroid).getDistance() * out
                val frame = Path().apply {
                    push(apex).let { moveTo(it.x, it.y) }
                    push(right).let { lineTo(it.x, it.y) }
                    push(left).let { lineTo(it.x, it.y) }
                    close()
                }
                drawPath(
                    frame,
                    Wood,
                    style = Stroke(width = 9.dp.toPx(), join = StrokeJoin.Round, pathEffect = PathEffect.cornerPathEffect(14.dp.toPx())),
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
            RackBall(Billiards.CUE, selected == Billiards.CUE, onSelect, x = centreX - d / 2, y = cueTop, d = d)
        }
    }
}

@Composable
private fun RackBall(number: Int, selected: Boolean, onSelect: (Int) -> Unit, x: Dp, y: Dp, d: Dp) {
    val measurer = rememberTextMeasurer()
    val ring = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier
            .offset(x, y)
            .size(d)
            .clip(CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = { onSelect(number) })
            .semantics { contentDescription = Billiards.name(number) },
    ) {
        val r = size.minDimension / 2
        val inset = if (selected) 4.dp.toPx() else 1.dp.toPx()
        drawBilliardShell(number, center, r - inset, r - inset, glossy = true)
        if (number != Billiards.CUE) {
            val disc = (r - inset) * 0.5f
            drawCircle(Color(Billiards.IVORY), radius = disc, center = center)
            val text = measurer.measure(
                "$number",
                TextStyle(color = Color(0xFF101012), fontWeight = FontWeight.Bold, fontSize = (disc * if (number < 10) 1.2f else 0.95f).toSp()),
            )
            drawText(text, topLeft = center - Offset(text.size.width / 2f, text.size.height / 2f))
        }
        if (selected) drawCircle(ring, radius = r - 1.5.dp.toPx(), style = Stroke(width = 3.dp.toPx()))
    }
}

private val Felt = Color(0xFF0F6B3C)
private val Wood = Color(0xFF8A5A2E)
