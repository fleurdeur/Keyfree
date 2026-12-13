package com.arch.keyfree

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import java.io.File

object FrameRenderer {

    fun bitmapForLayer(ctx: Context, layer: Layer, timeMs: Long): Bitmap? {
        val path = layer.uri ?: return null
        return when (layer.type) {
            LayerType.IMAGE -> runCatching {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(path, bounds)
                var sample = 1
                var w = bounds.outWidth; var h = bounds.outHeight
                while (maxOf(w, h) / 2 >= 1920 && maxOf(w, h) / 2 > 0) { w /= 2; h /= 2; sample *= 2 }
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                android.graphics.BitmapFactory.decodeFile(path, opts)
            }.getOrNull()
            LayerType.VIDEO -> {
                val r = MediaMetadataRetriever()
                runCatching {
                    r.setDataSource(path)
                    r.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull().also { runCatching { r.release() } }
            }
            else -> null
        }
    }

    /** CPU-render the composition at [timeMs] to a bitmap capped at [maxDim] px on the long edge. */
    fun render(ctx: Context, project: Project, timeMs: Long, maxDim: Int = 1080): Bitmap {
        val scale = minOf(1f, maxDim.toFloat() / maxOf(project.width, project.height))
        val w = (project.width * scale).toInt().coerceAtLeast(1)
        val h = (project.height * scale).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(project.bgColorArgb.toInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        for (layer in project.layers) {
            if (!layer.activeAt(timeMs)) continue
            val (x, y, s, rot, op) = layer.transformAt(timeMs)
            canvas.save()
            canvas.translate(x * w, y * h)
            canvas.rotate(rot)
            canvas.scale(s * if (layer.flipH) -1f else 1f, s * if (layer.flipV) -1f else 1f)
            canvas.translate(-w / 2f, -h / 2f)
            paint.alpha = (op * 255).toInt().coerceIn(0, 255)
            val cm = colorMatrixFor(layer.effects)
            paint.colorFilter = cm?.let { ColorMatrixColorFilter(it.values) }
            when (layer.type) {
                LayerType.IMAGE, LayerType.VIDEO -> {
                    val b = bitmapForLayer(ctx, layer, timeMs)
                    if (b != null) {
                        // cover-crop into canvas
                        val bw = b.width.toFloat(); val bh = b.height.toFloat()
                        val k = maxOf(w / bw, h / bh)
                        val dw = bw * k; val dh = bh * k
                        canvas.drawBitmap(b, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), paint)
                    }
                }
                LayerType.TEXT -> {
                    paint.colorFilter = null
                    paint.typeface = Fonts.typeface(ctx, layer.fontName)
                    paint.color = layer.colorArgb.toInt()
                    paint.textSize = layer.fontSizeSp * scale * 2.2f
                    paint.textAlign = Paint.Align.CENTER
                    canvas.drawText(layer.text, w / 2f, h / 2f, paint)
                }
                LayerType.SOLID, LayerType.ADJUSTMENT -> {
                    paint.colorFilter = null
                    paint.color = layer.colorArgb.toInt()
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                }
                LayerType.SHAPE -> {
                    paint.colorFilter = null
                    paint.color = layer.colorArgb.toInt()
                    paint.style = Paint.Style.FILL
                    canvas.drawOval(w * 0.25f, h * 0.35f, w * 0.75f, h * 0.65f, paint)
                }
                LayerType.MODEL_3D -> {
                    paint.colorFilter = null
                    paint.color = layer.colorArgb.toInt()
                    paint.style = Paint.Style.FILL
                    canvas.drawRect(w * 0.3f, h * 0.3f, w * 0.7f, h * 0.7f, paint)
                    paint.color = android.graphics.Color.WHITE
                    paint.textSize = 42f * scale
                    paint.textAlign = Paint.Align.CENTER
                    canvas.drawText("3D: ${layer.name}", w / 2f, h / 2f, paint)
                }
                else -> Unit
            }
            canvas.restore()
        }
        return bmp
    }

    fun savePngTo(bmp: Bitmap, out: java.io.OutputStream) {
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
    }

    fun fileOf(path: String?) = path?.let { File(it) }
}
