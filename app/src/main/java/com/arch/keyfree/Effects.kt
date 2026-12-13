package com.arch.keyfree

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/** Preview quality ladder: drives blur radius, procedural overlays and decode sizes
 *  in the live preview. Export can match it or use full project resolution. */
object PreviewQuality {
    const val LOW = 0; const val MEDIUM = 1; const val HIGH = 2; const val FULL = 3
    @Volatile var level: Int = HIGH
    fun label(l: Int) = listOf("Quarter", "Third", "Half", "Full")[l.coerceIn(0, 3)]
    fun blurScale(): Float = when (level) { LOW -> 0.35f; MEDIUM -> 0.65f; HIGH -> 1f; else -> 1.4f }
    fun proceduralDensity(): Float = when (level) { LOW -> 0f; MEDIUM -> 0.5f; HIGH -> 1f; else -> 1.5f }
    fun maxDim(): Int = when (level) { LOW -> 360; MEDIUM -> 720; HIGH -> 1080; else -> 2160 }
}

fun sexagesimalMatrix(): FloatArray = floatArrayOf(
    1f, 0f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f, 0f,
    0f, 0f, 1f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f
)

fun mulMatrix(a: FloatArray, b: FloatArray): FloatArray {
    val r = FloatArray(20)
    for (row in 0 until 4) for (col in 0 until 5) {
        var s = 0f
        for (k in 0 until 4) s += a[row * 5 + k] * b[k * 5 + col]
        if (col == 4) s += a[row * 5 + 4]
        r[row * 5 + col] = s
    }
    return r
}

fun brightnessMatrix(amount: Float): FloatArray {
    // amount -1..1 -> offset -128..128
    val o = amount * 128f
    return floatArrayOf(1f,0f,0f,0f,o, 0f,1f,0f,0f,o, 0f,0f,1f,0f,o, 0f,0f,0f,1f,0f)
}
fun contrastMatrix(amount: Float): FloatArray {
    val c = 1f + amount // amount -1..1
    val o = (1f - c) * 127.5f
    return floatArrayOf(c,0f,0f,0f,o, 0f,c,0f,0f,o, 0f,0f,c,0f,o, 0f,0f,0f,1f,0f)
}
fun grayscaleMatrix(s: Float): FloatArray {
    val g = floatArrayOf(
        0.2126f,0.7152f,0.0722f,0f,0f,
        0.2126f,0.7152f,0.0722f,0f,0f,
        0.2126f,0.7152f,0.0722f,0f,0f,
        0f,0f,0f,1f,0f
    )
    return lerpIdentity(g, s)
}
fun sepiaMatrix(s: Float): FloatArray {
    val sep = floatArrayOf(
        0.393f,0.769f,0.189f,0f,0f,
        0.349f,0.686f,0.168f,0f,0f,
        0.272f,0.534f,0.131f,0f,0f,
        0f,0f,0f,1f,0f
    )
    return lerpIdentity(sep, s)
}
fun invertMatrix(s: Float): FloatArray {
    val inv = floatArrayOf(
        -1f,0f,0f,0f,255f,
        0f,-1f,0f,0f,255f,
        0f,0f,-1f,0f,255f,
        0f,0f,0f,1f,0f
    )
    return lerpIdentity(inv, s)
}
fun temperatureMatrix(s: Float): FloatArray {
    // warm shift
    val m = floatArrayOf(
        1f + 0.25f * s,0f,0f,0f,0f,
        0f,1f,0f,0f,0f,
        0f,0f,1f - 0.25f * s,0f,0f,
        0f,0f,0f,1f,0f
    )
    return m
}
fun saturationMatrix(s: Float): FloatArray {
    // s 0..1 blends toward grayscale
    return grayscaleMatrix(1f - s)
}
fun lerpIdentity(m: FloatArray, s: Float): FloatArray {
    val id = sexagesimalMatrix()
    return FloatArray(20) { i -> id[i] + (m[i] - id[i]) * s.coerceIn(0f, 1f) }
}

