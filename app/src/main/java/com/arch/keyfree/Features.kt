package com.arch.keyfree

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Small safe arithmetic expression evaluator (Keyfree's own, no scripting engine).
 *  Variables: time (seconds), value, opacity, x, y, scale, rotation.
 *  Functions: sin cos abs min max clamp lerp sqrt floor round. Operators + - * / % ^ ( ). */
object Expr {
    fun evaluate(src: String, vars: Map<String, Float>): Float? = runCatching {
        Parser(src, vars).parse()
    }.getOrNull()

    private class Parser(val s: String, val vars: Map<String, Float>) {
        var i = 0
        fun parse(): Float { val v = expr(); skip(); require(i >= s.length) { "trailing" }; return v }
        fun skip() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun peek(): Char? { skip(); return s.getOrNull(i) }
        fun expr(): Float {
            var v = term()
            while (true) {
                when (peek()) {
                    '+' -> { i++; v += term() }
                    '-' -> { i++; v -= term() }
                    else -> return v
                }
            }
        }
        fun term(): Float {
            var v = factor()
            while (true) {
                when (peek()) {
                    '*' -> { i++; v *= factor() }
                    '/' -> { i++; val d = factor(); v = if (d == 0f) 0f else v / d }
                    '%' -> { i++; val d = factor(); v = if (d == 0f) 0f else v % d }
                    else -> return v
                }
            }
        }
        fun factor(): Float {
            var v = unary()
            if (peek() == '^') { i++; val e = factor(); v = Math.pow(v.toDouble(), e.toDouble()).toFloat() }
            return v
        }
        fun unary(): Float = when (peek()) {
            '-' -> { i++; -unary() }
            '+' -> { i++; unary() }
            else -> atom()
        }
        fun atom(): Float {
            skip()
            if (i >= s.length) throw IllegalArgumentException("eof")
            val c = s[i]
            if (c == '(') { i++; val v = expr(); skip(); require(s.getOrNull(i) == ')'); i++; return v }
            if (c.isDigit() || c == '.') {
                val start = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                return s.substring(start, i).toFloat()
            }
            if (c.isLetter() || c == '_') {
                val start = i
                while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) i++
                val name = s.substring(start, i)
                skip()
                if (s.getOrNull(i) == '(') {
                    i++
                    val args = mutableListOf<Float>()
                    if (peek() != ')') {
                        args.add(expr())
                        while (peek() == ',') { i++; args.add(expr()) }
                    }
                    skip(); require(s.getOrNull(i) == ')'); i++
                    return call(name, args)
                }
                return vars[name] ?: vars[name.lowercase()] ?: throw IllegalArgumentException("unknown $name")
            }
            throw IllegalArgumentException("bad char $c")
        }
        fun call(name: String, a: List<Float>): Float = when (name.lowercase()) {
            "sin" -> sin(a[0].toDouble()).toFloat()
            "cos" -> cos(a[0].toDouble()).toFloat()
            "abs" -> abs(a[0])
            "sqrt" -> sqrt(a[0].coerceAtLeast(0f).toDouble()).toFloat()
            "floor" -> kotlin.math.floor(a[0].toDouble()).toFloat()
            "round" -> kotlin.math.round(a[0].toDouble()).toFloat()
            "min" -> a.min()
            "max" -> a.max()
            "clamp" -> a[0].coerceIn(a[1], a[2])
            "lerp" -> a[0] + (a[1] - a[0]) * a[2]
            else -> throw IllegalArgumentException("unknown fn $name")
        }
    }
}

object DeadFrames {
    data class Result(val repeatedTimesMs: List<Long>, val scanned: Int)

