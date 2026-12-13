package com.arch.keyfree

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import org.tensorflow.lite.Interpreter
import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipInputStream

data class ImportedModel(
    val name: String,
    val kind: String, // TFLITE, ONNX, MEDIAPIPE_TASK, PYTORCH, TENSORFLOW_PB, UNKNOWN
    val sizeBytes: Long,
    val compressedBytes: Long,
    val sha256: String,
    val detail: String,
    val storedPath: String,
    val inputShape: String = "",
    val outputShape: String = "",
    val runnable: Boolean = false
) {
    fun toJson() = JSONObject().apply {
        put("name", name); put("kind", kind); put("size", sizeBytes); put("compressed", compressedBytes)
        put("sha", sha256); put("detail", detail); put("path", storedPath)
        put("in", inputShape); put("out", outputShape); put("runnable", runnable)
    }
    companion object {
        fun fromJson(o: JSONObject) = ImportedModel(
            o.optString("name"), o.optString("kind"), o.optLong("size"), o.optLong("compressed"),
            o.optString("sha"), o.optString("detail"), o.optString("path"),
            o.optString("in"), o.optString("out"), o.optBoolean("runnable")
        )
    }
}

/** Keyfree's own custom-model importer: reads, validates, compresses (gzip) and
 *  indexes user-supplied .tflite / .task / .onnx / .pt / .pb models so they can be
 *  reused inside the app (custom depth model, future runtimes). */
object ModelImporter {

    fun indexFile(ctx: Context) = File(ctx.filesDir, "models_index.json")
    fun modelsDir(ctx: Context) = File(ctx.filesDir, "models").apply { mkdirs() }

    fun list(ctx: Context): List<ImportedModel> {
        val f = indexFile(ctx)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> ImportedModel.fromJson(o) } }
        }.getOrDefault(emptyList())
    }

    private fun saveIndex(ctx: Context, models: List<ImportedModel>) {
        val arr = JSONArray().apply { models.forEach { put(it.toJson()) } }
        indexFile(ctx).writeText(arr.toString())
    }

    fun delete(ctx: Context, model: ImportedModel) {
        runCatching { File(model.storedPath).delete() }
        saveIndex(ctx, list(ctx).filter { it.sha256 != model.sha256 })
    }

    /** Blocking IO import. Returns the indexed model or throws with a readable message. */
    fun import(ctx: Context, uri: Uri, displayName: String): ImportedModel {
        val dir = modelsDir(ctx)
        val raw = File(dir, "raw_${System.currentTimeMillis()}.tmp")
        val digest = MessageDigest.getInstance("SHA-256")
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            raw.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    digest.update(buf, 0, n)
                }
            }
        } ?: throw IllegalArgumentException("Could not open the selected file")
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        val size = raw.length()
        val ext = displayName.substringAfterLast('.', "").lowercase()

        // --- classify + inspect ---
        var kind = "UNKNOWN"; var detail = "Unrecognized format"; var runnable = false
        var inShape = ""; var outShape = ""
        val header = ByteArray(8)
        raw.inputStream().use { it.read(header) }
        val isZip = header.size >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
        val isTflite = ext == "tflite" || (header.size >= 8 && String(header, 4, 4) == "TFL3")
        when {
            isTflite -> {
                kind = "TFLITE"
                // Validate with the interpreter and read tensor shapes.
                val shapes = runCatching {
                    val interp = Interpreter(raw, Interpreter.Options())
                    val ins = interp.getInputTensor(0).shape().joinToString("x")
                    val outs = interp.getOutputTensor(0).shape().joinToString("x")
                    val inType = interp.getInputTensor(0).dataType().toString()
                    interp.close()
                    Triple(ins, outs, inType)
                }.getOrNull()
                if (shapes != null) {
                    inShape = shapes.first; outShape = shapes.second
                    detail = "TFLite verified · input ${shapes.first} (${shapes.third}) · output ${shapes.second}"
                    runnable = true
                } else {
                    detail = "TFLite file could not be loaded by the bundled interpreter (corrupt or unsupported version)"
                }
            }
            ext == "task" || (isZip && ext == "task") -> {
                kind = "MEDIAPIPE_TASK"
                val entries = mutableListOf<String>()
                runCatching {
                    raw.inputStream().use { ZipInputStream(it) }.let { zip ->
                        var e = zip.nextEntry
                        while (e != null && entries.size < 6) { entries.add(e.name); e = zip.nextEntry }
                    }
                }
                detail = "MediaPipe task bundle" + if (entries.isNotEmpty()) " (" + entries.joinToString(", ") + ")" else ""
            }
            ext == "onnx" -> { kind = "ONNX"; detail = "ONNX graph — stored for inspection; ONNX runtime is not bundled in this build" }
            ext in listOf("pt", "pth") || isZip && ext in listOf("pt", "pth", "bin") -> {
                kind = "PYTORCH"; detail = "PyTorch checkpoint (ZIP) — stored; convert to TFLite/ONNX to run on-device"
            }
            ext == "pb" -> { kind = "TENSORFLOW_PB"; detail = "TensorFlow frozen graph (protobuf) — stored; convert to TFLite to run on-device" }
            ext == "mlmodel" || ext == "mlpackage" -> { kind = "COREML"; detail = "CoreML model — stored; not runnable on Android" }
            else -> detail = "Stored as-is (unknown format: .$ext)"
        }

        // --- automatically compress for storage (gzip), keep ratio in the index ---
        val stored = File(dir, "$sha.gz")
        GZIPOutputStream(stored.outputStream()).use { gz ->
            raw.inputStream().use { it.copyTo(gz) }
        }
        raw.delete()
        val model = ImportedModel(
            name = displayName, kind = kind, sizeBytes = size, compressedBytes = stored.length(),
            sha256 = sha, detail = detail, storedPath = stored.absolutePath,
            inputShape = inShape, outputShape = outShape, runnable = runnable
        )
        val all = list(ctx).filter { it.sha256 != sha } + model
        saveIndex(ctx, all)
        return model
    }

    /** Decompress an imported model back to a temp raw file for runtime use. */
    fun materialize(ctx: Context, model: ImportedModel): File? = runCatching {
        val out = File(ctx.cacheDir, "models_open/${model.sha256}.bin").apply { parentFile?.mkdirs() }
        GZIPInputStream(File(model.storedPath).inputStream()).use { input ->
            out.outputStream().use { input.copyTo(it) }
        }
        out
    }.getOrNull()
}

fun makeDepthRunner(ctx: Context, quality: DepthQuality): DepthRunner {
    val custom = ctx.getSharedPreferences("keyfree_settings", 0).getString("custom_depth_path", null)
    if (!custom.isNullOrBlank()) {
        val f = File(custom)
        if (f.exists()) return DepthRunner.fromFile(ctx, f, quality)
    }
    return DepthRunner(ctx, quality)
}