fun colorMatrixFor(effects: List<AppliedEffect>): ColorMatrix? {
    var acc: FloatArray? = null
    fun add(m: FloatArray) { acc = if (acc == null) m else mulMatrix(m, acc!!) }
    for (e in effects.filter { it.enabled }) {
        val s = ((e.strength - 0.5f) * 2f).coerceIn(-1f, 1f)
        when (e.id) {
            EffectId.BRIGHTNESS.name -> add(brightnessMatrix(s))
            EffectId.CONTRAST.name, EffectId.LEVELS.name, EffectId.CURVES.name -> add(contrastMatrix(s))
            EffectId.COLOR_BALANCE_HLS.name -> add(saturationMatrix((s + 1f) / 2f))
            EffectId.COLOR_TEMPERATURE.name -> add(temperatureMatrix(s))
            EffectId.CHANNEL_MIXER.name, EffectId.CHANNEL_REMAP.name -> add(
                floatArrayOf(
                    1f + s * 0.3f, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, s * 0.2f, 0f,
                    s * 0.2f, 0f, 1f - s * 0.2f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            EffectId.PALETTE_MAP.name -> add(sepiaMatrix(0.6f + s * 0.3f))
            EffectId.SHADOW_HIGHLIGHT.name -> add(brightnessMatrix(s * 0.5f))
            EffectId.CHROMA_KEY.name -> add(
                // suppress green channel (approximation; true keying is in roadmap shader pass)
                floatArrayOf(
                    1f,0f,0f,0f,0f,
                    0f,0.25f,0f,0f,0f,
                    0f,0f,1f,0f,0f,
                    0f,0f,0f,1f,0f
                )
            )
            EffectId.IRIDESCENCE.name -> add(
                floatArrayOf(
                    1f,0f,s * 0.4f,0f,0f,
                    0f,1f,0f,s * 0.2f,0f,
                    s * 0.4f,0f,1f,0f,0f,
                    0f,0f,0f,1f,0f
                )
            )
            EffectId.DEPTH_MAP.name -> add(grayscaleMatrix(0.85f))
            EffectId.ELECTRIC_EDGES.name, EffectId.FIND_EDGES.name -> add(contrastMatrix(0.7f + s * 0.3f))
            EffectId.BUMP_MAP.name -> add(contrastMatrix(s * 0.8f))
            else -> Unit
        }
    }
    // free-effect aliases
    for (e in effects.filter { it.enabled }) {
        val s = ((e.strength - 0.5f) * 2f).coerceIn(-1f, 1f)
        when (e.id) {
            "GRAYSCALE" -> { val m = grayscaleMatrix((s + 1f) / 2f); acc = if (acc == null) m else mulMatrix(m, acc!!) }
            "SEPIA" -> { val m = sepiaMatrix((s + 1f) / 2f); acc = if (acc == null) m else mulMatrix(m, acc!!) }
            "INVERT" -> { val m = invertMatrix((s + 1f) / 2f); acc = if (acc == null) m else mulMatrix(m, acc!!) }
        }
    }
    return acc?.let { ColorMatrix(it) }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun Modifier.applyLayerEffects(layer: Layer, timeMs: Long): Modifier {
    var m = this
    val blurR = layer.effects.filter { it.enabled }.maxOfOrNull { e ->
        when (e.id) {
            EffectId.GAUSSIAN_BLUR.name, EffectId.BOX_BLUR.name, EffectId.FAST_BOX_BLUR.name,
            EffectId.BLUR_RADIUS.name, EffectId.LENS_BLUR.name, EffectId.CHANNEL_BLUR.name,
            EffectId.COMPOUND_BLUR.name -> 4f + e.strength * 20f
            else -> 0f
        }
    } ?: 0f
    if (blurR > 0.5f) m = m.blur((blurR * PreviewQuality.blurScale()).dp)
    val cm = colorMatrixFor(layer.effects)
    val wobble = if (layer.effects.any { it.enabled && it.id in setOf(EffectId.TWITCH.name, EffectId.TURBULENT_DISPLACE.name, EffectId.TWITCH_FREE.name) })
        sin(timeMs / 90.0).toFloat() * 2f else 0f
    val zoomPulse = if (layer.effects.any { it.enabled && it.id == EffectId.ZOOM_STREAKS.name })
        1f + sin(timeMs / 300.0).toFloat() * 0.03f else 1f
    m = m.graphicsLayer {
        translationX = wobble
        scaleX *= zoomPulse; scaleY *= zoomPulse
    }
    if (cm != null) {
        val matrix = cm
        m = m.drawWithContent {
            val canvas = drawContext.canvas.nativeCanvas
            val paint = android.graphics.Paint().apply {
                colorFilter = android.graphics.ColorMatrixColorFilter(matrix.values)
            }
            val layerId = canvas.saveLayer(null, paint)
            drawContent()
            canvas.restoreToCount(layerId)
        }
    }
    return m
}

fun isProceduralOverlay(effectId: String): Boolean = effectId in setOf(
    EffectId.VIGNETTE.name, EffectId.FILL.name, EffectId.BORDER.name, EffectId.PIXELATE_LED.name,
    EffectId.STARFIELD.name, EffectId.FRACTAL_NOISE.name, EffectId.LIGHTNING.name,
    EffectId.PARTICULATE.name, EffectId.LENS_FLARE.name, EffectId.FOUR_COLOR_GRADIENT.name,
    EffectId.CONTOUR_GRADIENT.name, EffectId.CONTOUR_LINES.name, EffectId.CONTOUR_STRIPS.name,
    EffectId.HALFTONE.name, EffectId.GLASS.name, EffectId.LIQUID_GLASS.name,
    EffectId.AUDIO_SPECTRUM.name, EffectId.LIGHT_SWEEP.name, EffectId.RIBBON.name,
    EffectId.TUNNEL.name, EffectId.LINEAR_STREAKS.name, EffectId.SPIN_STREAKS.name
)