    /** Scan a video for repeated/frozen frames (mean luma diff per sampled frame). */
    fun scan(ctx: Context, path: String, sensitivity: String = "NORMAL", maxSamples: Int = 120, onDone: (Result) -> Unit) {
        Thread {
            val thresh = when (sensitivity) {
                "Strict" -> 0.6f; "Sensitive" -> 3.5f; else -> 1.8f
            }
            val r = MediaMetadataRetriever()
            val hits = mutableListOf<Long>()
            var scanned = 0
            runCatching {
                r.setDataSource(path)
                val durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
                if (durMs > 0) {
                    val step = maxOf(1L, durMs / maxSamples)
                    var prev: FloatArray? = null
                    var t = 0L
                    while (t < durMs && scanned < maxSamples) {
                        val bmp = r.getFrameAtTime(t * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (bmp != null) {
                            val small = Bitmap.createScaledBitmap(bmp, 64, 36, true)
                            val gray = FloatArray(64 * 36)
                            val px = IntArray(64 * 36); small.getPixels(px, 0, 64, 0, 0, 64, 36)
                            for (idx in px.indices) gray[idx] = (Color.red(px[idx]) + Color.green(px[idx]) + Color.blue(px[idx])) / 3f
                            if (prev != null) {
                                var diff = 0.0
                                for (k in gray.indices) diff += abs(gray[k] - prev[k])
                                if (diff / gray.size < thresh) hits.add(t)
                            }
                            prev = gray; scanned++
                        }
                        t += step
                    }
                }
            }
            runCatching { r.release() }
            onDone(Result(hits, scanned))
        }.start()
    }
}

object Waveform {
    /** Decode up to ~20s of the first audio track and return 128 RMS peaks (0..1). */
    fun peaks(ctx: Context, path: String): FloatArray {
        val extractor = MediaExtractor()
        extractor.setDataSource(path)
        var trackIdx = -1; var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { trackIdx = i; format = f; break }
        }
        if (trackIdx < 0 || format == null) return FloatArray(128)
        extractor.selectTrack(trackIdx)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0); codec.start()
        val peaks = FloatArray(128)
        val info = MediaCodec.BufferInfo()
        val startNs = System.nanoTime()
        var done = false
        var bucket = 0
        while (!done && System.nanoTime() - startNs < 8_000_000_000L) {
            val inIdx = codec.dequeueInputBuffer(5000)
            if (inIdx >= 0) {
                val buf: ByteBuffer = codec.getInputBuffer(inIdx)!!
                val n = extractor.readSampleData(buf, 0)
                if (n < 0) { codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); done = true }
                else { codec.queueInputBuffer(inIdx, 0, n, extractor.sampleTime, 0); extractor.advance() }
            }
            val outIdx = codec.dequeueOutputBuffer(info, 5000)
            if (outIdx >= 0) {
                val out: ByteBuffer = codec.getOutputBuffer(outIdx)!!
                val shorts = out.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
                var rms = 0.0; var cnt = 0
                while (shorts.hasRemaining() && cnt < 2048) { val v = shorts.get().toDouble(); rms += v * v; cnt++ }
                if (cnt > 0) peaks[bucket % 128] = maxOf(peaks[bucket % 128], sqrt(rms / cnt).toFloat() / 32768f)
                bucket++
                codec.releaseOutputBuffer(outIdx, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) done = true
            }
        }
        runCatching { codec.stop(); codec.release(); extractor.release() }
        var mx = peaks.maxOrNull() ?: 1f; if (mx <= 0f) mx = 1f
        return FloatArray(128) { peaks[it] / mx }
    }

    fun cacheFile(ctx: Context, layerId: String) = File(File(ctx.cacheDir, "waveforms").apply { mkdirs() }, "$layerId.txt")
    fun save(ctx: Context, layerId: String, peaks: FloatArray) {
        cacheFile(ctx, layerId).writeText(peaks.joinToString(",") { "%.3f".format(it) })
    }
    fun load(ctx: Context, layerId: String): FloatArray? = runCatching {
        cacheFile(ctx, layerId).readText().split(",").map { it.toFloat() }.toFloatArray()
    }.getOrNull()
}

object Stabilizer {
    /** Estimate global translation between consecutive small grayscale frames. */
    fun estimateShift(a: Bitmap, b: Bitmap, search: Int = 8): Pair<Float, Float> {
        val w = a.width; val h = a.height
        val pa = IntArray(w * h); a.getPixels(pa, 0, w, 0, 0, w, h)
        val pb = IntArray(w * h); b.getPixels(pb, 0, w, 0, 0, w, h)
        fun lum(p: Int) = (Color.red(p) + Color.green(p) + Color.blue(p)) / 3f
        var best = Double.MAX_VALUE; var bx = 0; var by = 0
        for (dy in -search..search) for (dx in -search..search) {
            var s = 0.0; var n = 0
            var y = search
            while (y < h - search) {
                var x = search
                while (x < w - search) {
                    val d = abs(lum(pa[y * w + x]) - lum(pb[(y + dy) * w + (x + dx)]))
                    s += d; n++
                    x += 2
                }
                y += 2
            }
            if (n > 0 && s / n < best) { best = s / n; bx = dx; by = dy }
        }
        return bx.toFloat() to by.toFloat()
    }

