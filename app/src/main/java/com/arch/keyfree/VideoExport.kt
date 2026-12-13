package com.arch.keyfree

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Real video export: renders every frame through the same CPU compositor used by the
 * preview, encodes H.264 with MediaCodec, muxes MP4 with MediaMuxer, then optionally
 * remuxes the first audio layer's AAC track into the result.
 *
 * This is Keyfree's own implementation - no Keyflow code, no proprietary encoder.
 */
object VideoExport {

    data class Options(
        val width: Int,
        val height: Int,
        val fps: Int,
        val bitrate: Int,
        val includeAudio: Boolean = true,
        val startMs: Long = 0L,
        val endMs: Long = -1L
    )

    class Result(val file: File, val width: Int, val height: Int, val frames: Int, val audioMuxed: Boolean, val warning: String?)

    /** Even dimensions, capped to encoder range. */
    fun fit(project: Project, longEdge: Int): Pair<Int, Int> {
        val scale = longEdge.toFloat() / maxOf(project.width, project.height)
        var w = (project.width * scale).toInt().coerceAtLeast(16)
        var h = (project.height * scale).toInt().coerceAtLeast(16)
        w -= w % 2; h -= h % 2
        return w.coerceAtMost(4096) to h.coerceAtMost(4096)
    }

    fun bitrateFor(width: Int, height: Int, quality: String): Int {
        val px = width.toLong() * height
        val base = when (quality) {
            "Low" -> 2_500_000L
            "Medium" -> 6_000_000L
            "High" -> 12_000_000L
            "Max" -> 25_000_000L
            else -> 9_000_000L
        }
        return (base * px / (1920L * 1080L)).coerceIn(1_500_000L, 60_000_000L).toInt()
    }

    /**
     * Export [project] to [outFile] (MP4). Blocking - call from Dispatchers.IO.
     * [onProgress] receives 0..1 and is invoked from the worker thread.
     */
    fun export(
        ctx: Context,
        project: Project,
        outFile: File,
        options: Options,
        cancelled: AtomicBoolean = AtomicBoolean(false),
        onProgress: (Float) -> Unit = {}
    ): Result {
        val w = (options.width / 2) * 2
        val h = (options.height / 2) * 2
        val mime = "video/avc"
        val format = MediaFormat.createVideoFormat(mime, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, options.bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, options.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
        }
        val codec = MediaCodec.createEncoderByType(mime)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()

        val start = options.startMs.coerceAtLeast(0L)
        val end = if (options.endMs > start) options.endMs else project.durationMs
        val span = (end - start).coerceAtLeast(1L)
        val totalFrames = ((span / 1000.0) * options.fps).toInt().coerceAtLeast(1)

        val temp = File(outFile.parentFile, outFile.nameWithoutExtension + ".video.mp4")
        if (temp.exists()) temp.delete()
        val muxer = MediaMuxer(temp.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrack = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        var framesQueued = 0
        var framesDone = 0
        var eosQueued = false

        fun drain(endOfStream: Boolean) {
            while (true) {
                val outIndex = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (!endOfStream) return else break
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!muxerStarted) {
                        videoTrack = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                } else if (outIndex >= 0) {
                    val buf = codec.getOutputBuffer(outIndex) ?: continue
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                        bufferInfo.size = 0
                    }
                    if (bufferInfo.size > 0 && muxerStarted) {
                        buf.position(bufferInfo.offset)
                        buf.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(videoTrack, buf, bufferInfo)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) eosQueued = true
                }
            }
        }

