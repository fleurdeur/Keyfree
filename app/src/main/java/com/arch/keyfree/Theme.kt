package com.arch.keyfree

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Palette pinpointed from Keyflow's shipped theme resources (keyflow_background /
 *  keyflow_accent) and its Play Store editor screenshots:
 *  app background #020202, preview canvas #1A1A1C, inspector panel #0C0C0C,
 *  chip grey ~#26262A, accent #1DB954 (dark variant #17A048), white text. */
object KfColors {
    val Bg = Color(0xFF020202)
    val Preview = Color(0xFF141416)
    val PreviewGrid = Color(0xFF232327)
    val Panel = Color(0xFF0C0C0E)
    val Surface = Color(0xFF17171A)
    val Surface2 = Color(0xFF1C1C1F)
    val Chip = Color(0xFF26262A)
    val ChipSelected = Color(0xFF2E2E33)
    val Divider = Color(0xFF26262A)
    val Accent = Color(0xFF1DB954)
    val AccentDark = Color(0xFF17A048)
    val TextDim = Color(0xFF9E9E9E)
    val TextFaint = Color(0xFF757575)
    val Danger = Color(0xFFE53935)

    fun trackColorForEffect(def: EffectId): Color = when (def.category) {
        EffectCategory.BLUR -> Color(0xFF5E7CE2)
        EffectCategory.COLOR -> Color(0xFFE53935)
        EffectCategory.KEYING -> Color(0xFF00C853)
        EffectCategory.GENERATE -> Color(0xFF8E24AA)
        EffectCategory.SIMULATION -> Color(0xFFFB8C00)
        EffectCategory.DISTORT -> Color(0xFFEC407A)
        EffectCategory.MOTION -> Color(0xFF00ACC1)
        EffectCategory.STYLIZE -> Color(0xFF7E57C2)
        EffectCategory.TRANSITION -> Color(0xFF26A69A)
        EffectCategory.CONTROLS -> Color(0xFF78909C)
    }

    // Timeline track colours by layer type (from editor screenshots)
    fun track(type: LayerType, fallback: Long, labelColor: Long = 0): Color =
        if (labelColor != 0L) Color(labelColor) else track(type, fallback)

    fun track(type: LayerType, fallback: Long): Color = when (type) {
        LayerType.TEXT, LayerType.SHAPE -> Color(0xFFE53935)
        LayerType.CAMERA -> Color(0xFFFB8C00)
        LayerType.ADJUSTMENT -> Color(0xFF1E88E5)
        LayerType.VIDEO -> Color(0xFF00ACC1)
        LayerType.AUDIO -> Color(0xFF2E9E4F)
        LayerType.MODEL_3D -> Color(0xFF8E24AA)
        LayerType.NULL -> Color(0xFF616161)
        else -> Color(fallback)
    }
}

private val KeyfreeColorScheme = darkColorScheme(
    primary = KfColors.Accent,
    onPrimary = Color.Black,
    primaryContainer = KfColors.AccentDark,
    onPrimaryContainer = Color.White,
    secondary = KfColors.Accent,
    onSecondary = Color.Black,
    secondaryContainer = KfColors.Chip,
    background = KfColors.Bg,
    onBackground = Color.White,
    surface = KfColors.Panel,
    onSurface = Color.White,
    surfaceVariant = KfColors.Surface2,
    onSurfaceVariant = Color(0xFFBDBDBD),
    error = KfColors.Danger,
    onError = Color.White
)

private val KeyfreeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun KeyfreeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = KeyfreeColorScheme, shapes = KeyfreeShapes, content = content)
}
