package com.arch.keyfree

import java.net.URI
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

enum class LayerType { VIDEO, IMAGE, AUDIO, TEXT, SOLID, SHAPE, MODEL_3D, ADJUSTMENT, NULL, CAMERA }

enum class Easing { LINEAR, BEZIER, EASE_IN, EASE_OUT, EASE_IN_OUT, ELASTIC, BOUNCE, WAVE, STEPS }

enum class EffectCategory { DISTORT, SIMULATION, GENERATE, MOTION, STYLIZE, KEYING, TRANSITION, CONTROLS, COLOR, BLUR }

enum class EffectId(val label: String, val category: EffectCategory, val wasProInKeyflow: Boolean = false) {
    // Free effects (observed in Keyflow's library)
    GAUSSIAN_BLUR("Gaussian Blur", EffectCategory.BLUR),
    BOX_BLUR("Box Blur", EffectCategory.BLUR),
    FAST_BOX_BLUR("Fast Box Blur", EffectCategory.BLUR),
    DIRECTIONAL_BLUR("Directional Blur", EffectCategory.BLUR),
    CHANNEL_BLUR("Channel Blur", EffectCategory.BLUR),
    COMPOUND_BLUR("Compound Blur", EffectCategory.BLUR),
    BLUR_RADIUS("Blur", EffectCategory.BLUR),
    GRAYSCALE("Grayscale", EffectCategory.COLOR),
    SEPIA("Sepia", EffectCategory.COLOR),
    INVERT("Invert", EffectCategory.COLOR),
    BRIGHTNESS("Brightness", EffectCategory.COLOR),
    CONTRAST("Contrast", EffectCategory.COLOR),
    HUE_SATURATION("Hue / Saturation", EffectCategory.COLOR),
    RGB_SPLIT("RGB Split", EffectCategory.STYLIZE),
    DISSOLVE("Dissolve", EffectCategory.TRANSITION),
    FIND_EDGES_FREE("Find Edges (basic)", EffectCategory.STYLIZE),
    TWITCH_FREE("Twitch (basic)", EffectCategory.DISTORT),
    VIGNETTE("Vignette", EffectCategory.STYLIZE),
    FILL("Fill", EffectCategory.CONTROLS),
    DROP_SHADOW("Drop Shadow", EffectCategory.STYLIZE),
    BORDER("Border", EffectCategory.STYLIZE),
    PIXELATE_LED("Pixelate / LED", EffectCategory.STYLIZE),
    REPEATER("Repeater", EffectCategory.CONTROLS),

    // Vault effects in Keyflow (signer-encrypted there; all free here)
    AUDIO_SPECTRUM("Audio Spectrum", EffectCategory.GENERATE, true),
    BUMP_MAP("Bump Map", EffectCategory.STYLIZE, true),
    CHANNEL_MIXER("Channel Mixer", EffectCategory.COLOR, true),
    CHANNEL_REMAP("Channel Remap", EffectCategory.COLOR, true),
    CHROMA_KEY("Chroma Key", EffectCategory.KEYING, true),
    CHROMATIC_ABERRATION("Chromatic Aberration", EffectCategory.STYLIZE, true),
    COLOR_BALANCE_HLS("Color Balance (HLS)", EffectCategory.COLOR, true),
    COLOR_TEMPERATURE("Color Temperature", EffectCategory.COLOR, true),
    CONTOUR_GRADIENT("Contour Gradient", EffectCategory.GENERATE, true),
    CONTOUR_LINES("Contour Lines", EffectCategory.GENERATE, true),
    CONTOUR_STRIPS("Contour Strips", EffectCategory.GENERATE, true),
    CURVES("Curves", EffectCategory.COLOR, true),
    DEPTH_MAP("Depth Map", EffectCategory.STYLIZE, true),
    ELECTRIC_EDGES("Electric Edges", EffectCategory.STYLIZE, true),
    FIND_EDGES("Find Edges", EffectCategory.STYLIZE, true),
    FOUR_COLOR_GRADIENT("Four Color Gradient", EffectCategory.GENERATE, true),
    FRACTAL_NOISE("Fractal Noise", EffectCategory.GENERATE, true),
    GLASS("Glass", EffectCategory.DISTORT, true),
    GLOW("Glow", EffectCategory.STYLIZE, true),
    HALFTONE("Halftone", EffectCategory.STYLIZE, true),
    IRIDESCENCE("Iridescence", EffectCategory.STYLIZE, true),
    LENS_BLUR("Lens Blur", EffectCategory.BLUR, true),
    LENS_FLARE("Lens Flare", EffectCategory.GENERATE, true),
    LEVELS("Levels", EffectCategory.COLOR, true),
    LIGHT_SWEEP("Light Sweep", EffectCategory.GENERATE, true),
    LIGHTNING("Lightning", EffectCategory.SIMULATION, true),
    LINEAR_STREAKS("Linear Streaks", EffectCategory.MOTION, true),
    LIQUID_GLASS("Liquid Glass", EffectCategory.DISTORT, true),
    MAGNIFY_BACKGROUND("Magnify Background", EffectCategory.DISTORT, true),
    PALETTE_MAP("Palette Map", EffectCategory.STYLIZE, true),
    PARTICULATE("Particles (Particular-style)", EffectCategory.SIMULATION, true),
    RADIAL_WIPE("Radial Wipe", EffectCategory.TRANSITION, true),
    RASTER_EXTRUDE("Raster Extrude", EffectCategory.DISTORT, true),
    REORIENT_SPHERE_360("Reorient Sphere 360", EffectCategory.DISTORT, true),
    RIBBON("Ribbon", EffectCategory.MOTION, true),
    SHADOW_HIGHLIGHT("Shadow / Highlight", EffectCategory.COLOR, true),
    SHAPE_BOX("3D Box", EffectCategory.GENERATE, true),
    SHAPE_CUBE("3D Cube", EffectCategory.GENERATE, true),
    SHAPE_ELLIPSOID("3D Ellipsoid", EffectCategory.GENERATE, true),
    SHAPE_HEXAGONAL_PRISM("3D Hexagonal Prism", EffectCategory.GENERATE, true),
    SHAPE_HOLLOW_BOX("3D Hollow Box", EffectCategory.GENERATE, true),
    SHAPE_OCTAHEDRON("3D Octahedron", EffectCategory.GENERATE, true),
    SHAPE_PYRAMID("3D Pyramid", EffectCategory.GENERATE, true),
    SHAPE_STAR_POLYHEDRON("3D Star Polyhedron", EffectCategory.GENERATE, true),
    SHAPE_STAR_PRISM("3D Star Prism", EffectCategory.GENERATE, true),
    SHAPE_THREE_AXIS_CROSS("3D Three-Axis Cross", EffectCategory.GENERATE, true),
    SHAPE_TORUS("3D Torus", EffectCategory.GENERATE, true),
    SPIN_STREAKS("Spin Streaks", EffectCategory.MOTION, true),
    STARFIELD("Starfield", EffectCategory.GENERATE, true),
    TUNNEL("Tunnel", EffectCategory.DISTORT, true),
    TURBULENT_DISPLACE("Turbulent Displace", EffectCategory.DISTORT, true),
    TWITCH("Twitch", EffectCategory.DISTORT, true),
    VIEWER_360("360 Viewer", EffectCategory.DISTORT, true),
    ZOOM_STREAKS("Zoom Streaks", EffectCategory.MOTION, true);