        try {
            while (framesQueued < totalFrames && !cancelled.get()) {
                val inIndex = codec.dequeueInputBuffer(10_000L)
                if (inIndex >= 0) {
                    val t = start + (framesQueued * 1000L / options.fps)
                    val bmp = FrameRenderer.render(ctx, project, t, maxOf(w, h))
                    val scaled = if (bmp.width != w || bmp.height != h)
                        Bitmap.createScaledBitmap(bmp, w, h, true) else bmp
                    val image = codec.getInputImage(inIndex)
                    if (image != null) {
                        fillYuv(image, scaled)
                    } else {
                        val buf = codec.getInputBuffer(inIndex)!!
                        buf.clear()
                        buf.put(yuv420(scaled, w, h))
                    }
                    if (scaled !== bmp) scaled.recycle()
                    bmp.recycle()
                    codec.queueInputBuffer(inIndex, 0, if (image != null) imageWidthBytes(w, h) else w * h * 3 / 2,
                        framesQueued * 1_000_000L / options.fps, 0)
                    framesQueued++
                }
                drain(false)
                framesDone = framesQueued
                onProgress((framesQueued.toFloat() / totalFrames).coerceIn(0f, 0.99f))
            }

            if (cancelled.get()) {
                runCatching { codec.stop() }; runCatching { codec.release() }
                runCatching { muxer.stop() }; runCatching { muxer.release() }
                temp.delete()
                throw IllegalStateException("Export cancelled")
            }

            // Signal EOS
            val inIndex = codec.dequeueInputBuffer(100_000L)
            if (inIndex >= 0) {
                codec.queueInputBuffer(inIndex, 0, 0, framesQueued * 1_000_000L / options.fps,
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            var guard = 0
            while (!eosQueued && guard++ < 400) { drain(true) }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { if (muxerStarted) muxer.stop() }
            runCatching { muxer.release() }
        }

        // Remux audio from the first audible layer (AAC passthrough - no re-encode).
        var audioMuxed = false
        var warning: String? = null
        if (options.includeAudio) {
            val audioLayer = project.layers.firstOrNull {
                it.type == LayerType.AUDIO && !it.uri.isNullOrBlank()
            } ?: project.layers.firstOrNull { it.type == LayerType.VIDEO && !it.uri.isNullOrBlank() }
            if (audioLayer?.uri != null) {
                val ok = runCatching { remux(temp, File(audioLayer.uri!!), outFile, start + audioLayer.startMs) }.getOrDefault(false)
                audioMuxed = ok
                if (!ok) warning = "The video was saved without its sound: the audio track could not be copied on this device."
            }
        }
        if (!audioMuxed) {
            runCatching { temp.copyTo(outFile, overwrite = true) }
        }
        if (temp.exists()) temp.delete()
        onProgress(1f)
        return Result(outFile, w, h, framesDone, audioMuxed, warning)
    }

    /** Copy encoded video + audio samples into one MP4 without re-encoding. */
    private fun remux(videoFile: File, audioSource: File, out: File, audioOffsetMs: Long): Boolean {
        val vEx = MediaExtractor(); val aEx = MediaExtractor()
        var vMux: MediaMuxer? = null
        try {
            vEx.setDataSource(videoFile.absolutePath)
            aEx.setDataSource(audioSource.absolutePath)
            val vIdx = (0 until vEx.trackCount).firstOrNull {
                vEx.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return false
            val aIdx = (0 until aEx.trackCount).firstOrNull {
                aEx.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return false
            val vFmt = vEx.getTrackFormat(vIdx)
            val aFmt = aEx.getTrackFormat(aIdx)
            vEx.selectTrack(vIdx); aEx.selectTrack(aIdx)
            vMux = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val vTrack = vMux.addTrack(vFmt); val aTrack = vMux.addTrack(aFmt)
            vMux.start()
            val info = MediaCodec.BufferInfo()
            val buf = ByteBuffer.allocateDirect(1 shl 20)
            // Pass 1: video samples (already encoded, monotonic timestamps).
            var videoEndUs = 0L
            while (true) {
                val sz = vEx.readSampleData(buf, 0)
                if (sz < 0) break
                videoEndUs = vEx.sampleTime
                info.set(0, sz, vEx.sampleTime, vEx.sampleFlags)
                vMux.writeSampleData(vTrack, buf, info)
                vEx.advance()
            }
            // Pass 2: audio samples, offset to the layer's start, trimmed to the video length.
            val offsetUs = audioOffsetMs * 1000L
            while (true) {
                val sz = aEx.readSampleData(buf, 0)
                if (sz < 0) break
                val pts = aEx.sampleTime + offsetUs
                if (pts >= 0 && pts <= videoEndUs + 40_000L) {
                    info.set(0, sz, pts, aEx.sampleFlags)
                    vMux.writeSampleData(aTrack, buf, info)
                }
                aEx.advance()
            }
            return true
        } catch (t: Throwable) {
            return false
        } finally {
            runCatching { vMux?.stop() }
            runCatching { vMux?.release() }
            runCatching { vEx.release() }
            runCatching { aEx.release() }
        }
    }

    private fun imageWidthBytes(w: Int, h: Int) = w * h * 3 / 2

    private fun fillYuv(image: android.media.Image, bmp: Bitmap) {
        val w = bmp.width; val h = bmp.height
        val argb = IntArray(w * h)
        bmp.getPixels(argb, 0, w, 0, 0, w, h)
        val yPlane = image.planes[0]; val uPlane = image.planes[1]; val vPlane = image.planes[2]
        val yBuf = yPlane.buffer; val uBuf = uPlane.buffer; val vBuf = vPlane.buffer
        val yRow = yPlane.rowStride; val yPix = yPlane.pixelStride
        val uRow = uPlane.rowStride; val uPix = uPlane.pixelStride
        val vRow = vPlane.rowStride; val vPix = vPlane.pixelStride
        for (row in 0 until h) {
            val base = row * w
            for (col in 0 until w) {
                val c = argb[base + col]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yBuf.put(row * yRow + col * yPix, y.coerceIn(0, 255).toByte())
                if (row % 2 == 0 && col % 2 == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    uBuf.put((row / 2) * uRow + (col / 2) * uPix, u.coerceIn(0, 255).toByte())
                    vBuf.put((row / 2) * vRow + (col / 2) * vPix, v.coerceIn(0, 255).toByte())
                }
            }
        }
    }

    private fun yuv420(bmp: Bitmap, w: Int, h: Int): ByteArray {
        val argb = IntArray(w * h)
        bmp.getPixels(argb, 0, w, 0, 0, w, h)
        val out = ByteArray(w * h * 3 / 2)
        var yPos = 0; var uPos = w * h; var vPos = w * h + w * h / 4
        for (row in 0 until h) {
            for (col in 0 until w) {
                val c = argb[row * w + col]
                val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
                out[yPos++] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255).toByte()
                if (row % 2 == 0 && col % 2 == 0) {
                    out[uPos++] = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255).toByte()
                    out[vPos++] = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255).toByte()
                }
            }
        }
        return out
    }

    /** Save to the gallery (Movies/Keyfree) through MediaStore - no storage permission needed on API 29+. */
    fun saveToGallery(ctx: Context, file: File, displayName: String): Boolean = runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Keyfree")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        ctx.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        true
    }.getOrDefault(false)
}
