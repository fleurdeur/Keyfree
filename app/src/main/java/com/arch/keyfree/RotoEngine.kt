package com.arch.keyfree

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Keyfree's own roto engine — a clean-room equivalent of a tap-to-segment model.
 *
 * Pipeline (all our own code):
 *  1. Perception: Google's public DeepLab-V3 (Apache-2.0, bundled in assets/roto)
 *     runs at 513x513, 21-class segmentation. The class under the tap becomes the
 *     initial object hypothesis.
 *  2. Refinement: GrabCut-style iterative colour-model refinement (foreground /
 *     background colour means, unknown band re-assigned over several rounds),
 *     then a 3x3 majority smooth. This snaps the coarse class mask to true edges.
 *  3. Tracking: a keyframe mask is propagated across the whole clip. For each
 *     following frame we estimate the object's centroid drift by template
 *     colour matching in a search window, translate the mask, and re-run the
 *     refinement seeded by the propagated mask. Frames before the keyframe are
 *     tracked backwards the same way.
 */
class RotoEngine(ctx: Context) {

    private val interpreter: Interpreter? =
        if (Assets.has(ctx, "roto/deeplab_v3.tflite")) {
            runCatching {
                Interpreter(Assets.loadMapped(ctx, "roto/deeplab_v3.tflite"), Interpreter.Options())
            }.getOrNull()
        } else null

    val available: Boolean get() = interpreter != null

    private fun classMask(bitmap: Bitmap, fx: Float, fy: Float): FloatArray {
        val interp = interpreter ?: throw IllegalStateException("Roto model missing from assets")
        val size = 513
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
        fun prob(x: Int, y: Int, c: Int) = fb.get((y * size + x) * classes + c)
        val tapX = (fx * size).toInt().coerceIn(0, size - 1)
        val tapY = (fy * size).toInt().coerceIn(0, size - 1)
        var bestClass = 0; var bestVal = -1f
        for (c in 0 until classes) {
            val v = prob(tapX, tapY, c)
            if (v > bestVal) { bestVal = v; bestClass = c }
        }
        // soft mask for best class (± neighbourhood vote around tap for robustness)
        return FloatArray(size * size) { i ->
            val x = i % size; val y = i / size
            val p = prob(x, y, bestClass)
            p.coerceIn(0f, 1f)
        }
    }

    /** Full single-frame roto: tap -> refined object mask at bitmap resolution. */
    fun segmentTap(bitmap: Bitmap, fx: Float, fy: Float): FloatArray {
        val soft = classMask(bitmap, fx, fy) // 513x513
        val init = resizeMask(soft, 513, 513, bitmap.width, bitmap.height)
        return refine(bitmap, init)
    }

    /** Refine an initial mask against the frame's colours (GrabCut-style). */
    fun refine(bitmap: Bitmap, init: FloatArray): FloatArray {
        val w = bitmap.width; val h = bitmap.height
        val px = IntArray(w * h); bitmap.getPixels(px, 0, w, 0, 0, w, h)
        var mask = init.copyOf()
        repeat(6) {
            var fr = 0.0; var fg = 0.0; var fb = 0.0; var fc = 0.0
            var br = 0.0; var bg2 = 0.0; var bb = 0.0; var bc = 0.0
            for (i in px.indices) {
                val m = mask[i]; val p = px[i]
                val r = Color.red(p).toDouble(); val g = Color.green(p).toDouble(); val b = Color.blue(p).toDouble()
                if (m > 0.05) { fr += r * m; fg += g * m; fb += b * m; fc += m }
                val bgm = 1.0 - m
                if (bgm > 0.05) { br += r * bgm; bg2 += g * bgm; bb += b * bgm; bc += bgm }
            }
            if (fc < 1.0 || bc < 1.0) return mask
            val fmr = fr / fc; val fmg = fg / fc; val fmb = fb / fc
            val bmr = br / bc; val bmg = bg2 / bc; val bbb = bb / bc
            val next = FloatArray(mask.size)
            for (i in px.indices) {
                val p = px[i]
                val r = Color.red(p).toDouble(); val g = Color.green(p).toDouble(); val b = Color.blue(p).toDouble()
                val df = abs(r - fmr) + abs(g - fmg) + abs(b - fmb)
                val db = abs(r - bmr) + abs(g - bmg) + abs(b - bbb)
                val prior = mask[i].toDouble()
                val score = (db - df) / 180.0 + (prior - 0.5) * 0.9
                next[i] = (0.5 + score / 2).coerceIn(0.0, 1.0).toFloat()
            }
            mask = next
        }
        return majoritySmooth(mask, w, h)
    }