    /** Cumulative smoothed path over sampled frames; returns per-sample compensation offsets. */
    fun smoothPath(path: String, smoothness: Float, samples: Int = 48): List<Pair<Float, Float>> {
        val r = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        runCatching {
            r.setDataSource(path)
            val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
            if (dur > 0) {
                var t = 0L
                while (t < dur && frames.size < samples) {
                    val f = r.getFrameAtTime(t * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (f != null) frames.add(Bitmap.createScaledBitmap(f, 128, 72, true))
                    t += dur / samples
                }
            }
        }
        runCatching { r.release() }
        if (frames.size < 2) return emptyList()
        val shifts = mutableListOf<Pair<Float, Float>>()
        var cx = 0f; var cy = 0f
        for (i in 1 until frames.size) {
            val (dx, dy) = estimateShift(frames[i - 1], frames[i])
            cx += dx; cy += dy
            shifts.add(cx to cy)
        }
        var mx = 0f; var my = 0f
        for ((x, y) in shifts) { mx += x; my += y }
        if (shifts.isNotEmpty()) { mx /= shifts.size; my /= shifts.size }
        val k = smoothness.coerceIn(0f, 1f)
        return shifts.map { ((it.first - mx) * -k) to ((it.second - my) * -k) }
    }
}

object Psd {
    /** Minimal 8-bit RGB PSD composite reader (raw + PackBits RLE).
     *  Returns the absolute path of the decompressed PNG in filesDir/psd_imports, or null. */
    fun readComposite(ctx: Context, path: String): String? = runCatching {
        val bytes = File(path).readBytes()
        val dis = java.io.DataInputStream(java.io.ByteArrayInputStream(bytes))
        require(dis.readInt() == 0x38425053) { "not PSD" } // 8BPS
        val version = dis.readShort().toInt()
        require(version == 1) { "PSB not supported" }
        dis.skipBytes(6)
        val channels = dis.readShort().toInt()
        val height = dis.readInt(); val width = dis.readInt()
        require(width in 1..8192 && height in 1..8192)
        val depth = dis.readShort().toInt()
        val mode = dis.readShort().toInt()
        require(depth == 8 && mode == 3) { "only 8-bit RGB PSD supported" }
        fun skipSection() {
            val len = dis.readInt()
            if (len > 0) dis.skipBytes(len)
        }
        skipSection(); skipSection(); skipSection()
        val compression = dis.readShort().toInt()
        val plane = width * height
        val channelsData = mutableListOf<ByteArray>()
        if (compression == 0) {
            repeat(channels) {
                val arr = ByteArray(plane); dis.readFully(arr); channelsData.add(arr)
            }
        } else if (compression == 1) {
            val rowsPerChannel = height // row byte counts precede data (per channel)
            val counts = IntArray(channels * height)
            for (i in counts.indices) counts[i] = dis.readShort().toInt() and 0xFFFF
            repeat(channels) { ch ->
                val arr = ByteArray(plane)
                var pos = 0
                for (row in 0 until height) {
                    var remaining = counts[ch * height + row]
                    while (remaining > 0) {
                        val header = dis.readByte().toInt() and 0xFF
                        remaining--
                        when {
                            header <= 127 -> {
                                val n = header + 1
                                dis.readFully(arr, pos, n); pos += n; remaining -= n
                            }
                            header >= 128 -> {
                                val n = 257 - header
                                val v = dis.readByte()
                                remaining--
                                repeat(n) { if (pos < arr.size) arr[pos++] = v }
                            }
                            else -> Unit
                        }
                    }
                }
                channelsData.add(arr)
            }
        } else throw IllegalArgumentException("unsupported PSD compression")
        if (channelsData.size < 3) return null
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val px = IntArray(plane)
        for (i in 0 until plane) {
            val r = channelsData[0][i].toInt() and 0xFF
            val g = channelsData[1][i].toInt() and 0xFF
            val b = channelsData[2][i].toInt() and 0xFF
            val a = if (channelsData.size > 3) channelsData[3][i].toInt() and 0xFF else 255
            px[i] = Color.argb(a, r, g, b)
        }
        bmp.setPixels(px, 0, width, 0, 0, width, height)
        // save as png in filesDir/psd_imports
        val dir = File(ctx.filesDir, "psd_imports").apply { mkdirs() }
        val out = File(dir, "psd_${newId()}.png")
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out.outputStream())
        out.absolutePath
    }.getOrNull()
}

