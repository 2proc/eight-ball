package dev.eightball.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
            Slider(
                value = hsv[0],
                onValueChange = { onColorChange(fromHsv(it, hsv[1].coerceAtLeast(0.35f), hsv[2])) },
                valueRange = 0f..360f,
                colors = SliderDefaults.colors(thumbColor = Color(color), activeTrackColor = Color(color)),
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "$label hue" },
            )
        }
        SliderRow("Shade") {
            Slider(
                value = hsv[2].coerceIn(shadeRange),
                onValueChange = { onColorChange(fromHsv(hsv[0], hsv[1], it)) },
                valueRange = shadeRange,
                colors = SliderDefaults.colors(thumbColor = Color(color), activeTrackColor = Color(color)),
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "$label shade" },
            )
        }
    }
}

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