    companion object {
        fun fromName(n: String): EffectId? = entries.firstOrNull { it.name == n }
        fun byLabel(q: String) = entries.filter { it.label.contains(q, true) || it.name.contains(q, true) }
    }
}

data class AppliedEffect(
    val id: String,
    var strength: Float = 0.5f,
    var enabled: Boolean = true
) {
    fun def(): EffectId? = EffectId.fromName(id)
}

data class Keyframe(
    val timeMs: Long,
    var x: Float, var y: Float, var scale: Float, var rotation: Float, var opacity: Float,
    var easing: Easing = Easing.LINEAR
)

data class Mask(
    var shape: String = "RECT", // RECT, ELLIPSE, PEN, ROTO
    var feather: Float = 0.1f,
    var opacity: Float = 1f,
    var inverted: Boolean = false,
    var expansion: Float = 0f,
    var path: String? = null // PNG mask (roto), in filesDir/masks
)

data class PuppetPin(var x: Float, var y: Float, var stiff: Boolean = false)

data class TextAnimator(
    var unit: String = "CHAR", // CHAR, WORD, LINE
    var property: String = "RISE", // RISE, FADE, SCALE, ROTATE
    var strength: Float = 0.5f,
    var delayMs: Long = 60,
    var durationMs: Long = 500,
    var name: String = "" // Animator 1, Animator 2…
)

data class Behaviour(
    var kind: String = "OSCILLATE", // LINK, NOISE, OSCILLATE, LOOP, STEPS
    var target: String = "", // property name on layer (OPACITY, X, Y, SCALE, ROTATION)
    var amount: Float = 0.3f,
    var speedHz: Float = 1f,
    var sourceLayer: String = ""
)

data class ParamSlider(
    var name: String = "Param",
    var value: Float = 0f, // -1..1, rest = 0
    var drives: String = "ROTATION" // ROTATION, SCALE, X, Y, OPACITY
)