object MediaTools {
    /** Stream-copy (no re-encode) the first audio track of [src] to an .m4a file. Fast. */
    fun extractAudio(ctx: Context, src: String): String? = runCatching {
        val extractor = MediaExtractor().apply { setDataSource(src) }
        var track = -1
        for (i in 0 until extractor.trackCount) {
            if (extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { track = i; break }
        }
        require(track >= 0) { "no audio track" }
        extractor.selectTrack(track)
        val dir = File(ctx.filesDir, "media").apply { mkdirs() }
        val out = File(dir, "audio_${newId()}.m4a")
        val muxer = android.media.MediaMuxer(out.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val outTrack = muxer.addTrack(extractor.getTrackFormat(track))
        muxer.start()
        val buf = ByteBuffer.allocate(1024 * 1024)
        val info = android.media.MediaCodec.BufferInfo()
        while (true) {
            val idx = extractor.readSampleData(buf, 0)
            if (idx < 0) break
            info.offset = 0; info.size = idx; info.presentationTimeUs = extractor.sampleTime
            info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
            muxer.writeSampleData(outTrack, buf, info)
            extractor.advance()
        }
        runCatching { muxer.stop() }; runCatching { muxer.release() }; runCatching { extractor.release() }
        out.absolutePath
    }.getOrNull()

    /** Stream-copy remux (proxy/original copy) — no re-encode, near-instant. */
    fun remuxCopy(ctx: Context, src: String, tag: String): String? = runCatching {
        val extractor = MediaExtractor().apply { setDataSource(src) }
        val dir = File(ctx.cacheDir, "optimized/v2").apply { mkdirs() }
        val out = File(dir, "${tag}_${newId()}.mp4")
        val muxer = android.media.MediaMuxer(out.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val trackMap = mutableMapOf<Int, Int>()
        for (i in 0 until extractor.trackCount) {
            trackMap[i] = muxer.addTrack(extractor.getTrackFormat(i))
            extractor.selectTrack(i)
        }
        muxer.start()
        val buf = ByteBuffer.allocate(1024 * 1024)
        val info = android.media.MediaCodec.BufferInfo()
        // MediaExtractor exposes no current-track index, so copy one track at a
        // time in per-track passes into the same muxer (stream copy, no re-encode).
        for ((tr, outTr) in trackMap) {
            for (i in 0 until extractor.trackCount) if (i != tr) runCatching { extractor.unselectTrack(i) }
            runCatching { extractor.selectTrack(tr) }
            extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            while (true) {
                val idx = extractor.readSampleData(buf, 0)
                if (idx < 0) break
                info.offset = 0; info.size = idx; info.presentationTimeUs = extractor.sampleTime
                info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                runCatching { muxer.writeSampleData(outTr, buf, info) }
                extractor.advance()
            }
            runCatching { extractor.unselectTrack(tr) }
        }
        runCatching { muxer.stop() }; runCatching { muxer.release() }; runCatching { extractor.release() }
        out.absolutePath
    }.getOrNull()
}

object MediaInfo {
    /** File/codec facts for the Media Info panel (File Name/Size/Format/Duration/Codecs/Bitrate/Channels). */
    fun read(ctx: Context, path: String): List<Pair<String, String>> {
        val f = File(path)
        val rows = mutableListOf<Pair<String, String>>()
        rows.add("File Name" to f.name)
        rows.add("File Size" to "${f.length() / 1024} KB")
        rows.add("Format" to f.extension.uppercase().ifBlank { "—" })
        val r = MediaMetadataRetriever()
        runCatching {
            r.setDataSource(path)
            fun mS(key: Int) = r.extractMetadata(key)
            mS(MediaMetadataRetriever.METADATA_KEY_DURATION)?.let { rows.add("Source Duration" to fmtTime(it.toLong())) }
            mS(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.let { rows.add("Bitrate" to "${it.toInt() / 1000} kbps") }
            mS(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { rows.add("Artist" to it) }
            mS(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { rows.add("Title" to it) }
        }
        runCatching { r.release() }
        // Codec / channel facts from track formats (MediaExtractor)
        runCatching {
            val ex = MediaExtractor()
            ex.setDataSource(path)
            for (i in 0 until ex.trackCount) {
                val fmt = ex.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                when {
                    mime.startsWith("video/") -> {
                        rows.add("Video Codec" to mime.removePrefix("video/").uppercase())
                        if (fmt.containsKey(MediaFormat.KEY_WIDTH) && fmt.containsKey(MediaFormat.KEY_HEIGHT))
                            rows.add("Resolution" to "${fmt.getInteger(MediaFormat.KEY_WIDTH)}×${fmt.getInteger(MediaFormat.KEY_HEIGHT)}")
                        if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) rows.add("Video Bitrate" to "${fmt.getInteger(MediaFormat.KEY_BIT_RATE) / 1000} kbps")
                    }
                    mime.startsWith("audio/") -> {
                        rows.add("Audio Codec" to mime.removePrefix("audio/").uppercase())
                        if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rows.add("Sample Rate" to "${fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)} Hz")
                        if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            val ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            rows.add("Channels" to if (ch == 1) "Mono" else "Stereo")
                        }
                    }
                }
            }
            ex.release()
        }
        return rows
    }
}

object Fonts {
    fun list(ctx: Context): List<String> =
        File(ctx.filesDir, "fonts").listFiles()?.map { it.name } ?: emptyList()
    fun typeface(ctx: Context, name: String): android.graphics.Typeface? =
        if (name.isBlank()) null else runCatching {
            android.graphics.Typeface.createFromFile(File(ctx.filesDir, "fonts/$name"))
        }.getOrNull()
}
