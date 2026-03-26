package iam699030.gmail.modeltop.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import iam699030.gmail.modeltop.R
import iam699030.gmail.modeltop.ui.theme.LocalAppColors
import iam699030.gmail.modeltop.ui.theme.NeonGreen
import kotlin.math.roundToInt

/**
 * Parses Android color resource strings (#RGB, #ARGB, #RRGGBB, #AARRGGBB) for the picker.
 * Falls back to opaque black when parsing fails.
 */
internal fun parseAndroidColorForPicker(hex: String): ParsedPickerColor {
    val s = hex.trim().removePrefix("#").lowercase()
    val (a, r, g, b) = try {
        when (s.length) {
            3 -> {
                val r6 = s[0].digitToInt(16) * 17
                val g6 = s[1].digitToInt(16) * 17
                val b6 = s[2].digitToInt(16) * 17
                Quad(255, r6, g6, b6)
            }
            4 -> {
                val a4 = s[0].digitToInt(16) * 17
                val r4 = s[1].digitToInt(16) * 17
                val g4 = s[2].digitToInt(16) * 17
                val b4 = s[3].digitToInt(16) * 17
                Quad(a4, r4, g4, b4)
            }
            6 -> {
                val v = s.toLong(16).toInt()
                Quad(255, v shr 16 and 0xff, v shr 8 and 0xff, v and 0xff)
            }
            8 -> {
                val v = s.toLong(16).toInt()
                Quad(v ushr 24 and 0xff, v shr 16 and 0xff, v shr 8 and 0xff, v and 0xff)
            }
            else -> Quad(255, 0, 0, 0)
        }
    } catch (_: Exception) {
        Quad(255, 0, 0, 0)
    }
    val hsv = FloatArray(3)
    AndroidColor.RGBToHSV(r, g, b, hsv)
    return ParsedPickerColor(
        hue = hsv[0],
        saturation = hsv[1],
        value = hsv[2],
        alpha = a / 255f
    )
}

private data class Quad(val a: Int, val r: Int, val g: Int, val b: Int)

data class ParsedPickerColor(
    val hue: Float,
    val saturation: Float,
    val value: Float,
    val alpha: Float
)

/** Formats a color for RRO XML: #RRGGBB if fully opaque, else #AARRGGBB. */
internal fun formatRroColorHex(hue: Float, saturation: Float, value: Float, alpha: Float): String {
    val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    val rgb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))
    val r = AndroidColor.red(rgb)
    val g = AndroidColor.green(rgb)
    val b = AndroidColor.blue(rgb)
    return if (a >= 255) String.format("#%02X%02X%02X", r, g, b)
    else String.format("#%02X%02X%02X%02X", a, r, g, b)
}

@Composable
fun RroColorPickerDialog(
    initialHex: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val c = LocalAppColors.current
    val primary = MaterialTheme.colorScheme.primary
    val parsed = remember(initialHex) { parseAndroidColorForPicker(initialHex) }
    var hue by remember { mutableFloatStateOf(parsed.hue) }
    var sat by remember { mutableFloatStateOf(parsed.saturation) }
    var value by remember { mutableFloatStateOf(parsed.value) }
    var alpha by remember { mutableFloatStateOf(parsed.alpha) }

    val previewRgb = remember(hue, sat, value) {
        AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
    }
    val previewColor = Color(
        red = AndroidColor.red(previewRgb) / 255f,
        green = AndroidColor.green(previewRgb) / 255f,
        blue = AndroidColor.blue(previewRgb) / 255f,
        alpha = alpha.coerceIn(0f, 1f)
    )
    val hexLabel = remember(hue, sat, value, alpha) {
        formatRroColorHex(hue, sat, value, alpha)
    }

    @Composable
    fun fieldColors() = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = primary,
        unfocusedBorderColor = c.outline,
        cursorColor = primary,
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        focusedLabelColor = primary,
        unfocusedLabelColor = c.textSecondary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text(
                stringResource(R.string.rro_color_picker_title),
                color = c.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(previewColor)
                            .border(1.dp, c.outline, RoundedCornerShape(10.dp))
                    )
                    OutlinedTextField(
                        value = hexLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.rro_color_picker_code)) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = fieldColors()
                    )
                }
                Text(stringResource(R.string.rro_color_picker_hue), style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                Slider(value = hue, onValueChange = { hue = it }, valueRange = 0f..359f, steps = 0)
                Text(stringResource(R.string.rro_color_picker_saturation), style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                Slider(value = sat, onValueChange = { sat = it }, valueRange = 0f..1f)
                Text(stringResource(R.string.rro_color_picker_brightness), style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                Slider(value = value, onValueChange = { value = it }, valueRange = 0f..1f)
                Text(stringResource(R.string.rro_color_picker_alpha), style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                Slider(value = alpha, onValueChange = { alpha = it }, valueRange = 0f..1f)
            }
        },
        confirmButton = {
            CyberpunkButton(
                onClick = { onConfirm(hexLabel) },
                text = stringResource(R.string.btn_save),
                accentColor = NeonGreen
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel), color = c.textSecondary)
            }
        }
    )
}