data class Layer(
    val id: String = newId(),
    var type: LayerType = LayerType.TEXT,
    var name: String = "Layer",
    var uri: String? = null,
    var text: String = "Text",
    var colorArgb: Long = 0xFF6C4CF1,
    var fontSizeSp: Float = 36f,
    // transform, normalized: x/y = fraction of canvas (0..1 from top-left), base values
    var x: Float = 0.5f, var y: Float = 0.5f, var scale: Float = 1f,
    var rotation: Float = 0f, var opacity: Float = 1f,
    var startMs: Long = 0, var endMs: Long = 5000,
    var visible: Boolean = true,
    var effects: MutableList<AppliedEffect> = mutableListOf(),
    var keyframes: MutableList<Keyframe> = mutableListOf(),
    var masks: MutableList<Mask> = mutableListOf(),
    var puppetPins: MutableList<PuppetPin> = mutableListOf(),
    var expression: String = "",
    var speedRamp: Boolean = false,
    var motionBlur: Boolean = false,
    var stabilizable: Boolean = false,
    var modelClip: String = "",
    var is3d: Boolean = false,
    var parentName: String = "",
    var fontName: String = "",
    var groupName: String = "",
    var shapePoints: MutableList<PuppetPin> = mutableListOf(),
    var trimStart: Float = 0f, var trimEnd: Float = 1f, var shapeClosed: Boolean = false,
    var textAnimators: MutableList<TextAnimator> = mutableListOf(),
    var behaviours: MutableList<Behaviour> = mutableListOf(),
    var parameters: MutableList<ParamSlider> = mutableListOf(),
    var trackingPoints: MutableList<PuppetPin> = mutableListOf(),
    var groundSet: Boolean = false,
    var stabilizerOn: Boolean = false,
    var stabilizerSmoothness: Float = 0.6f,
    var stabilizerMethod: String = "POSITION", // POSITION, POS_SCALE_ROTATE
    var warpOn: Boolean = false,
    var warpPoints: MutableList<PuppetPin> = mutableListOf(),
    var collapsedTransform: Boolean = false,
    var cameraAperture: Float = 0.3f,
    var cameraFocus: Float = 0.5f,
    var angleOfView: Float = 50f,
    var irisShape: String = "Circle", // Circle, Hexagon, Triangle
    var irisRotation: Float = 0f,
    var highlightBoost: Float = 0f,
    var highlightThreshold: Float = 0.8f,
    var dofEnabled: Boolean = false,
    var shapeGradient: Boolean = false,
    var labelColorArgb: Long = 0, // 0 = automatic (by type); else timeline track colour
    var flipH: Boolean = false,
    var flipV: Boolean = false,
    var textAlign: Int = 1, // 0 left, 1 center, 2 right
    var paragraphBox: Boolean = false,
    var textSpacing: Float = 0f,
    var lineHeight: Float = 1.2f,
    // 3D / rig / light / material state (stored; rendered where the engine supports it)
    var autoColliders: Boolean = false,
    var colliderRadius: Float = 0.5f,
    var lightIntensity: Float = 0.7f,
    var lightCone: Float = 45f,
    var lightFeather: Float = 0.4f,
    var lightFalloff: Float = 0.5f,
    var castsShadows: Boolean = true,
    var shadowDarkness: Float = 0.6f,
    var shadowSoftness: Float = 0.4f,
    var boneReach: Float = 0.6f,
    var boneSoftness: Float = 0.5f,
    var brushSize: Float = 30f,
    var morphs: MutableList<ParamSlider> = mutableListOf(),
    var materialStyle: String = "Realistic", // Realistic, Toon
    var envUri: String = "",
    var metal: Boolean = false,
    var hideBones: Boolean = false,
    var xray: Boolean = false,
    var shadowFloor: Boolean = false,
    var floorOffset: Float = 0f,
    var clipSpeed: Float = 1f,
    var clipLoop: Boolean = true,
    var clipStart: Float = 0f,
    // Shape / vector
    var taperStart: Float = 0f, var taperEnd: Float = 0f, var taperEase: Float = 0.5f,
    var trimCap: String = "Round", var trimJoin: String = "Round",
    var dashOn: Boolean = false, var dashGap: Float = 8f, var dashOffset: Float = 0f,
    var evenOdd: Boolean = false, var shapeGradientType: String = "Linear",
    // Text path options
    var pathReverse: Boolean = false, var pathPerp: Boolean = false,
    var pathForceAlign: Boolean = false, var pathMarginStart: Float = 0f, var pathMarginEnd: Float = 0f,
    // Puppet physics
    var puppetDensity: Float = 0.5f, var puppetExpansion: Float = 0f,
    var swaySpeed: Float = 1f, var swayStrength: Float = 0.5f, var swayWave: Float = 0.5f,
    var swayTip: Float = 0.5f, var swayRandom: Float = 0.3f, var swaySeed: Float = 1f,
    var physStiffness: Float = 0.5f, var physDamping: Float = 0.5f, var physGravity: Float = 0.5f, var physWind: Float = 0.2f,
    // Roto
    var rotoEdge: Float = 0.5f, var rotoSmooth: Float = 0.5f
) {
    fun activeAt(tMs: Long) = visible && tMs in startMs until endMs

    /** Interpolated transform at time t incl. parameters, behaviours and expression. */
    fun transformAt(tMs: Long): FloatArray {
        // LOOP behaviour: wrap time inside the layer span for the base interpolation.
        var baseTime = tMs
        if (behaviours.any { it.kind == "LOOP" } && endMs > startMs) {
            val span = endMs - startMs
            baseTime = startMs + ((tMs - startMs).mod(span))
        }
        val v = interpAt(baseTime)
        // Parameters (sliders) drive properties additively.
        for (p in parameters) {
            when (p.drives) {
                "ROTATION" -> v[3] += p.value * 45f
                "SCALE" -> v[2] = (v[2] + p.value * 0.6f).coerceAtLeast(0.05f)
                "X" -> v[0] += p.value * 0.25f
                "Y" -> v[1] += p.value * 0.25f
                "OPACITY" -> v[4] = (v[4] + p.value * 0.7f).coerceIn(0f, 1f)
            }
        }
        // Behaviours (visual cards).
        val tSec = (tMs - startMs) / 1000f
        for (b in behaviours) {
            when (b.kind) {
                "OSCILLATE" -> {
                    val w = kotlin.math.sin(tSec * b.speedHz * 6.28318f) * b.amount
                    when (b.target) {
                        "OPACITY" -> v[4] = (v[4] + w).coerceIn(0f, 1f)
                        "ROTATION" -> v[3] += w * 45f
                        "SCALE" -> v[2] = (v[2] + w * 0.4f).coerceAtLeast(0.05f)
                        "X" -> v[0] += w * 0.2f
                        "Y" -> v[1] += w * 0.2f
                    }
                }
                "NOISE" -> {
                    val n = (kotlin.math.sin(tSec * b.speedHz * 12.9f) + kotlin.math.sin(tSec * b.speedHz * 78.2f) * 0.5f) / 1.5f
                    when (b.target) {
                        "OPACITY" -> v[4] = (v[4] + n * b.amount).coerceIn(0f, 1f)
                        "ROTATION" -> v[3] += n * b.amount * 30f
                        "SCALE" -> v[2] = (v[2] + n * b.amount * 0.3f).coerceAtLeast(0.05f)
                        "X" -> v[0] += n * b.amount * 0.15f
                        "Y" -> v[1] += n * b.amount * 0.15f
                    }
                }
                "STEPS" -> {
                    val stepped = (tSec * b.speedHz).toInt() / maxOf(1, (b.speedHz * 2).toInt())
                    when (b.target) {
                        "OPACITY" -> v[4] = ((stepped % 2) * b.amount + v[4] * 0.4f).coerceIn(0f, 1f)
                        else -> v[3] += (stepped % 8) * b.amount * 10f
                    }
                }
                "LINK" -> Unit // source-layer link is resolved by the editor preview pass (documented)
            }
        }
        // Expression (own evaluator): result overrides opacity when it parses.
        if (expression.isNotBlank()) {
            val r = Expr.evaluate(expression, mapOf(
                "time" to tSec, "value" to v[4], "opacity" to v[4],
                "x" to v[0], "y" to v[1], "scale" to v[2], "rotation" to v[3]
            ))
            if (r != null) v[4] = r.coerceIn(0f, 1f)
        }
        return v
    }

    private fun interpAt(tMs: Long): FloatArray {
        if (keyframes.isEmpty()) return floatArrayOf(x, y, scale, rotation, opacity)
        val ks = keyframes.sortedBy { it.timeMs }
        if (tMs <= ks.first().timeMs) return ks.first().vec()
        if (tMs >= ks.last().timeMs) return ks.last().vec()
        for (i in 0 until ks.size - 1) {
            val a = ks[i]; val b = ks[i + 1]
            if (tMs in a.timeMs..b.timeMs) {
                val u = if (b.timeMs == a.timeMs) 0f else (tMs - a.timeMs).toFloat() / (b.timeMs - a.timeMs)
                val e = applyEasing(u, b.easing)
                return floatArrayOf(
                    a.x + (b.x - a.x) * e, a.y + (b.y - a.y) * e,
                    a.scale + (b.scale - a.scale) * e,
                    a.rotation + (b.rotation - a.rotation) * e,
                    a.opacity + (b.opacity - a.opacity) * e
                )
            }
        }
        return ks.last().vec()
    }

    fun setKeyframeAt(tMs: Long) {
        keyframes.removeAll { it.timeMs == tMs }
        keyframes.add(Keyframe(tMs, x, y, scale, rotation, opacity))
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("type", type.name); put("name", name)
        put("uri", uri ?: JSONObject.NULL); put("text", text); put("color", colorArgb)
        put("fontSize", fontSizeSp.toDouble())
        put("x", x.toDouble()); put("y", y.toDouble()); put("scale", scale.toDouble())
        put("rotation", rotation.toDouble()); put("opacity", opacity.toDouble())
        put("start", startMs); put("end", endMs); put("visible", visible)
        put("speedRamp", speedRamp); put("motionBlur", motionBlur); put("is3d", is3d)
        put("modelClip", modelClip); put("expression", expression); put("parent", parentName)
        put("effects", JSONArray().apply {
            effects.forEach { put(JSONObject().apply {
                put("id", it.id); put("strength", it.strength.toDouble()); put("enabled", it.enabled)
            }) }
        })
        put("keyframes", JSONArray().apply {
            keyframes.forEach { put(JSONObject().apply {
                put("t", it.timeMs); put("x", it.x.toDouble()); put("y", it.y.toDouble())
                put("s", it.scale.toDouble()); put("r", it.rotation.toDouble()); put("o", it.opacity.toDouble())
                put("e", it.easing.name)
            }) }
        })
        put("masks", JSONArray().apply {
            masks.forEach { put(JSONObject().apply {
                put("shape", it.shape); put("feather", it.feather.toDouble())
                put("opacity", it.opacity.toDouble()); put("inverted", it.inverted)
                put("expansion", it.expansion.toDouble()); put("path", it.path ?: JSONObject.NULL)
            }) }
        })
        put("pins", JSONArray().apply {
            puppetPins.forEach { put(JSONObject().apply {
                put("x", it.x.toDouble()); put("y", it.y.toDouble()); put("stiff", it.stiff)
            }) }
        })
        put("fontName", fontName); put("groupName", groupName)
        put("trimStart", trimStart.toDouble()); put("trimEnd", trimEnd.toDouble()); put("shapeClosed", shapeClosed)
        put("groundSet", groundSet); put("stabilizerOn", stabilizerOn)
        put("stabilizerSmoothness", stabilizerSmoothness.toDouble()); put("stabilizerMethod", stabilizerMethod)
        put("warpOn", warpOn); put("collapsedTransform", collapsedTransform)
        put("cameraAperture", cameraAperture.toDouble()); put("cameraFocus", cameraFocus.toDouble())
        put("angleOfView", angleOfView.toDouble()); put("irisShape", irisShape); put("irisRotation", irisRotation.toDouble())
        put("highlightBoost", highlightBoost.toDouble()); put("highlightThreshold", highlightThreshold.toDouble())
        put("dofEnabled", dofEnabled)
        put("shapeGradient", shapeGradient); put("labelColor", labelColorArgb)
        put("flipH", flipH); put("flipV", flipV)
        put("textAlign", textAlign); put("paragraphBox", paragraphBox)
        put("textSpacing", textSpacing.toDouble()); put("lineHeight", lineHeight.toDouble())
        put("autoColliders", autoColliders); put("colliderRadius", colliderRadius.toDouble())
        put("lightIntensity", lightIntensity.toDouble()); put("lightCone", lightCone.toDouble())
        put("lightFeather", lightFeather.toDouble()); put("lightFalloff", lightFalloff.toDouble())
        put("castsShadows", castsShadows); put("shadowDarkness", shadowDarkness.toDouble()); put("shadowSoftness", shadowSoftness.toDouble())
        put("boneReach", boneReach.toDouble()); put("boneSoftness", boneSoftness.toFloat().toDouble()); put("brushSize", brushSize.toDouble())
        put("materialStyle", materialStyle); put("envUri", envUri); put("metal", metal)
        put("hideBones", hideBones); put("xray", xray); put("shadowFloor", shadowFloor); put("floorOffset", floorOffset.toDouble())
        put("clipSpeed", clipSpeed.toDouble()); put("clipLoop", clipLoop); put("clipStart", clipStart.toDouble())
        put("taperStart", taperStart.toDouble()); put("taperEnd", taperEnd.toDouble()); put("taperEase", taperEase.toDouble())
        put("trimCap", trimCap); put("trimJoin", trimJoin); put("dashOn", dashOn); put("dashGap", dashGap.toDouble()); put("dashOffset", dashOffset.toDouble())
        put("evenOdd", evenOdd); put("shapeGradientType", shapeGradientType)
        put("pathReverse", pathReverse); put("pathPerp", pathPerp); put("pathForceAlign", pathForceAlign)
        put("pathMarginStart", pathMarginStart.toDouble()); put("pathMarginEnd", pathMarginEnd.toDouble())
        put("puppetDensity", puppetDensity.toDouble()); put("puppetExpansion", puppetExpansion.toDouble())
        put("swaySpeed", swaySpeed.toDouble()); put("swayStrength", swayStrength.toDouble()); put("swayWave", swayWave.toDouble())
        put("swayTip", swayTip.toDouble()); put("swayRandom", swayRandom.toDouble()); put("swaySeed", swaySeed.toDouble())
        put("physStiffness", physStiffness.toDouble()); put("physDamping", physDamping.toDouble())
        put("physGravity", physGravity.toDouble()); put("physWind", physWind.toDouble())
        put("rotoEdge", rotoEdge.toDouble()); put("rotoSmooth", rotoSmooth.toDouble())
        put("morphs", JSONArray().apply {
            morphs.forEach { put(JSONObject().apply { put("name", it.name); put("value", it.value.toDouble()); put("drives", it.drives) }) }
        })
        fun pinsJson(list: List<PuppetPin>) = JSONArray().apply {
            list.forEach { put(JSONObject().apply { put("x", it.x.toDouble()); put("y", it.y.toDouble()); put("stiff", it.stiff) }) }
        }
        put("shapePoints", pinsJson(shapePoints)); put("trackingPoints", pinsJson(trackingPoints)); put("warpPoints", pinsJson(warpPoints))
        put("textAnimators", JSONArray().apply {
            textAnimators.forEach { put(JSONObject().apply {
                put("unit", it.unit); put("property", it.property); put("strength", it.strength.toDouble())
                put("delay", it.delayMs); put("duration", it.durationMs); put("name", it.name)
            }) }
        })
        put("behaviours", JSONArray().apply {
            behaviours.forEach { put(JSONObject().apply {
                put("kind", it.kind); put("target", it.target); put("amount", it.amount.toDouble())
                put("speed", it.speedHz.toDouble()); put("source", it.sourceLayer)
            }) }
        })
        put("parameters", JSONArray().apply {
            parameters.forEach { put(JSONObject().apply {
                put("name", it.name); put("value", it.value.toDouble()); put("drives", it.drives)
            }) }
        })
    }

    companion object {
        fun fromJson(o: JSONObject): Layer {
            val l = Layer(
                id = o.optString("id", newId()),
                type = runCatching { LayerType.valueOf(o.optString("type", "TEXT")) }.getOrDefault(LayerType.TEXT),
                name = o.optString("name", "Layer"),
                uri = if (o.isNull("uri")) null else o.optString("uri").ifBlank { null },
                text = o.optString("text", "Text"),
                colorArgb = o.optLong("color", 0xFF6C4CF1),
                fontSizeSp = o.optDouble("fontSize", 36.0).toFloat(),
                x = o.optDouble("x", 0.5).toFloat(), y = o.optDouble("y", 0.5).toFloat(),
                scale = o.optDouble("scale", 1.0).toFloat(),
                rotation = o.optDouble("rotation", 0.0).toFloat(),
                opacity = o.optDouble("opacity", 1.0).toFloat(),
                startMs = o.optLong("start", 0), endMs = o.optLong("end", 5000),
                visible = o.optBoolean("visible", true),
                speedRamp = o.optBoolean("speedRamp", false),
                motionBlur = o.optBoolean("motionBlur", false),
                is3d = o.optBoolean("is3d", false),
                modelClip = o.optString("modelClip", ""),
                expression = o.optString("expression", ""),
                parentName = o.optString("parent", "")
            )
            o.optJSONArray("effects")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { e ->
                    l.effects.add(AppliedEffect(e.optString("id"), e.optDouble("strength", 0.5).toFloat(), e.optBoolean("enabled", true)))
                }
            }
            o.optJSONArray("keyframes")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { k ->
                    l.keyframes.add(Keyframe(
                        k.optLong("t"), k.optDouble("x", 0.5).toFloat(), k.optDouble("y", 0.5).toFloat(),
                        k.optDouble("s", 1.0).toFloat(), k.optDouble("r", 0.0).toFloat(), k.optDouble("o", 1.0).toFloat(),
                        runCatching { Easing.valueOf(k.optString("e", "LINEAR")) }.getOrDefault(Easing.LINEAR)
                    ))
                }
            }
            o.optJSONArray("masks")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { m ->
                    l.masks.add(Mask(m.optString("shape", "RECT"), m.optDouble("feather", 0.1).toFloat(),
                        m.optDouble("opacity", 1.0).toFloat(), m.optBoolean("inverted", false), m.optDouble("expansion", 0.0).toFloat(),
                        if (m.isNull("path")) null else m.optString("path").ifBlank { null }))
                }
            }
            o.optJSONArray("pins")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { p ->
                    l.puppetPins.add(PuppetPin(p.optDouble("x", 0.5).toFloat(), p.optDouble("y", 0.5).toFloat(), p.optBoolean("stiff", false)))
                }
            }
            l.fontName = o.optString("fontName", ""); l.groupName = o.optString("groupName", "")
            l.trimStart = o.optDouble("trimStart", 0.0).toFloat(); l.trimEnd = o.optDouble("trimEnd", 1.0).toFloat()
            l.shapeClosed = o.optBoolean("shapeClosed", false); l.groundSet = o.optBoolean("groundSet", false)
            l.stabilizerOn = o.optBoolean("stabilizerOn", false)
            l.stabilizerSmoothness = o.optDouble("stabilizerSmoothness", 0.6).toFloat()
            l.stabilizerMethod = o.optString("stabilizerMethod", "POSITION"); l.warpOn = o.optBoolean("warpOn", false)
            l.collapsedTransform = o.optBoolean("collapsedTransform", false)
            l.cameraAperture = o.optDouble("cameraAperture", 0.3).toFloat(); l.cameraFocus = o.optDouble("cameraFocus", 0.5).toFloat()
            l.angleOfView = o.optDouble("angleOfView", 50.0).toFloat()
            l.irisShape = o.optString("irisShape", "Circle"); l.irisRotation = o.optDouble("irisRotation", 0.0).toFloat()
            l.highlightBoost = o.optDouble("highlightBoost", 0.0).toFloat()
            l.highlightThreshold = o.optDouble("highlightThreshold", 0.8).toFloat()
            l.dofEnabled = o.optBoolean("dofEnabled", false)
            l.shapeGradient = o.optBoolean("shapeGradient", false)
            l.labelColorArgb = o.optLong("labelColor", 0); l.flipH = o.optBoolean("flipH", false); l.flipV = o.optBoolean("flipV", false)
            l.textAlign = o.optInt("textAlign", 1); l.paragraphBox = o.optBoolean("paragraphBox", false)
            l.textSpacing = o.optDouble("textSpacing", 0.0).toFloat(); l.lineHeight = o.optDouble("lineHeight", 1.2).toFloat()
            l.autoColliders = o.optBoolean("autoColliders", false); l.colliderRadius = o.optDouble("colliderRadius", 0.5).toFloat()
            l.lightIntensity = o.optDouble("lightIntensity", 0.7).toFloat(); l.lightCone = o.optDouble("lightCone", 45.0).toFloat()
            l.lightFeather = o.optDouble("lightFeather", 0.4).toFloat(); l.lightFalloff = o.optDouble("lightFalloff", 0.5).toFloat()
            l.castsShadows = o.optBoolean("castsShadows", true); l.shadowDarkness = o.optDouble("shadowDarkness", 0.6).toFloat(); l.shadowSoftness = o.optDouble("shadowSoftness", 0.4).toFloat()
            l.boneReach = o.optDouble("boneReach", 0.6).toFloat(); l.boneSoftness = o.optDouble("boneSoftness", 0.5).toFloat(); l.brushSize = o.optDouble("brushSize", 30.0).toFloat()
            l.materialStyle = o.optString("materialStyle", "Realistic"); l.envUri = o.optString("envUri", "")
            l.metal = o.optBoolean("metal", false); l.hideBones = o.optBoolean("hideBones", false); l.xray = o.optBoolean("xray", false)
            l.shadowFloor = o.optBoolean("shadowFloor", false); l.floorOffset = o.optDouble("floorOffset", 0.0).toFloat()
            l.clipSpeed = o.optDouble("clipSpeed", 1.0).toFloat(); l.clipLoop = o.optBoolean("clipLoop", true); l.clipStart = o.optDouble("clipStart", 0.0).toFloat()
            l.taperStart = o.optDouble("taperStart", 0.0).toFloat(); l.taperEnd = o.optDouble("taperEnd", 0.0).toFloat(); l.taperEase = o.optDouble("taperEase", 0.5).toFloat()
            l.trimCap = o.optString("trimCap", "Round"); l.trimJoin = o.optString("trimJoin", "Round")
            l.dashOn = o.optBoolean("dashOn", false); l.dashGap = o.optDouble("dashGap", 8.0).toFloat(); l.dashOffset = o.optDouble("dashOffset", 0.0).toFloat()
            l.evenOdd = o.optBoolean("evenOdd", false); l.shapeGradientType = o.optString("shapeGradientType", "Linear")
            l.pathReverse = o.optBoolean("pathReverse", false); l.pathPerp = o.optBoolean("pathPerp", false); l.pathForceAlign = o.optBoolean("pathForceAlign", false)
            l.pathMarginStart = o.optDouble("pathMarginStart", 0.0).toFloat(); l.pathMarginEnd = o.optDouble("pathMarginEnd", 0.0).toFloat()
            l.puppetDensity = o.optDouble("puppetDensity", 0.5).toFloat(); l.puppetExpansion = o.optDouble("puppetExpansion", 0.0).toFloat()
            l.swaySpeed = o.optDouble("swaySpeed", 1.0).toFloat(); l.swayStrength = o.optDouble("swayStrength", 0.5).toFloat(); l.swayWave = o.optDouble("swayWave", 0.5).toFloat()
            l.swayTip = o.optDouble("swayTip", 0.5).toFloat(); l.swayRandom = o.optDouble("swayRandom", 0.3).toFloat(); l.swaySeed = o.optDouble("swaySeed", 1.0).toFloat()
            l.physStiffness = o.optDouble("physStiffness", 0.5).toFloat(); l.physDamping = o.optDouble("physDamping", 0.5).toFloat()
            l.physGravity = o.optDouble("physGravity", 0.5).toFloat(); l.physWind = o.optDouble("physWind", 0.2).toFloat()
            l.rotoEdge = o.optDouble("rotoEdge", 0.5).toFloat(); l.rotoSmooth = o.optDouble("rotoSmooth", 0.5).toFloat()
            o.optJSONArray("morphs")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { mm ->
                    l.morphs.add(ParamSlider(mm.optString("name", "Morph"), mm.optDouble("value", 0.0).toFloat(), mm.optString("drives", "MORPH")))
                }
            }
            fun readPins(key: String, into: MutableList<PuppetPin>) {
                o.optJSONArray(key)?.let { arr ->
                    for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { p ->
                        into.add(PuppetPin(p.optDouble("x", 0.5).toFloat(), p.optDouble("y", 0.5).toFloat(), p.optBoolean("stiff", false)))
                    }
                }
            }
            readPins("shapePoints", l.shapePoints); readPins("trackingPoints", l.trackingPoints); readPins("warpPoints", l.warpPoints)
            o.optJSONArray("textAnimators")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { a ->
                    l.textAnimators.add(TextAnimator(a.optString("unit", "CHAR"), a.optString("property", "RISE"),
                        a.optDouble("strength", 0.5).toFloat(), a.optLong("delay", 60), a.optLong("duration", 500),
                        a.optString("name", "")))
                }
            }
            o.optJSONArray("behaviours")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { b ->
                    l.behaviours.add(Behaviour(b.optString("kind", "OSCILLATE"), b.optString("target", ""),
                        b.optDouble("amount", 0.3).toFloat(), b.optDouble("speed", 1.0).toFloat(), b.optString("source", "")))
                }
            }
            o.optJSONArray("parameters")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { p ->
                    l.parameters.add(ParamSlider(p.optString("name", "Param"), p.optDouble("value", 0.0).toFloat(), p.optString("drives", "ROTATION")))
                }
            }
            return l
        }
    }
}

