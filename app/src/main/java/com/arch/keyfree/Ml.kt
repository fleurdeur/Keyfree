package com.arch.keyfree

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

enum class DepthQuality(val asset: String, val w: Int, val h: Int, val label: String) {
    REALTIME("depth/depth_fast.tflite", 256, 256, "Realtime (MiDaS small)"),
    DETAILED("depth/depth_model.tflite", 686, 520, "Detailed (Depth Anything V2 Small)")
}

object Assets {
    fun loadMapped(ctx: Context, path: String): MappedByteBuffer {
        val fd = ctx.assets.openFd(path)
        return FileInputStream(fd.fileDescriptor).channel.map(
            FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength
        )
    }
    fun has(ctx: Context, path: String) = runCatching { ctx.assets.openFd(path).close(); true }.getOrDefault(false)
    fun loadMappedFile(file: java.io.File): MappedByteBuffer =
        java.io.FileInputStream(file).channel.map(FileChannel.MapMode.READ_ONLY, 0, file.length())
}

/** Depth-from-picture using bundled LiteRT/TFLite models (see assets/depth/NOTICE.txt). */
class DepthRunner(ctx: Context, val quality: DepthQuality) {
    private var interpreter: Interpreter
    private var inW: Int; private var inH: Int

    init {
        val opts = Interpreter.Options().apply { setNumThreads(maxOf(1, Runtime.getRuntime().availableProcessors() / 2)) }
        interpreter = Interpreter(Assets.loadMapped(ctx, quality.asset), opts)
        val shape = interpreter.getInputTensor(0).shape()
        // shape is [1, H, W, 3] for these models
        inH = if (shape.size >= 3) shape[1] else quality.h
        inW = if (shape.size >= 4) shape[2] else quality.w
    }

    /** User-imported .tflite depth model (Advanced → Custom Model Importer). */
    constructor(ctx: Context, file: java.io.File, quality: DepthQuality) : this(ctx, quality) {
        runCatching { interpreter.close() }
        val opts = Interpreter.Options().apply { setNumThreads(maxOf(1, Runtime.getRuntime().availableProcessors() / 2)) }
        interpreter = Interpreter(Assets.loadMappedFile(file), opts)
        val shape = interpreter.getInputTensor(0).shape()
        if (shape.size >= 3) inH = shape[1]
        if (shape.size >= 4) inW = shape[2]
    }

    companion object {
        fun fromFile(ctx: Context, file: java.io.File, quality: DepthQuality): DepthRunner =
            DepthRunner(ctx, file, quality)
    }

    /** Returns normalized depth (0..1) at model resolution, row-major. */
    fun infer(bitmap: Bitmap): FloatArray {
        val scaled = Bitmap.createScaledBitmap(bitmap, inW, inH, true)
        val input = ByteBuffer.allocateDirect(inW * inH * 3 * 4).order(ByteOrder.nativeOrder())
        val px = IntArray(inW * inH)
        scaled.getPixels(px, 0, inW, 0, 0, inW, inH)
        for (p in px) {
            input.putFloat(Color.red(p) / 255f)
            input.putFloat(Color.green(p) / 255f)
            input.putFloat(Color.blue(p) / 255f)
        }
        input.rewind()
        val outShape = interpreter.getOutputTensor(0).shape()
        val outCount = outShape.reduce { a, b -> a * b }
        val output = ByteBuffer.allocateDirect(outCount * 4).order(ByteOrder.nativeOrder())
        interpreter.run(input, output)
        output.rewind()
        val buf = output.asFloatBuffer()
        val res = FloatArray(outCount)
        buf.get(res)
        var min = Float.POSITIVE_INFINITY; var max = Float.NEGATIVE_INFINITY
        for (v in res) { if (v < min) min = v; if (v > max) max = v }
        val range = (max - min).takeIf { it > 0f } ?: 1f
        return FloatArray(res.size) { (res[it] - min) / range }
    }

    fun close() = interpreter.close()
}

/** Tap-to-segment roto using Google's public DeepLab-V3 (21-class) MediaPipe model. */
class RotoSegmenter(ctx: Context) {
    private val interpreter: Interpreter?
    private val size = 513

    init {
        interpreter = if (Assets.has(ctx, "roto/deeplab_v3.tflite")) {
            runCatching {
                Interpreter(Assets.loadMapped(ctx, "roto/deeplab_v3.tflite"), Interpreter.Options())
            }.getOrNull()
        } else null
    }

    val available: Boolean get() = interpreter != null

