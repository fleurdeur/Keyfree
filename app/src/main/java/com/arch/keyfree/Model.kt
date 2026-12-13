package com.arch.keyfree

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
    var parentName: String = ""
) {
    fun activeAt(tMs: Long) = visible && tMs in startMs until endMs

    /** Interpolated transform at time t (linear between surrounding keys). */
    fun transformAt(tMs: Long): FloatArray {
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

data class Project(
    val id: String = newId(),
    var name: String = "Untitled",
    var width: Int = 1080, var height: Int = 1920,
    var fps: Int = 30,
    var bgColorArgb: Long = 0xFF000000,
    var layers: MutableList<Layer> = mutableListOf()
) {
    val durationMs: Long get() = maxOf(5000L, layers.maxOfOrNull { it.endMs } ?: 5000L)
    val aspect: Float get() = width.toFloat() / height.toFloat()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("width", width); put("height", height)
        put("fps", fps); put("bg", bgColorArgb); put("app", "Keyfree")
        put("layers", JSONArray().apply { layers.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(o: JSONObject): Project {
            val p = Project(
                id = o.optString("id", newId()), name = o.optString("name", "Untitled"),
                width = o.optInt("width", 1080), height = o.optInt("height", 1920),
                fps = o.optInt("fps", 30), bgColorArgb = o.optLong("bg", 0xFF000000)
            )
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