fun Keyframe.vec() = floatArrayOf(x, y, scale, rotation, opacity)

fun applyEasing(u: Float, e: Easing): Float = when (e) {
    Easing.LINEAR -> u
    Easing.EASE_IN -> u * u
    Easing.EASE_OUT -> 1 - (1 - u) * (1 - u)
    Easing.EASE_IN_OUT -> if (u < 0.5f) 2 * u * u else 1 - ((1 - u) * (1 - u)) * 2
    Easing.ELASTIC -> {
        if (u == 0f || u == 1f) u else {
            val c = (2 * kotlin.math.PI / 3).toFloat()
            (Math.pow(2.0, (-10 * u).toDouble()) * Math.sin((u * 10 - 0.75f) * c.toDouble()) + 1).toFloat().coerceIn(-0.2f, 1.2f)
        }
    }
    Easing.BOUNCE -> {
        val n = 7.5625f; val d = 2.75f
        when {
            u < 1 / d -> n * u * u
            u < 2 / d -> n * (u - 1.5f / d).let { it * it } + 0.75f
            u < 2.5f / d -> n * (u - 2.25f / d).let { it * it } + 0.9375f
            else -> n * (u - 2.625f / d).let { it * it } + 0.984375f
        }
    }
    Easing.WAVE -> (1 - kotlin.math.cos(u * 3.14159265f * 2)) / 2
    Easing.STEPS -> kotlin.math.floor(u * 4) / 4
    Easing.BEZIER -> u * u * (3 - 2 * u)
}