    /**
     * Segment the object class at tap (fx, fy in 0..1). Returns a mask at source
     * resolution (0f/1f per pixel), or a colour-similarity fallback mask if the AI
     * model is unavailable.
     */
    fun segment(bitmap: Bitmap, fx: Float, fy: Float): FloatArray {
        val w = bitmap.width; val h = bitmap.height
        val interp = interpreter
        if (interp != null) {
            runCatching {
                val scaled = Bitmap.createScaledBitmap(bitmap, size, size, true)
                val input = ByteBuffer.allocateDirect(size * size * 3).order(ByteOrder.nativeOrder())
                val px = IntArray(size * size)
                scaled.getPixels(px, 0, size, 0, 0, size, size)
                for (p in px) {
                    input.put(Color.red(p).toByte()); input.put(Color.green(p).toByte()); input.put(Color.blue(p).toByte())
                }
                input.rewind()
                val outShape = interp.getOutputTensor(0).shape()
                val classes = if (outShape.size >= 4) outShape[3] else 21
                val out = ByteBuffer.allocateDirect(size * size * classes * 4).order(ByteOrder.nativeOrder())
                interp.run(input, out); out.rewind()
                val fb = out.asFloatBuffer()
                val tapX = (fx * size).toInt().coerceIn(0, size - 1)
                val tapY = (fy * size).toInt().coerceIn(0, size - 1)
                var bestClass = 0; var bestVal = -1f
                for (c in 0 until classes) {
                    val v = fb.get((tapY * size + tapX) * classes + c)
                    if (v > bestVal) { bestVal = v; bestClass = c }
                }
                val small = FloatArray(size * size) { i ->
                    if (fb.get(i * classes + bestClass) > 0.35f) 1f else 0f
                }
                // nearest-neighbour upscale to source size
                val mask = FloatArray(w * h)
                for (y in 0 until h) {
                    val sy = (y.toFloat() / h * size).toInt().coerceIn(0, size - 1)
                    for (x in 0 until w) {
                        val sx = (x.toFloat() / w * size).toInt().coerceIn(0, size - 1)
                        mask[y * w + x] = small[sy * size + sx]
                    }
                }
                return mask
            }
        }
        return colourMask(bitmap, fx, fy)
    }

    /** Fallback roto: pixels whose colour is close to the tapped pixel's colour. */
    private fun colourMask(bitmap: Bitmap, fx: Float, fy: Float): FloatArray {
        val w = bitmap.width; val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val tx = (fx * w).toInt().coerceIn(0, w - 1); val ty = (fy * h).toInt().coerceIn(0, h - 1)
        val seed = px[ty * w + tx]
        val sr = Color.red(seed); val sg = Color.green(seed); val sb = Color.blue(seed)
        val mask = FloatArray(w * h)
        for (i in px.indices) {
            val p = px[i]
            val d = kotlin.math.abs(Color.red(p) - sr) + kotlin.math.abs(Color.green(p) - sg) + kotlin.math.abs(Color.blue(p) - sb)
            mask[i] = if (d < 90) 1f else 0f
        }
        return mask
    }

    fun close() = interpreter?.close()
}

/** Person quick-mask using Google's public Selfie Segmentation model. */
object SelfieSegmenter {
    fun personMask(ctx: Context, bitmap: Bitmap): FloatArray? {
        if (!Assets.has(ctx, "roto/selfie_segmenter.tflite")) return null
        return runCatching {
            val interp = Interpreter(Assets.loadMapped(ctx, "roto/selfie_segmenter.tflite"), Interpreter.Options())
            val size = 256
            val scaled = Bitmap.createScaledBitmap(bitmap, size, size, true)
            val input = ByteBuffer.allocateDirect(size * size * 3 * 4).order(ByteOrder.nativeOrder())
            val px = IntArray(size * size); scaled.getPixels(px, 0, size, 0, 0, size, size)
            for (p in px) {
                input.putFloat(Color.red(p) / 255f); input.putFloat(Color.green(p) / 255f); input.putFloat(Color.blue(p) / 255f)
            }
            input.rewind()
            val outShape = interp.getOutputTensor(0).shape()
            val count = outShape.reduce { a, b -> a * b }
            val out = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder())
            interp.run(input, out); out.rewind()
            val fb = out.asFloatBuffer()
            val w = bitmap.width; val h = bitmap.height
            val mask = FloatArray(w * h)
            for (y in 0 until h) {
                val sy = (y.toFloat() / h * size).toInt().coerceIn(0, size - 1)
                for (x in 0 until w) {
                    val sx = (x.toFloat() / w * size).toInt().coerceIn(0, size - 1)
                    mask[y * w + x] = fb.get(sy * size + sx).coerceIn(0f, 1f)
                }
            }
            interp.close()
            mask
        }.getOrNull()
    }
}