    private fun majoritySmooth(mask: FloatArray, w: Int, h: Int): FloatArray {
        val out = FloatArray(mask.size)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0f; var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val nx = x + dx; val ny = y + dy
                if (nx in 0 until w && ny in 0 until h) { s += mask[ny * w + nx]; n++ }
            }
            out[y * w + x] = s / max(1, n)
        }
        return out
    }

    private fun centroid(mask: FloatArray, w: Int, h: Int): Pair<Float, Float> {
        var sx = 0.0; var sy = 0.0; var s = 0.0
        for (y in 0 until h) for (x in 0 until w) {
            val m = mask[y * w + x].toDouble()
            sx += x * m; sy += y * m; s += m
        }
        if (s < 1.0) return w / 2f to h / 2f
        return (sx / s).toFloat() to (sy / s).toFloat()
    }

    private fun translateMask(mask: FloatArray, w: Int, h: Int, dx: Int, dy: Int): FloatArray {
        val out = FloatArray(mask.size)
        for (y in 0 until h) for (x in 0 until w) {
            val nx = x + dx; val ny = y + dy
            if (nx in 0 until w && ny in 0 until h) out[ny * w + nx] = mask[y * w + x]
        }
        return out
    }

    /** Estimate integer drift of the masked object's colours between two frames. */
    private fun estimateDrift(prev: Bitmap, next: Bitmap, prevMask: FloatArray, w: Int, h: Int): Pair<Int, Int> {
        val pp = IntArray(w * h); prev.getPixels(pp, 0, w, 0, 0, w, h)
        val np = IntArray(w * h); next.getPixels(np, 0, w, 0, 0, w, h)
        var fr = 0.0; var fg = 0.0; var fb = 0.0; var fc = 0.0
        for (i in pp.indices) {
            val m = prevMask[i].toDouble()
            fr += Color.red(pp[i]) * m; fg += Color.green(pp[i]) * m; fb += Color.blue(pp[i]) * m; fc += m
        }
        if (fc < 1.0) return 0 to 0
        fr /= fc; fg /= fc; fb /= fc
        val (cx, cy) = centroid(prevMask, w, h)
        val range = max(w, h) / 16
        var bestScore = Double.MAX_VALUE; var bestDx = 0; var bestDy = 0
        for (dy in -range..range step 2) for (dx in -range..range step 2) {
            var score = 0.0; var n = 0
            for (sy in -6..6 step 3) for (sx in -6..6 step 3) {
                val nx = (cx + dx + sx).toInt(); val ny = (cy + dy + sy).toInt()
                if (nx in 0 until w && ny in 0 until h) {
                    val p = np[ny * w + nx]
                    score += abs(Color.red(p) - fr) + abs(Color.green(p) - fg) + abs(Color.blue(p) - fb)
                    n++
                }
            }
            if (n > 0 && score / n < bestScore) { bestScore = score / n; bestDx = dx; bestDy = dy }
        }
        return bestDx to bestDy
    }

    /**
     * Track a keyframe mask across a whole clip.
     * [frames] are extracted at uniform intervals; [keyIndex] is the frame the
     * user tapped. Returns one mask per frame, in source resolution.
     */
    fun trackClip(frames: List<Bitmap>, keyIndex: Int, keyMask: FloatArray): List<FloatArray> {
        if (frames.isEmpty()) return emptyList()
        val w = frames[0].width; val h = frames[0].height
        val out = arrayOfNulls<FloatArray>(frames.size)
        out[keyIndex] = keyMask
        // forward
        var prevBmp = frames[keyIndex]; var prevMask = keyMask
        for (i in keyIndex + 1 until frames.size) {
            val (dx, dy) = estimateDrift(prevBmp, frames[i], prevMask, w, h)
            val shifted = translateMask(prevMask, w, h, dx, dy)
            val refined = refine(frames[i], shifted)
            out[i] = refined; prevBmp = frames[i]; prevMask = refined
        }
        // backward
        prevBmp = frames[keyIndex]; prevMask = keyMask
        for (i in keyIndex - 1 downTo 0) {
            val (dx, dy) = estimateDrift(prevBmp, frames[i], prevMask, w, h)
            val shifted = translateMask(prevMask, w, h, dx, dy)
            val refined = refine(frames[i], shifted)
            out[i] = refined; prevBmp = frames[i]; prevMask = refined
        }
        return out.mapIndexed { idx, _ -> out[idx] ?: FloatArray(w * h) }
    }

    fun close() = interpreter?.close()

    companion object {
        fun resizeMask(src: FloatArray, sw: Int, sh: Int, dw: Int, dh: Int): FloatArray {
            val out = FloatArray(dw * dh)
            for (y in 0 until dh) {
                val sy = (y.toFloat() / dh * sh).toInt().coerceIn(0, sh - 1)
                for (x in 0 until dw) {
                    val sx = (x.toFloat() / dw * sw).toInt().coerceIn(0, sw - 1)
                    out[y * dw + x] = src[sy * sw + sx]
                }
            }
            return out
        }

        /** Binarised coverage stats helper for UI status text. */
        fun coverage(mask: FloatArray): Float = if (mask.isEmpty()) 0f else mask.count { it > 0.5f }.toFloat() / mask.size
    }
}

fun maskToBitmap(mask: FloatArray, w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val px = IntArray(w * h) { i ->
        val a = (mask[i].coerceIn(0f, 1f) * 255).toInt()
        android.graphics.Color.argb(a, 255, 80, 200)
    }
    bmp.setPixels(px, 0, w, 0, 0, w, h)
    return bmp
}

fun saveMaskPng(ctx: Context, mask: FloatArray, w: Int, h: Int): String {
    val dir = java.io.File(ctx.filesDir, "masks").apply { mkdirs() }
    val f = java.io.File(dir, "roto_${newId()}.png")
    maskToBitmap(mask, w, h).compress(Bitmap.CompressFormat.PNG, 100, f.outputStream())
    return f.absolutePath
}