data class Marker(var timeMs: Long, var name: String = "")

data class Project(
    val id: String = newId(),
    var name: String = "Untitled",
    var width: Int = 1080, var height: Int = 1920,
    var fps: Int = 30,
    var bgColorArgb: Long = 0xFF000000,
    var layers: MutableList<Layer> = mutableListOf(),
    var markers: MutableList<Marker> = mutableListOf(),
    var sceneFloor: Boolean = false,
    var sceneFog: Boolean = false,
    var sceneBloom: Boolean = false,
    var sceneLensFlare: Boolean = false
) {
    val durationMs: Long get() = maxOf(5000L, layers.maxOfOrNull { it.endMs } ?: 5000L)
    val aspect: Float get() = width.toFloat() / height.toFloat()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("width", width); put("height", height)
        put("fps", fps); put("bg", bgColorArgb); put("app", "Keyfree")
        put("sceneFloor", sceneFloor); put("sceneFog", sceneFog); put("sceneBloom", sceneBloom); put("sceneLensFlare", sceneLensFlare)
        put("markers", JSONArray().apply { markers.forEach { put(JSONObject().apply { put("t", it.timeMs); put("name", it.name) }) } })
        put("layers", JSONArray().apply { layers.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(o: JSONObject): Project {
            val p = Project(
                id = o.optString("id", newId()), name = o.optString("name", "Untitled"),
                width = o.optInt("width", 1080), height = o.optInt("height", 1920),
                fps = o.optInt("fps", 30), bgColorArgb = o.optLong("bg", 0xFF000000)
            )
            p.sceneFloor = o.optBoolean("sceneFloor", false); p.sceneFog = o.optBoolean("sceneFog", false)
            p.sceneBloom = o.optBoolean("sceneBloom", false); p.sceneLensFlare = o.optBoolean("sceneLensFlare", false)
            o.optJSONArray("markers")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { p.markers.add(Marker(it.optLong("t"), it.optString("name", ""))) }
            }
            o.optJSONArray("layers")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { p.layers.add(Layer.fromJson(it)) }
            }
            return p
        }
        fun preset(name: String, w: Int, h: Int, fps: Int) = Project(name = name, width = w, height = h, fps = fps)
    }
}

