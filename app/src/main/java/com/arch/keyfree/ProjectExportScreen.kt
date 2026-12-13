package com.arch.keyfree

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/** Full-screen export flow: configure -> encode MP4 -> preview -> save to gallery. */
@Composable
fun ProjectExportScreen(project: Project, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var resolution by remember { mutableStateOf("1080p") }
    var fpsSel by remember { mutableIntStateOf(if (project.fps >= 50) 60 else if (project.fps >= 28) 30 else 24) }
    var bitrate by remember { mutableStateOf("Auto") }
    var customMbps by remember { mutableStateOf("12") }
    var includeAudio by remember { mutableStateOf(true) }
    var phase by remember { mutableStateOf("config") } // config, exporting, done
    var progress by remember { mutableFloatStateOf(0f) }
    var status by remember { mutableStateOf("") }
    var resultFile by remember { mutableStateOf<File?>(null) }
    var resultInfo by remember { mutableStateOf<VideoExport.Result?>(null) }
    val cancelFlag = remember { AtomicBoolean(false) }
    val lastMs = remember { ctx.getSharedPreferences("keyfree_settings", 0).getLong("last_video_export_ms", 0L) }

    val encoderMax = remember {
        runCatching {
            val list = android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS)
            var best: Pair<Int, Int>? = null
            for (info in list.codecInfos) {
                if (!info.isEncoder) continue
                if (!info.supportedTypes.any { it.equals("video/avc", true) }) continue
                val caps = info.getCapabilitiesForType("video/avc").videoCapabilities ?: continue
                val w = caps.supportedWidths.upper ?: 0
                val h = caps.supportedHeights.upper ?: 0
                val b = best
                if (b == null || w > b.first) best = w to h
            }
            best
        }.getOrNull()
    }

    val longEdge = when (resolution) { "720p" -> 1280; "4K" -> 3840; else -> 1920 }
    var (outW, outH) = VideoExport.fit(project, longEdge)
    if (encoderMax != null) {
        while ((outW > encoderMax.first || outH > encoderMax.second) && outW > 320 && outH > 320) {
            outW = (outW / 2 / 2) * 2; outH = (outH / 2 / 2) * 2
        }
    }
    val mbps = when (bitrate) {
        "Low" -> 3.0; "Medium" -> 6.0; "High" -> 15.0; "Max" -> 28.0
        "Custom" -> customMbps.toDoubleOrNull() ?: 12.0
        else -> (VideoExport.bitrateFor(outW, outH, "High") / 1_000_000.0)
    }
    val estMb = mbps * (project.durationMs / 1000.0) / 8.0
    val frames = ((project.durationMs / 1000.0) * fpsSel).toInt()

    // ExoPlayer for the preview step
    var previewPlayer by remember { mutableStateOf<androidx.media3.exoplayer.ExoPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { previewPlayer?.release(); previewPlayer = null } }

    @Composable
    fun SelectPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
        Box(modifier.height(54.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(if (selected) KfColors.Accent else KfColors.Surface)
            .border(1.dp, if (selected) KfColors.Accent else Color(0xFF333338), RoundedCornerShape(15.dp))
            .clickable { onClick() }, contentAlignment = Alignment.Center) {
            Text(label, color = if (selected) Color.Black else Color.White,
                fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }

    Column(Modifier.fillMaxSize().background(KfColors.Bg).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Box(Modifier.fillMaxWidth()) {
            Text("‹", color = Color.White, fontSize = 30.sp,
                modifier = Modifier.clickable {
                    if (phase == "exporting") cancelFlag.set(true)
                    previewPlayer?.release(); previewPlayer = null
                    onBack()
                }.padding(8.dp).align(Alignment.CenterStart))
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when (phase) { "done" -> "Export Complete!"; "exporting" -> "Exporting…"; else -> "Export Project" },
                    color = KfColors.Accent, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                Text(project.name, color = KfColors.TextDim, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(16.dp))

        if (phase == "done") {
            val file = resultFile
            if (file != null && file.exists()) {
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
                    AndroidView(
                        factory = { c ->
                            androidx.media3.ui.PlayerView(c).apply {
                                useController = true
                                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                                player = previewPlayer
                            }
                        },
                        update = { it.player = previewPlayer },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.height(10.dp))
                val info = resultInfo
                Text(
                    "MP4 · ${info?.width ?: outW}×${info?.height ?: outH} · ${fpsSel} fps · " +
                        "${"%.1f".format(file.length() / 1024.0 / 1024.0)} MB" +
                        if (info?.audioMuxed == true) " · AAC audio" else " · no audio",
                    color = KfColors.TextDim, fontSize = 13.sp)
                if (info?.warning != null) {
                    Text("ⓘ ${info.warning}", color = Color(0xFFFFB300), fontSize = 13.sp)
                }
                Spacer(Modifier.height(12.dp))
                Text("Preview Export", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Check the result before saving. Not saved to the gallery yet.",
                    color = KfColors.TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(18.dp))
                        .border(1.dp, Color(0xFF3A3A3E), RoundedCornerShape(18.dp))
                        .clickable {
                            file.delete(); resultFile = null; phase = "config"
                            previewPlayer?.release(); previewPlayer = null
                        }, contentAlignment = Alignment.Center) { Text("Discard", color = Color.White) }
                    Box(Modifier.weight(1.2f)) {
                        BevelButton("Save to Gallery") {
                            val name = "Keyfree_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
                            val ok = VideoExport.saveToGallery(ctx, file, name)
                            Toast.makeText(ctx, if (ok) "Saved to Movies/Keyfree" else "Could not save to the gallery", Toast.LENGTH_LONG).show()
                            if (ok) { file.delete(); resultFile = null; phase = "config" }
                        }
                    }
                }
                TextButton(onClick = {
                    file.delete(); resultFile = null; phase = "config"
                    previewPlayer?.release(); previewPlayer = null
                }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Back to Editor", color = KfColors.TextDim) }
            }
            return@Column
        }

        if (phase == "exporting") {
            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(84.dp),
                    color = KfColors.Accent, strokeWidth = 6.dp)
                Spacer(Modifier.height(18.dp))
                Text("${(progress * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 28.sp)
                Text("Rendering ${(progress * frames).toInt()} / $frames frames", color = KfColors.TextDim)
                Spacer(Modifier.height(6.dp))
                Text(status, color = KfColors.TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(20.dp))
                OutlinedButton(onClick = { cancelFlag.set(true) }) { Text("Cancel Export") }
            }
            return@Column
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("Video Output Format", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF333338), RoundedCornerShape(14.dp))
                .background(KfColors.Surface).padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("MP4 (H.264) + AAC", color = Color.White, modifier = Modifier.weight(1f))
                    Text("▾", color = KfColors.TextDim)
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Resolution", color = KfColors.TextDim, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("720p", "1080p", "4K").forEach { r ->
                    SelectPill(r, resolution == r, { resolution = r }, Modifier.weight(1f))
                }
            }
            if (encoderMax != null) {
                Spacer(Modifier.height(10.dp))
                Text("ⓘ This phone's video encoder supports up to ${encoderMax.first}×${encoderMax.second}. " +
                    "Your file will be $outW×$outH.", color = Color(0xFFFFB300), fontSize = 14.sp, lineHeight = 19.sp)
            }
            Spacer(Modifier.height(20.dp))
            Text("Frame Rate (FPS)", color = KfColors.TextDim, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(24, 30, 60).forEach { f ->
                    SelectPill("$f FPS", fpsSel == f, { fpsSel = f }, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Bitrate", color = KfColors.TextDim, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(listOf("Auto", "Low", "Medium"), listOf("High", "Max", "Custom")).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { b -> SelectPill(b, bitrate == b, { bitrate = b }, Modifier.weight(1f)) }
                    }
                }
            }
            if (bitrate == "Custom") {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(customMbps, { customMbps = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                    label = { Text("Mbps") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(10.dp))
            Text("The encoder will use ${"%.1f".format(mbps)} Mbps.", color = KfColors.TextDim, fontSize = 14.sp)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(includeAudio, { includeAudio = it })
                Text("Include audio", color = Color.White)
                Spacer(Modifier.weight(1f))
                Text(if (project.layers.any { it.type == LayerType.AUDIO || it.type == LayerType.VIDEO }) "Audio layer found" else "No audio layers",
                    color = KfColors.TextDim, fontSize = 12.sp)
            }
            Spacer(Modifier.height(14.dp))
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Estimated File Size", color = KfColors.TextDim, fontSize = 14.sp)
                        Text("~${"%.2f".format(estMb)} MB", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                        Text("Estimated Export Time: " + if (lastMs > 0)
                            "~${"%.0f".format(lastMs / 1000.0 * maxOf(1.0, outW / 1080.0) * (fpsSel / 30.0))}s (based on this project's last export)"
                        else "measured after your first export",
                            color = KfColors.TextDim, fontSize = 12.sp)
                    }
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(KfColors.Chip),
                        contentAlignment = Alignment.Center) {
                        Text("↓", color = KfColors.Accent, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (Runtime.getRuntime().maxMemory() < 256L * 1024 * 1024) {
                Spacer(Modifier.height(8.dp))
                Text("ⓘ This phone has little memory — export above 720p may fail. You can still try.",
                    color = Color(0xFFFFB300), fontSize = 13.sp)
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(status, color = KfColors.Accent, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(18.dp))
                .border(1.dp, Color(0xFF3A3A3E), RoundedCornerShape(18.dp))
                .clickable { onBack() }, contentAlignment = Alignment.Center) {
                Text("Cancel", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            }
            Box(Modifier.weight(1.3f)) {
                BevelButton("Export Project") {
                    if (project.layers.isEmpty()) {
                        status = "This project has no layers to export yet."
                        return@BevelButton
                    }
                    phase = "exporting"; progress = 0f; status = "Preparing assets…"
                    cancelFlag.set(false)
                    val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
                    val out = File(dir, "keyfree_" + System.currentTimeMillis() + ".mp4")
                    scope.launch(Dispatchers.IO) {
                        val t0 = System.currentTimeMillis()
                        val res = runCatching {
                            VideoExport.export(
                                ctx, project, out,
                                VideoExport.Options(outW, outH, fpsSel,
                                    (mbps * 1_000_000).toInt(), includeAudio),
                                cancelFlag
                            ) { p ->
                                progress = p
                                status = when {
                                    p < 0.02f -> "Preparing assets…"
                                    p < 0.15f -> "Compressing video…"
                                    else -> "Encoding frame ${(p * frames).toInt()} of $frames"
                                }
                            }
                        }
                        val elapsed = System.currentTimeMillis() - t0
                        withContext(Dispatchers.Main) {
                            res.onSuccess { r ->
                                resultFile = r.file; resultInfo = r
                                ctx.getSharedPreferences("keyfree_settings", 0).edit()
                                    .putLong("last_video_export_ms", elapsed).apply()
                                phase = "done"; progress = 1f
                                previewPlayer = androidx.media3.exoplayer.ExoPlayer.Builder(ctx).build().apply {
                                    setMediaItem(androidx.media3.common.MediaItem.fromUri(android.net.Uri.fromFile(r.file)))
                                    prepare(); playWhenReady = true
                                }
                            }.onFailure { e ->
                                phase = "config"
                                status = if (e.message == "Export cancelled") "Export cancelled."
                                else "Export failed: ${e.message ?: "unknown error"}. Try a lower resolution."
                            }
                        }
                    }
                }
            }
        }
    }
}
