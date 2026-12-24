package dev.eightball.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.eightball.data.relativeLuminance

/**
 * Preset swatches plus hue and shade sliders that adjust whatever color is picked, so any color
 * is reachable. [shadeRange] bounds the HSV value, e.g. to keep liquids dark.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPicker(
    label: String,
    presets: List<NamedColor>,
    color: Int,
    onColorChange: (Int) -> Unit,
    shadeRange: ClosedFloatingPointRange<Float> = 0f..1f,
) {
    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            presets.forEach { preset ->
                Swatch(preset, selected = preset.argb == color, onClick = { onColorChange(preset.argb) })
            }
        }
        SliderRow("Hue") {
            GradientSlider(
                value = hsv[0],
                onValueChange = { onColorChange(fromHsv(it, hsv[1].coerceAtLeast(0.35f), hsv[2])) },
                valueRange = 0f..360f,
                brush = Brush.horizontalGradient((0..6).map { Color(fromHsv(it * 60f, 0.8f, 0.95f)) }),
                thumbColor = Color(color),
                description = "$label hue",
                modifier = Modifier.weight(1f),
            )
        }
        SliderRow("Shade") {
            GradientSlider(
                value = hsv[2].coerceIn(shadeRange),
                onValueChange = { onColorChange(fromHsv(hsv[0], hsv[1], it)) },
                valueRange = shadeRange,
                brush = Brush.horizontalGradient(
                    listOf(Color(fromHsv(hsv[0], hsv[1], shadeRange.start)), Color(fromHsv(hsv[0], hsv[1], shadeRange.endInclusive))),
                ),
                thumbColor = Color(color),
                description = "$label shade",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** A slider whose track shows what each position gives, e.g. a rainbow for hue. */
@Composable
private fun GradientSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    brush: Brush,
    thumbColor: Color,
    description: String,
    modifier: Modifier = Modifier,
) {
    val span = valueRange.endInclusive - valueRange.start
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val outline = MaterialTheme.colorScheme.outline
    Canvas(
        modifier
            .height(40.dp)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
                setProgress { target ->
                    currentOnValueChange(target.coerceIn(valueRange))
                    true
                }
            }
            .pointerInput(valueRange) {
                val thumb = THUMB.toPx()
                fun update(x: Float) {
                    val f = ((x - thumb / 2) / (size.width - thumb)).coerceIn(0f, 1f)
                    currentOnValueChange(valueRange.start + f * span)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    update(down.position.x)
                    drag(down.id) { change ->
                        update(change.position.x)
                        change.consume()
                    }
                }
            },
    ) {
        val thumb = THUMB.toPx()
        val track = 14.dp.toPx()
        drawRoundRect(
            brush,
            topLeft = Offset(thumb / 2 - track / 2, center.y - track / 2),
            size = Size(size.width - thumb + track, track),
            cornerRadius = CornerRadius(track / 2),
        )
        val x = thumb / 2 + fraction * (size.width - thumb)
        drawCircle(Color.White, radius = thumb / 2, center = Offset(x, center.y))
        drawCircle(outline, radius = thumb / 2, center = Offset(x, center.y), style = Stroke(1.dp.toPx()))
        drawCircle(thumbColor, radius = thumb / 2 - 4.dp.toPx(), center = Offset(x, center.y))
    }
}

private val THUMB = 26.dp

@Composable
private fun SliderRow(label: String, slider: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(56.dp),
        )
        slider()
    }
}

@Composable
private fun Swatch(color: NamedColor, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(color.argb))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = color.name
                stateDescription = if (selected) "Selected" else "Not selected"
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                Icons.Outlined.Check,
                contentDescription = null,
                tint = if (relativeLuminance(color.argb) > 0.4) Color.Black else Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun fromHsv(h: Float, s: Float, v: Float): Int = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