object ProjectStore {
    fun loadAll(ctx: android.content.Context): MutableList<Project> {
        val f = java.io.File(ctx.filesDir, "projects.json")
        if (!f.exists()) return mutableListOf()
        return runCatching {
            val arr = JSONArray(f.readText())
            MutableList(arr.length()) { Project.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(mutableListOf())
    }
    fun saveAll(ctx: android.content.Context, projects: List<Project>) {
        val arr = JSONArray().apply { projects.forEach { put(it.toJson()) } }
        runCatching { java.io.File(ctx.filesDir, "projects.json").writeText(arr.toString()) }
    }
    fun copyMedia(ctx: android.content.Context, uri: android.net.Uri): String? = runCatching {
        val dir = java.io.File(ctx.filesDir, "media").apply { mkdirs() }
        if (uri.scheme == "file") {
            val src = java.io.File(URI(uri.toString()))
            val out = java.io.File(dir, "${newId()}.${src.extension.ifBlank { "bin" }}")
            src.inputStream().use { input -> out.outputStream().use { input.copyTo(it) } }
            return@runCatching out.absolutePath
        }
        val ext = ctx.contentResolver.getType(uri)?.substringAfter('/', "bin") ?: "bin"
        val out = java.io.File(dir, "${newId()}.$ext")
        ctx.contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } }
        out.absolutePath
    }.getOrNull()

    fun mediaDurationMs(ctx: android.content.Context, path: String): Long {
        val r = android.media.MediaMetadataRetriever()
        return runCatching {
            r.setDataSource(path)
            r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 5000L
        }.getOrDefault(5000L).also { runCatching { r.release() } }
    }
}
