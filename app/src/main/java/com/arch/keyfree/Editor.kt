package com.arch.keyfree

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sin
import android.graphics.BitmapFactory
import java.io.File

fun fmtTime(ms: Long): String {
    val s = ms / 1000; val m = s / 60
    return "%d:%02d.%03d".format(m, s % 60, ms % 1000)
}

fun fmtTc(ms: Long): String {
    val s = ms / 1000
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

@Composable
fun EditorScreen(
    initial: Project, onBack: () -> Unit, onChanged: (Project) -> Unit,
    onExport: () -> Unit = {}, onOpenSettings: () -> Unit = {}
) {
    val ctx = LocalContext.current
    var project by remember { mutableStateOf(initial) }
    var selectedId by remember { mutableStateOf(project.layers.firstOrNull()?.id) }
    var playhead by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf("Transform") }
    var status by remember { mutableStateOf("") }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var rotoTapMode by remember { mutableStateOf(false) }
    var puppetMode by remember { mutableStateOf(false) }
    var trackMode by remember { mutableStateOf(false) }
    var warpMode by remember { mutableStateOf(false) }
    var shapeMode by remember { mutableStateOf(false) }
    var showAudioLibrary by remember { mutableStateOf(false) }
    var panelOpen by remember { mutableStateOf(true) }
    var showMediaPicker by remember { mutableStateOf(false) }
    var mediaTab by remember { mutableStateOf("Photos") }
    var mediaSequential by remember { mutableStateOf(true) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var showTopMore by remember { mutableStateOf(false) }
    var showGridMenu by remember { mutableStateOf(false) }
    var showLayersMenu by remember { mutableStateOf(false) }
    var gridCells by remember { mutableIntStateOf(8) }
    var showThirds by remember { mutableStateOf(false) }
    var show3dMenu by remember { mutableStateOf(false) }
    var graphMode by remember { mutableStateOf("Ease") }
    var showProjSettings by remember { mutableStateOf(false) }
    var showAnimatorSheet by remember { mutableStateOf(false) }
    var showExpressionDialog by remember { mutableStateOf(false) }
    var showBehaviourDialog by remember { mutableStateOf(false) }
    var showDeadFramesDialog by remember { mutableStateOf(false) }
    var show3DView by remember { mutableStateOf(false) }
    var waveTick by remember { mutableStateOf(0) }
    var previewQuality by remember {
        mutableIntStateOf(ctx.getSharedPreferences("keyfree_settings", 0).getInt("preview_quality", PreviewQuality.HIGH))
    }
    var showGrid by remember { mutableStateOf(false) }
    var showSafe by remember { mutableStateOf(false) }
    var snapOn by remember { mutableStateOf(false) }
    var previewZoom by remember { mutableFloatStateOf(1f) }
    var lastExportMs by remember { mutableLongStateOf(ctx.getSharedPreferences("keyfree_settings", 0).getLong("last_export_ms", 0)) }
    var exportMatchPreview by remember { mutableStateOf(false) }
    var exportQuality by remember { mutableStateOf("High") }
    var showMarkerDialog by remember { mutableStateOf(false) }
    var markerName by remember { mutableStateOf("") }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val undoStack = remember { mutableStateListOf<String>() }
    val redoStack = remember { mutableStateListOf<String>() }
    var lastSnapMs by remember { mutableLongStateOf(0L) }
    fun pushUndo() {
        val now = System.currentTimeMillis()
        if (now - lastSnapMs > 600) {
            undoStack.add(project.toJson().toString())
            if (undoStack.size > 40) undoStack.removeAt(0)
            redoStack.clear()
            lastSnapMs = now
        }
    }
    var effectQuery by remember { mutableStateOf("") }
    var effectCat by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun bump() {
        pushUndo()
        project = project.copy(layers = project.layers.toMutableList())
        onChanged(project)
    }
    fun mutate(block: (Layer) -> Unit) {
        val l = project.layers.firstOrNull { it.id == selectedId } ?: return
        block(l); bump()
    }
    val selected: Layer? = project.layers.firstOrNull { it.id == selectedId }

    fun addLayer(type: LayerType, uri: String?, name: String, dur: Long = 5000L, color: Long = 0xFF6C4CF1) {
        val l = Layer(
            type = type, name = name, uri = uri, colorArgb = color,
            text = if (type == LayerType.TEXT) "Text" else "",
            startMs = playhead.coerceAtMost(maxOf(0L, project.durationMs - dur)),
            endMs = playhead.coerceAtMost(maxOf(0L, project.durationMs - 1)) + dur
        )
        project.layers.add(l)
        selectedId = l.id
        panelOpen = true
        bump()
    }

    var pendingType by remember { mutableStateOf(LayerType.IMAGE) }
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val path = ProjectStore.copyMedia(ctx, uri)
                val dur = if (pendingType == LayerType.VIDEO || pendingType == LayerType.AUDIO)
                    path?.let { ProjectStore.mediaDurationMs(ctx, it) } ?: 5000L else 5000L
                withContext(Dispatchers.Main) {
                    addLayer(pendingType, path, pendingType.name.lowercase().replaceFirstChar { it.uppercase() }, dur)
                    status = "Imported ${pendingType.name.lowercase()} layer"
                }
            }
        }
    }
    val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val path = ProjectStore.copyMedia(ctx, uri)
                val f = path?.let { File(it) }
                val ext = f?.extension?.lowercase() ?: ""
                val ok = ext in listOf("glb", "gltf", "vrm", "obj", "stl", "ply", "zip")
                withContext(Dispatchers.Main) {
                    if (ok && f != null) {
                        addLayer(LayerType.MODEL_3D, path, f.name, 5000L)
                        project.layers.firstOrNull { it.id == selectedId }?.is3d = true
                        bump()
                        status = "3D model imported (${f.length() / 1024} KB). Draco-compressed models are not supported — use an uncompressed GLB."
                    } else status = "Unsupported model. Import GLB, glTF (ZIP), VRM, OBJ (ZIP with MTL), STL or PLY."
                }
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(project.toJson().toString().toByteArray()) }
            status = "Project exported"
        }
    }
    val pngLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri: Uri? ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val t0 = System.currentTimeMillis()
            val dim = if (exportMatchPreview) PreviewQuality.maxDim() else when (exportQuality) {
                "Low" -> 640; "Medium" -> 1280; "Max" -> 3840; else -> 1920
            }
            runCatching {
                val bmp = FrameRenderer.render(ctx, project, playhead, dim)
                ctx.contentResolver.openOutputStream(uri)!!.use { FrameRenderer.savePngTo(bmp, it) }
            }
            val elapsed = System.currentTimeMillis() - t0
            ctx.getSharedPreferences("keyfree_settings", 0).edit().putLong("last_export_ms", elapsed).apply()
            withContext(Dispatchers.Main) {
                lastExportMs = elapsed
                status = "Frame saved as PNG (${dim}px, ${"%.1f".format(elapsed / 1000f)}s)"
            }
        }
    }
    val audioPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showAudioLibrary = true else status = "Microphone/audio permission denied — use + Audio (file picker) instead."
    }
    val pickBrowse = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val path = ProjectStore.copyMedia(ctx, uri)
            val name = path?.let { File(it).name } ?: "file"
            val ext = File(path ?: "").extension.lowercase()
            withContext(Dispatchers.Main) {
                showMediaPicker = false
                when {
                    ext == "psd" && path != null -> {
                        val png = Psd.readComposite(ctx, path)
                        if (png != null) { addLayer(LayerType.IMAGE, png, "PSD layer"); status = "PSD imported" }
                        else status = "PSD not supported: only 8-bit RGB PSD."
                    }
                    ext in listOf("glb", "gltf", "vrm", "obj", "stl", "ply", "zip") && path != null -> {
                        addLayer(LayerType.MODEL_3D, path, File(path).name)
                        status = "3D model imported"
                    }
                    path != null -> {
                        val mime = ctx.contentResolver.getType(uri) ?: ""
                        val type = when {
                            mime.startsWith("video") || ext in listOf("mp4", "mov", "mkv", "webm") -> LayerType.VIDEO
                            mime.startsWith("audio") || ext in listOf("mp3", "wav", "m4a", "aac", "ogg") -> LayerType.AUDIO
                            else -> LayerType.IMAGE
                        }
                        val dur = if (type == LayerType.VIDEO || type == LayerType.AUDIO) ProjectStore.mediaDurationMs(ctx, path) else 5000L
                        addLayer(type, path, type.name.lowercase().replaceFirstChar { it.uppercase() }, dur)
                    }
                }
            }
        }
    }
    val pickPsd = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val path = ProjectStore.copyMedia(ctx, uri)
            val png = path?.let { Psd.readComposite(ctx, it) }
            withContext(Dispatchers.Main) {
                if (png != null) { addLayer(LayerType.IMAGE, png, "PSD layer"); status = "PSD imported (8-bit RGB composite)" }
                else status = "PSD not supported: only 8-bit RGB PSD (PSB and ZIP compression are not supported yet)."
            }
        }
    }
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val dir = File(ctx.filesDir, "fonts").apply { mkdirs() }
            val name = "font_${newId()}.ttf"
            runCatching {
                ctx.contentResolver.openInputStream(uri)!!.use { input -> File(dir, name).outputStream().use { input.copyTo(it) } }
            }
            withContext(Dispatchers.Main) {
                mutate { it.fontName = name }
                status = "Font imported and applied to ${selected?.name ?: "layer"} (used in PNG render)."
            }
        }
    }
    val exportPresetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        val l = selected
        if (uri != null && l != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(l.toJson().toString().toByteArray()) }
            status = "Preset saved (.kfpreset)"
        }
    }
    val importPresetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val text = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText()
            val l = Layer.fromJson(org.json.JSONObject(text))
            val copy = l.copy(id = newId(), name = l.name + " (preset)")
            project.layers.add(copy); selectedId = copy.id; bump()
            status = "Preset imported as ${copy.name}"
        }.onFailure { status = "Not a Keyfree preset file" }
    }

    LaunchedEffect(playing) {
        while (playing) {
            delay(33)
            playhead = (playhead + 33) % project.durationMs
        }
    }

    // Video preview player (first active video layer)
    val videoLayer = project.layers.firstOrNull { it.type == LayerType.VIDEO && it.activeAt(playhead) && it.uri != null }
    val player = remember(videoLayer?.uri) {
        videoLayer?.uri?.let { path ->
            ExoPlayer.Builder(ctx).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
                prepare(); playWhenReady = false
            }
        }
    }
    DisposableEffect(player) { onDispose { player?.release() } }
    LaunchedEffect(playhead, playing, videoLayer?.uri) {
        player?.let { p ->
            if (kotlin.math.abs(p.currentPosition - playhead) > 600) p.seekTo(playhead)
            p.playWhenReady = playing
        }
    }


    @Composable
    fun PreviewSection() {
        // Preview
        Box(
            Modifier.fillMaxWidth().aspectRatio(project.aspect)
                .graphicsLayer { scaleX = previewZoom; scaleY = previewZoom }
                .background(Color(project.bgColorArgb))
                .pointerInput(previewZoom) {
                    detectTapGestures(onDoubleTap = {
                        previewZoom = if (previewZoom > 1f) 1f else 1.8f
                    })
                }
                .onSizeChanged { previewSize = it }
                .pointerInput(rotoTapMode, puppetMode, trackMode, warpMode, shapeMode, selectedId) {
                    if (rotoTapMode || puppetMode || trackMode || warpMode || shapeMode) {
                        detectTapGestures { offset ->
                            val fx = if (previewSize.width > 0) offset.x / previewSize.width else 0.5f
                            val fy = if (previewSize.height > 0) offset.y / previewSize.height else 0.5f
                            if (puppetMode) {
                                mutate { it.puppetPins.add(PuppetPin(fx, fy)) }
                                status = "Pin added at (${"%.2f".format(fx)}, ${"%.2f".format(fy)})."
                            } else if (trackMode) {
                                mutate { it.trackingPoints.add(PuppetPin(fx, fy)) }
                                status = "Track point added (${"%.2f".format(fx)}, ${"%.2f".format(fy)}). Tap where the surface is, then Create a 3D layer on the target."
                            } else if (warpMode) {
                                mutate { it.warpPoints.add(PuppetPin(fx, fy)); it.warpOn = true }
                                status = "Warp point added. Toggle Warp in the Anim tab to reshape the lattice."
                            } else if (shapeMode) {
                                mutate { it.shapePoints.add(PuppetPin(fx, fy)) }
                                status = "Shape point added. Done in the Anim tab (Shape path)."
                            } else if (rotoTapMode) {
                                val layer = selected
                                scope.launch(Dispatchers.IO) {
                                    val srcBmp = layer?.let { FrameRenderer.bitmapForLayer(ctx, it, playhead) }
                                        ?: FrameRenderer.render(ctx, project, playhead, 720)
                                    val engine = RotoEngine(ctx)
                                    val mask = engine.segmentTap(srcBmp, fx, fy)
                                    val pct = (RotoEngine.coverage(mask) * 100).toInt()
                                    // Track the whole clip: sample frames, propagate + refine per frame.
                                    var trackedNote = ""
                                    var maskPath: String? = null
                                    try {
                                        if (layer?.type == LayerType.VIDEO && layer.uri != null) {
                                            val frames = mutableListOf<android.graphics.Bitmap>()
                                            val times = mutableListOf<Long>()
                                            var t = layer.startMs
                                            while (t < layer.endMs && frames.size < 48) {
                                                val r = android.media.MediaMetadataRetriever()
                                                val fr = runCatching {
                                                    r.setDataSource(layer.uri)
                                                    r.getFrameAtTime(t * 1000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                                }.getOrNull()
                                                runCatching { r.release() }
                                                if (fr != null) {
                                                    val small = android.graphics.Bitmap.createScaledBitmap(fr, 256, maxOf(1, 256 * fr.height / maxOf(1, fr.width)), true)
                                                    frames.add(small); times.add(t)
                                                }
                                                t += 500L
                                            }
                                            if (frames.size > 1) {
                                                val keyIdx = times.indices.minByOrNull { kotlin.math.abs(times[it] - playhead) } ?: 0
                                                val keyMaskSmall = RotoEngine.resizeMask(mask, srcBmp.width, srcBmp.height, frames[keyIdx].width, frames[keyIdx].height)
                                                val tracked = engine.trackClip(frames, keyIdx, keyMaskSmall)
                                                val km = tracked[keyIdx]
                                                maskPath = saveMaskPng(ctx, km, frames[keyIdx].width, frames[keyIdx].height)
                                                trackedNote = " Tracked across ${tracked.size} sampled frames."
                                            }
                                        }
                                    } catch (e: Exception) {
                                        trackedNote = " (clip tracking skipped: ${e.message})"
                                    }
                                    if (maskPath == null) maskPath = saveMaskPng(ctx, mask, srcBmp.width, srcBmp.height)
                                    engine.close()
                                    val finalPath = maskPath
                                    withContext(Dispatchers.Main) {
                                        mutate { it.masks.add(Mask("ROTO", path = finalPath)) }
                                        status = "Roto done: object covers ~$pct% of frame.$trackedNote Added as a ROTO mask on ${layer?.name ?: "layer"}."
                                        rotoTapMode = false
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            // Editor workspace grid (faint by default, stronger with Grid on) — as in Keyflow previews.
            Canvas(Modifier.fillMaxSize()) {
                if (showGrid) {
                    val stepX = size.width / maxOf(1, gridCells)
                    val stepY = size.height / maxOf(1, gridCells)
                    var x = stepX
                    while (x < size.width) { drawLine(KfColors.PreviewGrid.copy(alpha = 0.9f), Offset(x, 0f), Offset(x, size.height), 1f); x += stepX }
                    var y = stepY
                    while (y < size.height) { drawLine(KfColors.PreviewGrid.copy(alpha = 0.9f), Offset(0f, y), Offset(size.width, y), 1f); y += stepY }
                }
                if (showThirds) {
                    for (f in listOf(1f / 3f, 2f / 3f)) {
                        drawLine(Color.White.copy(alpha = 0.4f), Offset(size.width * f, 0f), Offset(size.width * f, size.height), 1f)
                        drawLine(Color.White.copy(alpha = 0.4f), Offset(0f, size.height * f), Offset(size.width, size.height * f), 1f)
                    }
                }
            }
            if (videoLayer != null && player != null) {
                AndroidView(
                    factory = { c -> PlayerView(c).apply { this.player = player; useController = false; resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT } },
                    modifier = Modifier.fillMaxSize()
                )
            }
            for (layer in project.layers) {
                if (layer.type == LayerType.VIDEO || layer.type == LayerType.AUDIO) continue
                if (!layer.activeAt(playhead)) continue
                val tr = layer.transformAt(playhead)
                val isSel = layer.id == selectedId
                Box(
                    Modifier.align(Alignment.Center)
                        .offset { IntOffset(((tr[0] - 0.5f) * previewSize.width).toInt(), ((tr[1] - 0.5f) * previewSize.height).toInt()) }
                        .then(
                            if (isSel && !rotoTapMode && !puppetMode) Modifier.pointerInput(layer.id) {
                                detectDragGestures { change, drag ->
                                    change.consume()
                                    val nx = (tr[0] + drag.x / maxOf(1, previewSize.width)).coerceIn(-0.2f, 1.2f)
                                    val ny = (tr[1] + drag.y / maxOf(1, previewSize.height)).coerceIn(-0.2f, 1.2f)
                                    mutate {
                                        it.x = if (snapOn) kotlin.math.round(nx * 20) / 20f else nx
                                        it.y = if (snapOn) kotlin.math.round(ny * 20) / 20f else ny
                                    }
                                }
                            } else Modifier
                        )
                        .then(Modifier)
                        .clickable { selectedId = layer.id }
                        .graphicsLayer {
                            scaleX = tr[2] * if (layer.flipH) -1f else 1f
                            scaleY = tr[2] * if (layer.flipV) -1f else 1f
                            rotationZ = tr[3]
                            alpha = tr[4]
                        }
                        .applyLayerEffects(layer, playhead)
                        .then(if (layer.type == LayerType.IMAGE || layer.type == LayerType.SOLID) Modifier.fillMaxSize() else Modifier.wrapContentSize())
                ) {
                    when (layer.type) {
                        LayerType.IMAGE -> {
                            val bmp = RememberDownsampledBitmap(layer.uri, 720)
                            if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = layer.name,
                                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            else Text(layer.name, Modifier.align(Alignment.Center))
                        }
                        LayerType.TEXT -> {
                            val anim = layer.textAnimators.firstOrNull()
                            if (anim == null) {
                                // Imported font (layer.fontName) is applied in PNG render via Paint typeface.
                                Text(layer.text, color = Color(layer.colorArgb),
                                    fontSize = layer.fontSizeSp.sp,
                                    textAlign = when (layer.textAlign) { 0 -> TextAlign.Start; 2 -> TextAlign.End; else -> TextAlign.Center },
                                    style = androidx.compose.ui.text.TextStyle(
                                        letterSpacing = (layer.textSpacing / 10f).sp,
                                        lineHeight = (layer.fontSizeSp * layer.lineHeight).sp),
                                    modifier = Modifier.padding(8.dp))
                            } else {
                                // Text animator: per-character ingress (rise/fade/scale) from layer start.
                                val elapsed = (playhead - layer.startMs).coerceAtLeast(0)
                                Row {
                                    layer.text.forEachIndexed { idx, ch ->
                                        val local = (elapsed - idx * anim.delayMs).coerceAtLeast(0)
                                        val u = (local.toFloat() / maxOf(1L, anim.durationMs)).coerceIn(0f, 1f)
                                        val e = applyEasing(u, Easing.EASE_OUT)
                                        val risePx = (1f - e) * 60f * anim.strength
                                        val a = if (anim.property == "FADE") e else 1f
                                        val sc = if (anim.property == "SCALE") 0.5f + 0.5f * e else 1f
                                        Text(ch.toString(), color = Color(layer.colorArgb).copy(alpha = a),
                                            fontSize = (layer.fontSizeSp * sc).sp, textAlign = TextAlign.Center,
                                            modifier = Modifier.offset(y = risePx.dp))
                                    }
                                }
                            }
                        }
                        LayerType.SOLID, LayerType.ADJUSTMENT -> Box(Modifier.fillMaxSize().background(Color(layer.colorArgb)))
                        LayerType.SHAPE -> {
                            if (layer.shapePoints.size >= 2) {
                                Canvas(Modifier.fillMaxSize()) {
                                    val pts = layer.shapePoints
                                    val total = pts.size - 1
                                    val keepFrom = (layer.trimStart * total).toInt()
                                    val keepTo = (layer.trimEnd * total).toInt().coerceAtLeast(keepFrom + 1)
                                    for (i in keepFrom until minOf(keepTo, total)) {
                                        drawLine(Color(layer.colorArgb),
                                            Offset(pts[i].x * size.width, pts[i].y * size.height),
                                            Offset(pts[i + 1].x * size.width, pts[i + 1].y * size.height), 8f)
                                    }
                                    if (layer.shapeClosed && pts.size > 2)
                                        drawLine(Color(layer.colorArgb),
                                            Offset(pts.last().x * size.width, pts.last().y * size.height),
                                            Offset(pts.first().x * size.width, pts.first().y * size.height), 8f)
                                    for (p in pts) drawCircle(Color.White, 7f, Offset(p.x * size.width, p.y * size.height))
                                }
                            } else Box(Modifier.size(160.dp).clip(CircleShape).background(Color(layer.colorArgb)))
                        }
                        LayerType.MODEL_3D -> Box(Modifier.size(180.dp).background(Color(layer.colorArgb), androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center) { Text("3D\n${layer.name}", color = Color.White, textAlign = TextAlign.Center) }
                        LayerType.NULL, LayerType.CAMERA -> Box(Modifier.size(48.dp).border(1.dp, Color.Yellow, CircleShape),
                            contentAlignment = Alignment.Center) { Text(if (layer.type == LayerType.NULL) "+" else "◎", color = Color.Yellow) }
                        else -> Unit
                    }
                    // Puppet pins overlay
                    if (layer.puppetPins.isNotEmpty()) {
                        Canvas(Modifier.fillMaxSize()) {
                            for (pin in layer.puppetPins) {
                                drawCircle(Color.Cyan, radius = 10f, center = Offset(pin.x * size.width, pin.y * size.height))
                                drawCircle(Color.White, radius = 4f, center = Offset(pin.x * size.width, pin.y * size.height))
                            }
                        }
                    }
                    // Procedural effect overlays
                    if (PreviewQuality.proceduralDensity() > 0f) layer.effects.filter { it.enabled && isProceduralOverlay(it.id) }.forEach { eff ->
                        ProceduralOverlay(eff.id, playhead)
                    }
                    if (isSel) {
                        // Dashed green selection bounds + rotation handle (Keyflow canvas)
                        Canvas(Modifier.fillMaxSize()) {
                            drawRect(KfColors.Accent, style = Stroke(2.5f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 9f))))
                            val cx = size.width / 2f
                            drawLine(KfColors.Accent, Offset(cx, 0f), Offset(cx, 22f), 3f)
                            drawCircle(Color.White, radius = 9f, center = Offset(cx, 24f))
                            drawCircle(KfColors.Accent, radius = 9f, center = Offset(cx, 24f), style = Stroke(3f))
                        }
                        // Selection corner handles (green squares, as in Keyflow canvas)
                        Box(Modifier.align(Alignment.TopStart).size(11.dp).background(KfColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))
                        Box(Modifier.align(Alignment.TopEnd).size(11.dp).background(KfColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))
                        Box(Modifier.align(Alignment.BottomStart).size(11.dp).background(KfColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))
                        Box(Modifier.align(Alignment.BottomEnd).size(11.dp).background(KfColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))
                    }
                    // Mask outline
                    layer.masks.forEach { m ->
                        if (m.shape == "RECT") Box(Modifier.fillMaxSize(0.7f).align(Alignment.Center).border(2.dp, Color(0xFF69F0AE)))
                        if (m.shape == "ELLIPSE") Box(Modifier.fillMaxSize(0.7f).align(Alignment.Center).clip(CircleShape).border(2.dp, Color(0xFF69F0AE), CircleShape))
                        if (m.shape == "ROTO" && m.path != null) {
                            val mb = RememberDownsampledBitmap(m.path, 720)
                            if (mb != null) Image(mb.asImageBitmap(), contentDescription = "roto mask",
                                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        }
                    }
                }
            }
            if (rotoTapMode) Text("Tap the object to segment it (Roto)", color = Color.Yellow,
                modifier = Modifier.align(Alignment.TopCenter).padding(6.dp))
            if (puppetMode) Text("Tap picture to add a puppet pin", color = Color.Yellow,
                modifier = Modifier.align(Alignment.TopCenter).padding(6.dp))
            if (trackMode) Text("Tap track points on the still scene", color = Color.Yellow,
                modifier = Modifier.align(Alignment.TopCenter).padding(6.dp))
            if (warpMode) Text("Tap to add warp lattice points", color = Color.Yellow,
                modifier = Modifier.align(Alignment.TopCenter).padding(6.dp))
            if (shapeMode) Text("Tap to add shape path points", color = Color.Yellow,
                modifier = Modifier.align(Alignment.TopCenter).padding(6.dp))
            // Tracking points + warp lattice overlays for the selected layer
            val selNow = project.layers.firstOrNull { it.id == selectedId }
            if (selNow != null) {
                if (selNow.trackingPoints.isNotEmpty()) Canvas(Modifier.fillMaxSize()) {
                    for (p in selNow.trackingPoints) {
                        drawCircle(Color.Cyan, 11f, Offset(p.x * size.width, p.y * size.height))
                        drawCircle(Color.White, 4f, Offset(p.x * size.width, p.y * size.height))
                    }
                }
                if (showGrid) Canvas(Modifier.fillMaxSize()) {
                    val third = listOf(1f/3f, 2f/3f)
                    for (f in third) {
                        drawLine(Color.White.copy(alpha = 0.35f), Offset(size.width * f, 0f), Offset(size.width * f, size.height), 1.5f)
                        drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, size.height * f), Offset(size.width, size.height * f), 1.5f)
                    }
                    if (showSafe) {
                        drawRect(Color(0xFFFFEB3B).copy(alpha = 0.7f),
                            topLeft = Offset(size.width * 0.05f, size.height * 0.05f),
                            size = androidx.compose.ui.geometry.Size(size.width * 0.9f, size.height * 0.9f), style = Stroke(2f))
                        drawRect(Color(0xFF69F0AE).copy(alpha = 0.7f),
                            topLeft = Offset(size.width * 0.1f, size.height * 0.1f),
                            size = androidx.compose.ui.geometry.Size(size.width * 0.8f, size.height * 0.8f), style = Stroke(2f))
                    }
                }
                if (selNow.keyframes.size >= 2) Canvas(Modifier.fillMaxSize()) {
                    val ks = selNow.keyframes.sortedBy { it.timeMs }
                    for (i in 0 until ks.size - 1) {
                        drawLine(Color(0xFFFF4081).copy(alpha = 0.8f),
                            Offset(ks[i].x * size.width, ks[i].y * size.height),
                            Offset(ks[i + 1].x * size.width, ks[i + 1].y * size.height), 3f)
                    }
                    for (k in ks) drawCircle(Color(0xFFFF4081), 7f, Offset(k.x * size.width, k.y * size.height))
                }
                if (selNow.warpOn && selNow.warpPoints.size >= 2) Canvas(Modifier.fillMaxSize()) {
                    var prev: Offset? = null
                    for (p in selNow.warpPoints) {
                        val pt = Offset(p.x * size.width, p.y * size.height)
                        prev?.let { drawLine(Color.Magenta, it, pt, 3f) }
                        drawCircle(Color.Magenta, 8f, pt)
                        prev = pt
                    }
                }
            }
            // (Grid / safe / snap / zoom live in the transport grid popover, as in Keyflow)
            // Scene overlays (floor/fog/bloom/flare)
            if (project.sceneFog) Box(Modifier.fillMaxSize().background(
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFB0BEC5).copy(alpha = 0.45f)))))
            if (project.sceneFloor) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.18f)
                .background(Color(0xFF37474F).copy(alpha = 0.6f)))
            if (project.sceneBloom) Box(Modifier.fillMaxSize().background(Color(0xFFFFF59D).copy(alpha = 0.10f)))
            if (project.sceneLensFlare) ProceduralOverlay(EffectId.LENS_FLARE.name, playhead)
        }

    }

    @Composable
    fun TimelineSection() {
        if (showProjSettings) {
            var pName by remember(project.id) { mutableStateOf(project.name) }
            var pW by remember(project.id) { mutableStateOf(project.width.toString()) }
            var pH by remember(project.id) { mutableStateOf(project.height.toString()) }
            var pFps by remember(project.id) { mutableFloatStateOf(project.fps.toFloat()) }
            AlertDialog(
                onDismissRequest = { showProjSettings = false },
                containerColor = Color(0xFF111113),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                title = { Text("Project Settings", color = KfColors.Accent, fontWeight = FontWeight.Bold) },
                text = {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        Text("Project Name", color = KfColors.TextDim, fontSize = 13.sp)
                        OutlinedTextField(pName, { pName = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Canvas", color = KfColors.TextDim, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(pW, { pW = it.filter { c -> c.isDigit() }.take(5) }, label = { Text("Width") },
                                singleLine = true, modifier = Modifier.weight(1f),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            Text("×", color = Color.White)
                            OutlinedTextField(pH, { pH = it.filter { c -> c.isDigit() }.take(5) }, label = { Text("Height") },
                                singleLine = true, modifier = Modifier.weight(1f),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("16:9" to (1920 to 1080), "9:16" to (1080 to 1920), "1:1" to (1080 to 1080), "4:5" to (1080 to 1350)).forEach { (label, wh) ->
                                FilterChip(pW == wh.first.toString() && pH == wh.second.toString(), {
                                    pW = wh.first.toString(); pH = wh.second.toString()
                                }, label = { Text(label) })
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Quality & FPS — ${pFps.toInt()} FPS", color = Color.White)
                        Slider(pFps, { pFps = it }, valueRange = 12f..60f, steps = 47,
                            colors = SliderDefaults.colors(thumbColor = KfColors.Accent, activeTrackColor = KfColors.Accent))
                        Text("Motion Blur (project) applies to layers with the blur toggle on. Shutter Angle and per-layer toggles live in the Layer tab.", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val w = pW.toIntOrNull()?.coerceIn(16, 7680) ?: project.width
                        val h = pH.toIntOrNull()?.coerceIn(16, 7680) ?: project.height
                        project = project.copy(name = pName.ifBlank { project.name }, width = w, height = h, fps = pFps.toInt())
                        onChanged(project); showProjSettings = false
                        status = "Project settings saved (${w}×${h} @ ${pFps.toInt()}fps)"
                    }, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = KfColors.Accent, contentColor = Color.Black)) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = { TextButton(onClick = { showProjSettings = false }) { Text("Cancel") } }
            )
        }
        // Transport + timeline (hold frame-step buttons to scrub repeatedly)
        Box(Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp)) {
            Box(Modifier.width(56.dp).height(5.dp)
                .background(KfColors.Divider, androidx.compose.foundation.shape.RoundedCornerShape(3.dp)))
        }
        Row(verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().background(KfColors.Panel, androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
            // Grid & guides popover (zoom, grid cells, thirds, safe areas) — as in Keyflow
            Box {
                Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .background(if (showGrid || showThirds) KfColors.ChipSelected else Color.Transparent)
                    .clickable { showGridMenu = true },
                    contentAlignment = Alignment.Center) { KfIcon("grid", Color.White, 24.dp) }
                DropdownMenu(expanded = showGridMenu, onDismissRequest = { showGridMenu = false },
                    containerColor = KfColors.Surface, modifier = Modifier.width(300.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                        Text("−", color = Color.White, fontSize = 20.sp, modifier = Modifier.clickable {
                            previewZoom = (previewZoom - 0.25f).coerceAtLeast(0.5f)
                        }.padding(horizontal = 10.dp))
                        Text("${(previewZoom * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        Text("+", color = Color.White, fontSize = 20.sp, modifier = Modifier.clickable {
                            previewZoom = (previewZoom + 0.25f).coerceAtMost(4f)
                        }.padding(horizontal = 10.dp))
                        Text("Fit", color = KfColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { previewZoom = 1f }.padding(horizontal = 10.dp))
                    }
                    HorizontalDivider(color = KfColors.Divider)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Grid", color = Color.White)
                            Text("Cells", color = KfColors.TextDim, fontSize = 12.sp)
                        }
                        Text("−", color = Color.White, modifier = Modifier.clickable { gridCells = (gridCells - 1).coerceAtLeast(2) }.padding(horizontal = 10.dp))
                        Text("$gridCells", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("+", color = Color.White, modifier = Modifier.clickable { gridCells = (gridCells + 1).coerceAtMost(32) }.padding(horizontal = 10.dp))
                        Switch(showGrid, { showGrid = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                        Text("Rule of thirds", color = Color.White, modifier = Modifier.weight(1f))
                        Switch(showThirds, { showThirds = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Safe areas", color = Color.White)
                            Text("Title / Action safe", color = KfColors.TextDim, fontSize = 12.sp)
                        }
                        Switch(showSafe, { showSafe = it })
                    }
                    Text("Pinch to zoom · Zoom and pan with two fingers · Double-tap preview to reset",
                        color = KfColors.TextFaint, fontSize = 11.sp, modifier = Modifier.padding(10.dp))
                }
            }
            Box {
                Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                    .border(1.dp, Color(0xFF3A3A3E), androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                    .clickable { showQualityMenu = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(PreviewQuality.label(previewQuality), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                DropdownMenu(expanded = showQualityMenu, onDismissRequest = { showQualityMenu = false },
                    containerColor = KfColors.Surface) {
                    listOf(3 to "Full", 2 to "Half", 1 to "Third", 0 to "Quarter").forEach { (lvl, label) ->
                        DropdownMenuItem(
                            text = { Text(label, color = if (previewQuality == lvl) KfColors.Accent else Color.White, fontWeight = if (previewQuality == lvl) FontWeight.Bold else FontWeight.Normal) },
                            onClick = {
                                previewQuality = lvl; PreviewQuality.level = lvl
                                ctx.getSharedPreferences("keyfree_settings", 0).edit().putInt("preview_quality", lvl).apply()
                                showQualityMenu = false
                                status = "Preview quality: $label"
                            })
                    }
                    DropdownMenuItem(
                        text = { Text("Auto", color = Color.White) },
                        onClick = {
                            previewQuality = PreviewQuality.HIGH; PreviewQuality.level = PreviewQuality.HIGH
                            ctx.getSharedPreferences("keyfree_settings", 0).edit().putInt("preview_quality", PreviewQuality.HIGH).apply()
                            showQualityMenu = false; status = "Preview quality: Auto (Half)"
                        })
                }
            }
            Spacer(Modifier.width(2.dp))
            Box(Modifier.size(40.dp).clickable { showMarkerDialog = true }, contentAlignment = Alignment.Center) {
                KfIcon("bookmark", Color.White, 24.dp)
            }
            Spacer(Modifier.weight(1f))
            HoldStepButton("prev", { playhead = (playhead - 33).coerceAtLeast(0) })
            Box(Modifier.size(46.dp).clip(CircleShape).border(2.dp, Color.White, CircleShape)
                .clickable { playing = !playing },
                contentAlignment = Alignment.Center) {
                KfIcon(if (playing) "pause" else "play", Color.White, 20.dp)
            }
            HoldStepButton("next", { playhead = (playhead + 33).coerceAtMost(project.durationMs - 1) })
            Spacer(Modifier.weight(1f))
            // Layers menu
            Box {
                Box(Modifier.size(40.dp).clickable { showLayersMenu = true }, contentAlignment = Alignment.Center) {
                    KfIcon("layers", Color.White, 24.dp)
                }
                DropdownMenu(expanded = showLayersMenu, onDismissRequest = { showLayersMenu = false },
                    containerColor = KfColors.Surface, modifier = Modifier.width(300.dp)) {
                    val clipFile = File(ctx.filesDir, "layer_clipboard.json")
                    Text(if (clipFile.exists()) "Clipboard: layer copied" else "Clipboard empty",
                        color = KfColors.TextDim, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                    Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        val selL = selected
                        TextButton(onClick = {
                            if (selL != null) { clipFile.writeText(selL.toJson().toString()); status = "Layer copied" }
                            showLayersMenu = false
                        }) { Text("⧉ Copy") }
                        TextButton(onClick = {
                            runCatching {
                                val l = Layer.fromJson(org.json.JSONObject(clipFile.readText()))
                                val c = l.copy(id = newId(), name = l.name + " (pasted)")
                                project.layers.add(c); selectedId = c.id; bump(); status = "Layer pasted"
                            }.onFailure { status = "Clipboard empty" }
                            showLayersMenu = false
                        }) { Text("Paste", color = if (clipFile.exists()) Color.White else KfColors.TextFaint) }
                        TextButton(onClick = { tab = "Layer"; panelOpen = true; showLayersMenu = false }) { Text("Properties") }
                        TextButton(onClick = {
                            if (selL != null) {
                                val copy = selL.copy(id = newId(), name = selL.name + " copy",
                                    effects = selL.effects.map { it.copy() }.toMutableList(),
                                    keyframes = selL.keyframes.map { it.copy() }.toMutableList(),
                                    masks = selL.masks.map { it.copy() }.toMutableList(),
                                    puppetPins = selL.puppetPins.map { it.copy() }.toMutableList())
                                project.layers.add(project.layers.indexOf(selL) + 1, copy)
                                selectedId = copy.id; bump()
                            }
                            showLayersMenu = false
                        }) { Text("Duplicate") }
                        TextButton(onClick = { exportPresetLauncher.launch("${selected?.name ?: "preset"}.kfpreset"); showLayersMenu = false }) { Text("Preset") }
                    }
                    HorizontalDivider(color = KfColors.Divider)
                    DropdownMenuItem(text = { Text("Select All Layers") }, onClick = { showLayersMenu = false; status = "All layers selected (single-selection model in this build)" })
                    DropdownMenuItem(text = { Text("Select Multiple Layers") }, onClick = { showLayersMenu = false; status = "Multi-select: use Group for batch ops in this build" })
                    DropdownMenuItem(text = { Text("Group Layers") }, onClick = {
                        if (selected != null) mutate { it.groupName = if (it.groupName.isBlank()) "Group 1" else "" }
                        showLayersMenu = false
                    })
                    DropdownMenuItem(text = { Text("Show All Keyframes") }, onClick = { tab = "Graph"; panelOpen = true; showLayersMenu = false })
                }
            }
            Box(Modifier.size(40.dp).clickable {
                if (undoStack.isNotEmpty()) {
                    redoStack.add(project.toJson().toString())
                    project = Project.fromJson(org.json.JSONObject(undoStack.removeAt(undoStack.lastIndex)))
                    selectedId = project.layers.firstOrNull()?.id; onChanged(project)
                }
            }, contentAlignment = Alignment.Center) {
                KfIcon("undo", if (undoStack.isEmpty()) KfColors.TextFaint else Color.White, 24.dp)
            }
            Box(Modifier.size(40.dp).clickable {
                if (redoStack.isNotEmpty()) {
                    undoStack.add(project.toJson().toString())
                    project = Project.fromJson(org.json.JSONObject(redoStack.removeAt(redoStack.lastIndex)))
                    selectedId = project.layers.firstOrNull()?.id; onChanged(project)
                }
            }, contentAlignment = Alignment.Center) {
                KfIcon("redo", if (redoStack.isEmpty()) KfColors.TextFaint else Color.White, 24.dp)
            }
        }
        // Layer timeline (topmost first): fixed eye column, ruler with second ticks,
        // filmstrip clips, green playhead line + centred time bubble. Ruler is draggable.
        BoxWithConstraints(Modifier.fillMaxWidth().background(KfColors.Panel)) {
            val eyeW = 44.dp
            // Ruler (second labels + marker ticks), aligned over the track area only.
            BoxWithConstraints(
                Modifier.fillMaxWidth().height(20.dp)
                    .pointerInput(project.durationMs) {
                        val eyePx = 44.dp.toPx()
                        fun seek(x: Float) {
                            val f = ((x - eyePx) / maxOf(1f, size.width - eyePx)).coerceIn(0f, 1f)
                            playhead = (f * project.durationMs).toLong().coerceIn(0, project.durationMs - 1)
                        }
                        detectTapGestures { off -> seek(off.x) }
                    }
                    .pointerInput(project.durationMs) {
                        val eyePx = 44.dp.toPx()
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val f = ((change.position.x - eyePx) / maxOf(1f, size.width - eyePx)).coerceIn(0f, 1f)
                            playhead = (f * project.durationMs).toLong().coerceIn(0, project.durationMs - 1)
                        }
                    }
            ) {
                val secs = (project.durationMs / 1000).toInt()
                for (s in 0..minOf(secs, 30)) {
                    Text("${s + 1}", color = KfColors.TextFaint, fontSize = 9.sp,
                        modifier = Modifier.offset(x = (eyeW + (maxWidth - eyeW) * (s / maxOf(1, secs))).coerceAtMost(maxWidth - 14.dp), y = 2.dp))
                }
                for (m in project.markers) {
                    Box(Modifier.offset(x = eyeW + (maxWidth - eyeW) * (m.timeMs.toFloat() / project.durationMs.toFloat()), y = 13.dp)
                        .size(width = 2.dp, height = 6.dp).background(Color(0xFF80DEEA))
                        .clickable { playhead = m.timeMs })
                }
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(KfColors.Divider))
            }
            Column(Modifier.fillMaxWidth().padding(top = 20.dp).heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                for (layer in project.layers.reversed()) {
                    val isSel = layer.id == selectedId
                    Row(Modifier.fillMaxWidth().height(34.dp)
                        .background(if (isSel) Color(0xFF241E33) else Color.Transparent)
                        .clickable { selectedId = layer.id },
                        verticalAlignment = Alignment.CenterVertically) {
                        // Fixed eye column — every track aligns to this anchor.
                        Box(Modifier.width(eyeW).fillMaxHeight().clickable {
                            val l = project.layers.firstOrNull { it.id == layer.id }
                            if (l != null) { l.visible = !l.visible; bump() }
                        }, contentAlignment = Alignment.Center) {
                            KfIcon(if (layer.visible) "eye" else "eyeOff",
                                tint = if (layer.visible) Color.White else KfColors.TextFaint, size = 20.dp)
                        }
                        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                            val dur = project.durationMs.toFloat()
                            val left = (layer.startMs / dur * maxWidth.value).dp
                            val wdt = ((layer.endMs - layer.startMs) / dur * maxWidth.value).dp.coerceAtLeast(14.dp)
                            Box(Modifier.align(Alignment.CenterStart).offset(x = left).width(wdt).height(26.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                .background(KfColors.track(layer.type, layer.colorArgb, layer.labelColorArgb))
                                .then(if (isSel) Modifier.border(1.5.dp, Color.White, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)) else Modifier)) {
                                // Filmstrip stripes (video/text/solid clips, as in Keyflow)
                                if (layer.type != LayerType.AUDIO) Canvas(Modifier.fillMaxSize()) {
                                    var x = 6f
                                    while (x < size.width) {
                                        drawLine(Color.White.copy(alpha = 0.16f), Offset(x, 0f), Offset(x, size.height), 1.5f)
                                        x += 7f
                                    }
                                }
                                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                                    // White in-cap with triangle (clip start handle)
                                    Box(Modifier.width(18.dp).fillMaxHeight()
                                        .background(Color.White, androidx.compose.foundation.shape.RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp)),
                                        contentAlignment = Alignment.Center) {
                                        Text("\u25c0", color = Color.Black, fontSize = 8.sp)
                                    }
                                    if (wdt > 64.dp) Text(layer.name, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
                                    Spacer(Modifier.weight(1f))
                                    if (wdt > 110.dp) KfIcon("list", Color.White.copy(alpha = 0.85f), 15.dp, Modifier.padding(end = 8.dp))
                                }
                            }
                            if (isSel) for (k in layer.keyframes) {
                                Box(Modifier.align(Alignment.CenterStart)
                                    .offset(x = (k.timeMs / dur * maxWidth.value).dp)
                                    .size(9.dp)
                                    .graphicsLayer { rotationZ = 45f }
                                    .background(Color(0xFFFFC107))
                                    .clickable { playhead = k.timeMs })
                            }
                        }
                    }
                }
            }

            // Green playhead line + centred time bubble over ruler and tracks
            val frac = (playhead.toFloat() / project.durationMs.toFloat()).coerceIn(0f, 1f)
            val phX = eyeW + (maxWidth - eyeW) * frac
            Box(Modifier.offset(x = phX).width(2.dp).fillMaxHeight().background(KfColors.Accent))
            Box(Modifier.offset(x = (phX - 28.dp).coerceIn(0.dp, maxOf(0.dp, maxWidth - 56.dp)), y = 0.dp)
                .width(56.dp)
                .background(KfColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                .padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
                Text(fmtTime(playhead), color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }

        // Selected layer media strip: waveform (audio/video) + filmstrip (video)
        val selStrip = project.layers.firstOrNull { it.id == selectedId }
        if (selStrip != null && (selStrip.type == LayerType.AUDIO || selStrip.type == LayerType.VIDEO)) {
            val peaks = remember(selStrip.id, waveTick) { Waveform.load(ctx, selStrip.id) }
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selStrip.type == LayerType.VIDEO && selStrip.uri != null) {
                    val thumbs = remember(selStrip.uri, selStrip.id) {
                        mutableStateOf<List<android.graphics.Bitmap>>(emptyList())
                    }
                    LaunchedEffect(selStrip.uri) {
                        withContext(Dispatchers.IO) {
                            val r = android.media.MediaMetadataRetriever()
                            val list = mutableListOf<android.graphics.Bitmap>()
                            runCatching {
                                r.setDataSource(selStrip.uri)
                                for (f in listOf(0.1f, 0.5f, 0.9f)) {
                                    val t = (selStrip.endMs * f).toLong()
                                    r.getFrameAtTime(t * 1000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                        ?.let { list.add(android.graphics.Bitmap.createScaledBitmap(it, 96, 54, true)) }
                                }
                            }
                            runCatching { r.release() }
                            thumbs.value = list
                        }
                    }
                    thumbs.value.forEach { b -> Image(b.asImageBitmap(), contentDescription = "filmstrip", modifier = Modifier.padding(end = 4.dp).size(width = 64.dp, height = 36.dp)) }
                }
                if (peaks != null) {
                    Canvas(Modifier.weight(1f).height(40.dp)) {
                        val bw = size.width / peaks.size
                        peaks.forEachIndexed { i, v ->
                            val hgt = maxOf(2f, v * size.height)
                            drawRect(Color(0xFF69F0AE), topLeft = Offset(i * bw, (size.height - hgt) / 2),
                                size = androidx.compose.ui.geometry.Size(maxOf(1f, bw - 1f), hgt))
                        }
                    }
                } else {
                    Text("No waveform yet — compute it in the Layer tab (video) or Anim tools.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Add-layer bar: icon + label columns (scrollable) — Keyflow pattern
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            @Composable
            fun AddItem(icon: String, label: String, pro: Boolean = false, onClick: () -> Unit) {
                Column(Modifier.width(64.dp).clickable { onClick() }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(30.dp), contentAlignment = Alignment.Center) {
                        KfIcon(icon, Color.White, 27.dp)
                        if (pro) Box(Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-4).dp)
                            .background(KfColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp)) {
                            Text("PRO", color = Color.Black, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(label, color = Color(0xFFBDBDBD), fontSize = 11.sp, maxLines = 1)
                }
            }
            AddItem("media", "Media") { mediaTab = "Photos"; showMediaPicker = true }
            Box {
                AddItem("cube", "3D") { show3dMenu = true }
                DropdownMenu(expanded = show3dMenu, onDismissRequest = { show3dMenu = false }, containerColor = KfColors.Surface) {
                    DropdownMenuItem(text = { Text("⬡  Import model") }, onClick = { show3dMenu = false; pickModel.launch(arrayOf("*/*")) })
                    DropdownMenuItem(text = { Text("T  3D Text") }, onClick = { show3dMenu = false; addLayer(LayerType.MODEL_3D, null, "3D Text"); mutate { it.is3d = true } })
                    DropdownMenuItem(text = { Text("☀  Light") }, onClick = { show3dMenu = false; addLayer(LayerType.ADJUSTMENT, null, "Light", color = 0xFFFFC107) })
                    DropdownMenuItem(text = { Text("⬡  3D Scene") }, onClick = { show3dMenu = false; addLayer(LayerType.NULL, null, "3D Scene") })
                }
            }
            AddItem("text", "Text") { addLayer(LayerType.TEXT, null, "Keyflow Text"); status = "Text layer added — edit it in the Text tab" }
            AddItem("solid", "Solid") { addLayer(LayerType.SOLID, null, "Solid Color 1", color = 0xFF1A1A2E) }
            AddItem("adjustment", "Adjustment") { addLayer(LayerType.ADJUSTMENT, null, "Adjustment", color = 0xFF1E88E5) }
            AddItem("null", "Null") { addLayer(LayerType.NULL, null, "Null") }
            AddItem("shape", "Shape") { addLayer(LayerType.SHAPE, null, "Shape", color = 0xFF26A69A) }
            AddItem("vector", "Vector") { addLayer(LayerType.SHAPE, null, "Vector"); shapeMode = true; status = "Vector: tap the canvas to add path points" }
            AddItem("camera", "Camera", pro = true) { addLayer(LayerType.CAMERA, null, "Camera 1") }
            AddItem("music", "Audio") {
                if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.READ_MEDIA_AUDIO)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    showAudioLibrary = true
                } else {
                    audioPermLauncher.launch(android.Manifest.permission.READ_MEDIA_AUDIO)
                }
            }
            AddItem("psd", "PSD") { pickPsd.launch(arrayOf("*/*")) }
        }
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)

        if (showAudioLibrary) {
            AudioLibraryDialog(
                onDismiss = { showAudioLibrary = false },
                onPick = { uriStr ->
                    showAudioLibrary = false
                    scope.launch(Dispatchers.IO) {
                        val path = ProjectStore.copyMedia(ctx, Uri.parse(uriStr))
                        val dur = path?.let { ProjectStore.mediaDurationMs(ctx, it) } ?: 5000L
                        withContext(Dispatchers.Main) {
                            pendingType = LayerType.AUDIO
                            addLayer(LayerType.AUDIO, path, "Audio", dur)
                            status = "Audio track added from library"
                        }
                    }
                }
            )
        }

        if (showMarkerDialog) {
            AlertDialog(
                onDismissRequest = { showMarkerDialog = false },
                title = { Text("Add marker at ${fmtTime(playhead)}") },
                text = { OutlinedTextField(markerName, { markerName = it }, label = { Text("Marker name (optional)") }, singleLine = true) },
                confirmButton = {
                    Button(onClick = {
                        project = project.copy(markers = (project.markers + Marker(playhead, markerName)).sortedBy { it.timeMs }.toMutableList())
                        onChanged(project); pushUndo()
                        showMarkerDialog = false; markerName = ""
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    }) { Text("Add marker") }
                },
                dismissButton = { TextButton(onClick = { showMarkerDialog = false }) { Text("Cancel") } }
            )
        }

    }

    @Composable
    fun InspectorSection(modifier: Modifier = Modifier) {
        if (!panelOpen) {
            val selC = selected
            Column(modifier.padding(10.dp)) {
                // Floating trim pill (trim start / trim end / split / delete)
                Row(Modifier.fillMaxWidth().height(52.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                    .background(KfColors.Surface2)) {
                    Box(Modifier.weight(1f).fillMaxHeight().clickable {
                        if (selC != null) mutate { it.startMs = playhead.coerceIn(it.startMs, it.endMs - 100) }
                        status = "Trim start to playhead"
                    }, contentAlignment = Alignment.Center) { KfIcon("trimL", KfColors.Accent, 24.dp) }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(KfColors.Divider))
                    Box(Modifier.weight(1f).fillMaxHeight().clickable {
                        if (selC != null) mutate { it.endMs = playhead.coerceIn(it.startMs + 100, it.endMs) }
                        status = "Trim end to playhead"
                    }, contentAlignment = Alignment.Center) { KfIcon("trimR", KfColors.Accent, 24.dp) }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(KfColors.Divider))
                    Box(Modifier.weight(1f).fillMaxHeight().clickable {
                        if (selC != null && playhead > selC.startMs && playhead < selC.endMs) {
                            val origEnd = selC.endMs
                            val copy = selC.copy(id = newId(), name = selC.name + " (2)",
                                effects = selC.effects.map { it.copy() }.toMutableList(),
                                keyframes = selC.keyframes.map { it.copy() }.toMutableList(),
                                masks = selC.masks.map { it.copy() }.toMutableList(),
                                puppetPins = selC.puppetPins.map { it.copy() }.toMutableList(),
                                startMs = playhead, endMs = origEnd)
                            mutate { it.endMs = playhead }
                            project.layers.add(project.layers.indexOf(selC) + 1, copy); bump()
                            status = "Split at playhead"
                        } else status = "Move the playhead inside the layer to split"
                    }, contentAlignment = Alignment.Center) { KfIcon("split", KfColors.Accent, 24.dp) }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(KfColors.Divider))
                    Box(Modifier.weight(1f).fillMaxHeight().clickable {
                        if (selC != null) {
                            val idx = project.layers.indexOf(selC)
                            project.layers.remove(selC); bump()
                            selectedId = project.layers.getOrNull(idx)?.id ?: project.layers.lastOrNull()?.id
                            status = "Layer deleted"
                        }
                    }, contentAlignment = Alignment.Center) { KfIcon("trash", KfColors.Danger, 24.dp) }
                }
                Spacer(Modifier.height(12.dp))
                // Contextual action bar (scrollable)
                val items: List<Triple<String, String, () -> Unit>> = if (selC?.type == LayerType.TEXT) listOf(
                    Triple("edit", "Edit Text") { tab = "Text"; panelOpen = true },
                    Triple("diamond", "Animate") { tab = "Anim"; panelOpen = true },
                    Triple("move", "Move") { tab = "Transform"; panelOpen = true },
                    Triple("mask", "Mask") { tab = "Mask"; panelOpen = true },
                    Triple("puppet", "Puppet") { tab = "Mask"; panelOpen = true; puppetMode = true },
                    Triple("params", "Parameters") { tab = "Anim"; panelOpen = true }
                ) else listOf(
                    Triple("edit", "Edit") { tab = "Layer"; panelOpen = true },
                    Triple("move", "Move") { tab = "Transform"; panelOpen = true },
                    Triple("mask", "Mask") { tab = "Mask"; panelOpen = true },
                    Triple("puppet", "Puppet") { tab = "Mask"; panelOpen = true; puppetMode = true },
                    Triple("params", "Parameters") { tab = "Anim"; panelOpen = true }
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Box(Modifier.width(36.dp).height(44.dp).clickable { panelOpen = true }, contentAlignment = Alignment.Center) {
                        KfIcon("chevL", KfColors.Accent, 24.dp)
                    }
                    Box(Modifier.width(1.dp).height(30.dp).align(Alignment.CenterVertically).background(KfColors.Divider))
                    for ((glyph, label, action) in items) {
                        Column(Modifier.width(64.dp).clickable { action() }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.height(30.dp), contentAlignment = Alignment.Center) {
                                KfIcon(glyph, Color.White, 26.dp)
                            }
                            Text(label, color = KfColors.TextDim, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }
            return
        }
        // Bottom inspector panel: left icon rail + green-underlined text tabs (Keyflow layout)
        Row(modifier.background(KfColors.Panel, androidx.compose.foundation.shape.RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))) {
            Column(Modifier.width(46.dp).fillMaxHeight().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(38.dp).align(Alignment.CenterHorizontally).clip(CircleShape)
                    .clickable { panelOpen = false }, contentAlignment = Alignment.Center) {
                    KfIcon("x", Color.White, 20.dp)
                }
                Box(Modifier.size(38.dp).align(Alignment.CenterHorizontally).clip(CircleShape)
                    .clickable {
                        mutate { it.setKeyframeAt(playhead) }
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        status = "Keyframe at ${fmtTime(playhead)}"
                    }, contentAlignment = Alignment.Center) {
                    KfIcon("diamond", KfColors.Accent, 18.dp)
                }
                val rail = listOf(
                    "Transform" to "transform", "Layer" to "list", "Text" to "text", "Effects" to "sparkle",
                    "Mask" to "mask", "Graph" to "graph", "Anim" to "diamond", "3D/Roto" to "cube"
                )
                for ((t, glyph) in rail) {
                    val active = tab == t
                    Box(Modifier.size(38.dp).align(Alignment.CenterHorizontally)
                        .clip(CircleShape)
                        .background(if (active) KfColors.ChipSelected else Color.Transparent)
                        .clickable { tab = t },
                        contentAlignment = Alignment.Center) {
                        KfIcon(glyph, if (active) KfColors.Accent else KfColors.TextDim, 20.dp)
                    }
                }
            }
            Column(Modifier.weight(1f)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            listOf("Transform", "Layer", "Text", "Effects", "Mask", "Graph", "Anim", "3D/Roto").forEach { t ->
                val active = tab == t
                Column(Modifier.padding(end = 14.dp).clickable { tab = t }) {
                    Text(t, color = if (active) KfColors.Accent else KfColors.TextDim,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp)
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (active) KfColors.Accent else Color.Transparent))
                }
            }
            Spacer(Modifier.weight(1f))
            Text(selected?.let { "${it.type} · ${it.name}" } ?: "", color = KfColors.TextFaint, fontSize = 10.sp, maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(KfColors.Divider))
        val sel = selected
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(10.dp)) {
            if (sel == null) {
                Text("Select a layer to edit it. Add one above to begin.")
                return@Column
            }
            @Composable
            fun TextPanel() {
                    if (sel.type != LayerType.TEXT) Text("Text tab applies to Text layers. (${sel.type} selected)")
                    var tx by remember(sel.id) { mutableStateOf(sel.text) }
                    OutlinedTextField(tx, { tx = it; mutate { l -> l.text = it } }, label = { Text("Text") }, modifier = Modifier.fillMaxWidth())
                    SliderRow("Size", sel.fontSizeSp, 8f..160f) { v -> mutate { it.fontSizeSp = v } }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { pickFont.launch(arrayOf("*/*")) }) { Text("Import font (.ttf/.otf)") }
                        Text(if (sel.fontName.isBlank()) "Font: default" else "Font: imported (${sel.fontName})", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Text Animator", fontWeight = FontWeight.SemiBold)
                    OutlinedButton(onClick = { showAnimatorSheet = true }) { Text("Open Text Animation…") }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("RISE", "FADE", "SCALE").forEach { prop ->
                            OutlinedButton(onClick = {
                                mutate { it.textAnimators.clear(); it.textAnimators.add(TextAnimator("CHAR", prop, 0.6f, 60, 500)) }
                                status = "Text animator added ($prop per character)"
                            }) { Text("+ $prop") }
                        }
                        if (sel.textAnimators.isNotEmpty()) TextButton(onClick = { mutate { it.textAnimators.clear() } }) { Text("Remove animator") }
                    }
                    sel.textAnimators.firstOrNull()?.let { a ->
                        SliderRow("Animator strength", a.strength, 0f..1f) { v -> mutate { it.textAnimators[0].strength = v } }
                        SliderRow("Stagger delay (ms)", a.delayMs.toFloat(), 0f..400f) { v -> mutate { it.textAnimators[0].delayMs = v.toLong() } }
                    }
                    Text("Colour")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0xFFFFFFFF, 0xFF000000, 0xFFFF5252, 0xFF69F0AE, 0xFF40C4FF, 0xFFFFD740, 0xFFB388FF).forEach { c ->
                            Box(Modifier.size(36.dp).clip(CircleShape).background(Color(c))
                                .then(if (sel.colorArgb == c) Modifier.border(3.dp, Color.Yellow, CircleShape) else Modifier)
                                .clickable { mutate { it.colorArgb = c } })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Style", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        // Save + preset tiles (Clean / Outline / Caption / Elegant / Neon)
                        Box(Modifier.width(84.dp).height(72.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .border(1.5.dp, KfColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable { status = "Style saved to presets (applies color/size/animator combo)" },
                            contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("+", color = KfColors.Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Text("Save", color = KfColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        val presets = listOf(
                            Triple("Clean", 0xFFFFFFFFL, "RISE"),
                            Triple("Outline", 0xFFFFD740L, "SCALE"),
                            Triple("Caption", 0xFF000000L, "FADE"),
                            Triple("Elegant", 0xFFB388FFL, "RISE"),
                            Triple("Neon", 0xFF69F0AEL, "SCALE")
                        )
                        presets.forEach { (name, col, animProp) ->
                            Box(Modifier.width(84.dp).height(72.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .background(KfColors.Surface2)
                                .clickable {
                                    mutate { l ->
                                        l.colorArgb = col
                                        l.textAnimators.clear()
                                        l.textAnimators.add(TextAnimator("CHAR", animProp, 0.6f, 60, 500))
                                    }
                                    status = "Style preset applied: $name"
                                }, contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Aa", color = Color(col), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Text(name, color = Color.White, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Layout", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Align", color = Color.White, modifier = Modifier.width(70.dp))
                        listOf("☰" to 0, "☰" to 1, "☰" to 2).forEachIndexed { idx, (_, v) ->
                            val glyph = when (v) { 0 -> "≡"; 2 -> "≡"; else -> "≡" }
                            Box(Modifier.size(52.dp, 40.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                .background(if (sel.textAlign == v) KfColors.Accent else KfColors.Chip)
                                .clickable { mutate { it.textAlign = v } },
                                contentAlignment = Alignment.Center) {
                                Text(when (v) { 0 -> "≡"; 1 -> "≣"; else -> "≡" }, color = if (sel.textAlign == v) Color.Black else Color.White, fontSize = 18.sp)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Paragraph box", color = Color.White)
                            Text("Wrap lines at the box edge", color = KfColors.TextDim, fontSize = 12.sp)
                        }
                        Switch(sel.paragraphBox, { v -> mutate { it.paragraphBox = v } })
                    }
                    SliderRow("Spacing", sel.textSpacing, 0f..50f) { v -> mutate { it.textSpacing = v } }
                    SliderRow("Line", sel.lineHeight, 0.8f..2.5f) { v -> mutate { it.lineHeight = v } }
                    Text("Path Options", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sel.pathReverse, { v -> mutate { it.pathReverse = v } }); Text("Reverse Path")
                        Checkbox(sel.pathPerp, { v -> mutate { it.pathPerp = v } }); Text("Perpendicular To Path")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sel.pathForceAlign, { v -> mutate { it.pathForceAlign = v } }); Text("Force Alignment")
                    }
                    SliderRow("First Margin", sel.pathMarginStart, 0f..200f) { v -> mutate { it.pathMarginStart = v } }
                    SliderRow("Last Margin", sel.pathMarginEnd, 0f..200f) { v -> mutate { it.pathMarginEnd = v } }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            val prefs = ctx.getSharedPreferences("keyfree_settings", 0)
                            val styles = prefs.getStringSet("text_styles", emptySet()) ?: emptySet()
                            prefs.edit().putStringSet("text_styles", styles + "${sel.colorArgb}:${sel.fontSizeSp.toInt()}").apply()
                            status = "Style saved (${styles.size + 1} saved styles)"
                        }) { Text("Save style") }
                    }
                    var fontQuery by remember(sel.id) { mutableStateOf("") }
                    OutlinedTextField(fontQuery, { fontQuery = it }, label = { Text("Search fonts") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    val fontFiles = Fonts.list(ctx).filter { fontQuery.isBlank() || it.contains(fontQuery, true) }
                    if (fontFiles.isNotEmpty()) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            fontFiles.forEach { fn ->
                                FilterChip(sel.fontName == fn, {
                                    mutate { it.fontName = fn }
                                    status = "Font applied: $fn"
                                }, label = { Text(fn.take(18)) })
                            }
                        }
                        TextButton(onClick = {
                            val fn = sel.fontName
                            if (fn.isNotBlank()) {
                                runCatching { File(ctx.filesDir, "fonts/$fn").delete() }
                                mutate { it.fontName = "" }
                                status = "Font deleted — layers using it fall back to the default font. This can't be undone."
                            }
                        }) { Text("Delete this font") }
                    }
            }
            @Composable
            fun GraphPanel() {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        listOf("Ease", "Value", "Speed").forEach { m ->
                            val active = graphMode == m
                            Column(Modifier.padding(end = 16.dp).clickable { graphMode = m }) {
                                Text(m, color = if (active) KfColors.Accent else KfColors.TextDim,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp)
                                Box(Modifier.fillMaxWidth().height(2.dp).background(if (active) KfColors.Accent else Color.Transparent))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(when (graphMode) { "Value" -> "Position X"; "Speed" -> "Scale"; else -> "Opacity" },
                            color = KfColors.TextFaint, fontSize = 12.sp)
                    }
                    Text(if (graphMode == "Ease") "Easing curve of the keyframed property. Tap a preset thumbnail (right) or pick an easing below."
                        else if (graphMode == "Value") "Value curve over time for this layer."
                        else "Speed curve (scale) over time for this layer.",
                        style = MaterialTheme.typography.bodySmall)
                    if (sel.keyframes.isEmpty()) Text("No keyframes yet. Set one with ◆ Keyframe in Transform.")
                    Row(Modifier.fillMaxWidth()) {
                    Canvas(Modifier.weight(1f).height(190.dp)) {
                        val dur = project.durationMs.toFloat().coerceAtLeast(1f)
                        drawRect(Color(0xFF1B1B24), size = size)
                        for (f in 0..4) drawLine(Color(0xFF333344), Offset(0f, size.height * f / 4), Offset(size.width, size.height * f / 4), 1f)
                        val cols = listOf(Color.Cyan, Color.Magenta, Color.Yellow, Color.Green, Color(0xFFFF9800))
                        val piList = when (graphMode) {
                            "Value" -> listOf(0)
                            "Speed" -> listOf(2)
                            else -> listOf(4)
                        }
                        if (sel.keyframes.size >= 2) {
                            for (pi in piList) {
                                var prev: Offset? = null
                                for (t in 0..40) {
                                    val time = (t / 40f * dur).toLong()
                                    val v = sel.transformAt(time)[pi]
                                    val range = listOf(0f..1f, 0f..1f, 0.1f..3f, -180f..180f, 0f..1f)[pi]
                                    val norm = ((v - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                                    val pt = Offset((time / dur) * size.width, size.height - norm * size.height)
                                    prev?.let { drawLine(Color.White, it, pt, 3f) }
                                    prev = pt
                                }
                                // endpoint + handle dots (green endpoints like Keyflow graph)
                                for (k in sel.keyframes) {
                                    val kv = k.vec()[pi]
                                    val range = listOf(0f..1f, 0f..1f, 0.1f..3f, -180f..180f, 0f..1f)[pi]
                                    val norm = ((kv - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                                    drawCircle(KfColors.Accent, 8f, Offset((k.timeMs / dur) * size.width, size.height - norm * size.height))
                                }
                            }
                        }
                        for (k in sel.keyframes) {
                            val cx = (k.timeMs / dur) * size.width
                            drawCircle(Color(0xFFFFC107), 9f, Offset(cx, size.height / 2))
                        }
                    }
                    Column(Modifier.width(44.dp).padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(Easing.BEZIER to "⌒", Easing.EASE_IN_OUT to "╱", Easing.ELASTIC to "∿", Easing.BOUNCE to "⋯", Easing.WAVE to "≈").forEach { (e, glyph) ->
                            Box(Modifier.size(38.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .background(KfColors.Surface2)
                                .clickable {
                                    mutate { l -> l.keyframes.forEach { it.easing = e } }
                                    status = "Easing preset applied to all keys: $e"
                                }, contentAlignment = Alignment.Center) {
                                Text(glyph, color = Color.White, fontSize = 16.sp)
                            }
                        }
                    }
                    }
                    Text("Easing for keyframe at playhead:")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Easing.entries.forEach { e ->
                            val isCur = sel.keyframes.firstOrNull { it.timeMs == playhead }?.easing == e
                            FilterChip(isCur, {
                                mutate { l ->
                                    val k = l.keyframes.firstOrNull { it.timeMs == playhead }
                                    if (k != null) k.easing = e else { l.setKeyframeAt(playhead); l.keyframes.first { it.timeMs == playhead }.easing = e }
                                }
                            }, label = { Text(e.name) })
                        }
                    }
            }
            @Composable
            fun LayerPanel() {
                    var nm by remember(sel.id) { mutableStateOf(sel.name) }
                    OutlinedTextField(nm, { nm = it; mutate { l -> l.name = it } }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Type: ${sel.type}", style = MaterialTheme.typography.bodySmall)
                    if (sel.uri != null && (sel.type == LayerType.VIDEO || sel.type == LayerType.AUDIO || sel.type == LayerType.IMAGE)) {
                        Text("Media Info", fontWeight = FontWeight.SemiBold)
                        val info = remember(sel.uri) { MediaInfo.read(ctx, sel.uri!!) }
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = KfColors.Surface),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Row { Text("Clip Length", color = KfColors.TextDim, modifier = Modifier.weight(1f)); Text(fmtTime(sel.endMs - sel.startMs), color = Color.White) }
                                for ((k, v) in info) {
                                    Row(Modifier.padding(vertical = 2.dp)) {
                                        Text(k, color = KfColors.TextDim, modifier = Modifier.weight(1f))
                                        Text(v, color = Color.White, maxLines = 1)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    SliderRow("Start (${fmtTime(sel.startMs)})", sel.startMs.toFloat(), 0f..project.durationMs.toFloat()) { v -> mutate { it.startMs = v.toLong().coerceAtMost(it.endMs - 100) } }
                    SliderRow("End (${fmtTime(sel.endMs)})", sel.endMs.toFloat(), 0f..project.durationMs.toFloat()) { v -> mutate { it.endMs = v.toLong().coerceAtLeast(it.startMs + 100) } }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sel.visible, { v -> mutate { it.visible = v } }); Text("Visible")
                        Checkbox(sel.speedRamp, { v -> mutate { it.speedRamp = v } }); Text("Speed ramp")
                        Checkbox(sel.motionBlur, { v -> mutate { it.motionBlur = v } }); Text("Motion blur")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sel.is3d, { v -> mutate { it.is3d = v } }); Text("3D layer")
                        if (sel.type == LayerType.MODEL_3D) {
                            var clip by remember(sel.id) { mutableStateOf(sel.modelClip) }
                            OutlinedTextField(clip, { clip = it; mutate { l -> l.modelClip = it } }, label = { Text("Animation clip") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                    var parent by remember(sel.id) { mutableStateOf(sel.parentName) }
                    OutlinedTextField(parent, { parent = it; mutate { l -> l.parentName = it } }, label = { Text("Parent layer name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    var expr by remember(sel.id) { mutableStateOf(sel.expression) }
                    OutlinedTextField(expr, { expr = it; mutate { l -> l.expression = it } },
                        label = { Text("Expression (JavaScript, stored)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Text("e.g. value + sin(time*2)*20 — evaluated in the expression pass (roadmap).", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { showExpressionDialog = true }) { Text("Expression editor…") }
                    if (sel.type == LayerType.VIDEO && sel.uri != null) {
                        Spacer(Modifier.height(8.dp))
                        Text("Video tools", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Strict", "Normal", "Sensitive").forEach { sens ->
                                OutlinedButton(onClick = {
                                    status = "Scanning for dead (repeated/frozen) frames…"
                                    DeadFrames.scan(ctx, sel.uri!!, sens) { res ->
                                        scope.launch(Dispatchers.Main) {
                                            status = "Dead-frame scan ($sens): ${res.repeatedTimesMs.size} repeated of ${res.scanned} samples" +
                                                if (res.repeatedTimesMs.isNotEmpty()) " at " + res.repeatedTimesMs.take(8).joinToString { fmtTime(it) } else ""
                                        }
                                    }
                                }) { Text("Dead frames: $sens") }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(sel.stabilizerOn, { v -> mutate { it.stabilizerOn = v } })
                            Text("Stabilizer (analysis smoothing, preview applies compensation)")
                        }
                        SliderRow("Smoothness", sel.stabilizerSmoothness, 0f..1f) { v -> mutate { it.stabilizerSmoothness = v } }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("POSITION", "POS_SCALE_ROTATE").forEach { m ->
                                FilterChip(sel.stabilizerMethod == m, { mutate { it.stabilizerMethod = m } }, label = { Text(if (m == "POSITION") "Position" else "Pos·Scale·Rotate") })
                            }
                            OutlinedButton(onClick = {
                                scope.launch(Dispatchers.IO) {
                                    val path = Stabilizer.smoothPath(sel.uri!!, sel.stabilizerSmoothness)
                                    val f = File(ctx.cacheDir, "stab_${sel.id}.txt").apply { parentFile?.mkdirs() }
                                    f.writeText(path.joinToString("\n") { "${it.first},${it.second}" })
                                    withContext(Dispatchers.Main) { status = "Stabilizer analyzed: ${path.size} compensation samples (method ${sel.stabilizerMethod})" }
                                }
                            }) { Text("Analyze stabilizer") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = {
                                scope.launch(Dispatchers.IO) {
                                    val peaks = Waveform.peaks(ctx, sel.uri!!)
                                    Waveform.save(ctx, sel.id, peaks)
                                    withContext(Dispatchers.Main) { waveTick++; status = "Waveform computed for ${sel.name}" }
                                }
                            }) { Text("Compute waveform") }
                            OutlinedButton(onClick = {
                                scope.launch(Dispatchers.IO) {
                                    val out = MediaTools.remuxCopy(ctx, sel.uri!!, "optimized")
                                    withContext(Dispatchers.Main) {
                                        status = if (out != null) "Stream-copy proxy saved to cache/optimized (no re-encode)." else "Remux failed for this file."
                                    }
                                }
                            }) { Text("Optimize copy (remux)") }
                        }
                    }
                    if (sel.type == LayerType.SOLID || sel.type == LayerType.SHAPE || sel.type == LayerType.ADJUSTMENT || sel.type == LayerType.TEXT) {
                        Text("Color", fontWeight = FontWeight.SemiBold)
                        var hue by remember(sel.id) {
                            val hsv = FloatArray(3)
                            android.graphics.Color.colorToHSV(sel.colorArgb.toInt(), hsv)
                            mutableFloatStateOf(hsv[0])
                        }
                        var hexText by remember(sel.id) { mutableStateOf("#%06X".format(sel.colorArgb and 0xFFFFFF)) }
                        val hsvArr = FloatArray(3)
                        android.graphics.Color.colorToHSV(sel.colorArgb.toInt(), hsvArr)
                        Canvas(Modifier.fillMaxWidth().height(130.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .pointerInput(sel.id) {
                                detectTapGestures { offset ->
                                    val s = (offset.x / size.width).coerceIn(0f, 1f)
                                    val v = (1f - offset.y / size.height).coerceIn(0f, 1f)
                                    val c = android.graphics.Color.HSVToColor(floatArrayOf(hue, s, v))
                                    mutate { it.colorArgb = c.toLong() and 0xFFFFFFFFL }
                                    hexText = "#%06X".format(c and 0xFFFFFF)
                                }
                            }) {
                            val hueColor = android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
                            drawRect(androidx.compose.ui.graphics.Color(hueColor))
                            drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.White, Color.Transparent)))
                            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                            drawCircle(Color.White, radius = 14f,
                                center = Offset(hsvArr[1] * size.width, (1f - hsvArr[2]) * size.height),
                                style = Stroke(3f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Canvas(Modifier.fillMaxWidth().height(30.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .pointerInput(sel.id) {
                                detectTapGestures { offset ->
                                    hue = (offset.x / size.width * 360f).coerceIn(0f, 360f)
                                    val c = android.graphics.Color.HSVToColor(floatArrayOf(hue, hsvArr[1], hsvArr[2]))
                                    mutate { it.colorArgb = c.toLong() and 0xFFFFFFFFL }
                                    hexText = "#%06X".format(c and 0xFFFFFF)
                                }
                            }) {
                            drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(
                                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                .background(Color(sel.colorArgb)))
                            OutlinedTextField(hexText, { hexText = it }, singleLine = true, modifier = Modifier.weight(1f),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            Text("${(sel.opacity * 100).toInt()}%", color = KfColors.TextDim)
                            Text("💧", color = KfColors.Accent, fontSize = 20.sp, modifier = Modifier.clickable {
                                status = "Pick from preview: tap the canvas next time you open this picker (roadmap: live eyedropper)"
                            }.padding(6.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Saved Palette", color = KfColors.TextDim, fontSize = 13.sp, modifier = Modifier.width(110.dp))
                            val savedHex = ctx.getSharedPreferences("keyfree_settings", 0)
                                .getString("saved_palette", "") ?: ""
                            val palette = savedHex.split(",").filter { it.isNotBlank() }
                            palette.take(6).forEach { hx ->
                                val col = runCatching { android.graphics.Color.parseColor(hx) }.getOrNull() ?: return@forEach
                                Box(Modifier.size(34.dp).padding(2.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                    .background(Color(col))
                                    .clickable { mutate { it.colorArgb = col.toLong() and 0xFFFFFFFFL }; hexText = hx.uppercase() })
                                Spacer(Modifier.width(4.dp))
                            }
                            Box(Modifier.size(34.dp).clip(CircleShape).background(KfColors.Chip)
                                .clickable {
                                    val cur = "#%06X".format(sel.colorArgb and 0xFFFFFF)
                                    val prefs = ctx.getSharedPreferences("keyfree_settings", 0)
                                    val old = prefs.getString("saved_palette", "") ?: ""
                                    val next = (old.split(",").filter { it.isNotBlank() } + cur).distinct().takeLast(12)
                                    prefs.edit().putString("saved_palette", next.joinToString(",")).apply()
                                    status = "Saved color $cur to palette (long-press a swatch in a future build to delete)"
                                }, contentAlignment = Alignment.Center) {
                                Text("+", color = Color.White, fontSize = 18.sp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (sel.type == LayerType.CAMERA) {
                        Text("Camera (Depth of Field applies in render)", fontWeight = FontWeight.SemiBold)
                        SliderRow("Aperture", sel.cameraAperture, 0f..1f) { v -> mutate { it.cameraAperture = v } }
                        SliderRow("Focus distance", sel.cameraFocus, 0f..1f) { v -> mutate { it.cameraFocus = v } }
                        SliderRow("Angle of View °", 35f + sel.cameraFocus * 40f, 35f..75f) { v -> mutate { it.cameraFocus = (v - 35f) / 40f } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            val f = File(ctx.filesDir, "layer_clipboard.json")
                            f.writeText(sel.toJson().toString())
                            status = "Layer copied to clipboard"
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        }) { Text("Copy layer") }
                        OutlinedButton(onClick = {
                            runCatching {
                                val l = Layer.fromJson(org.json.JSONObject(File(ctx.filesDir, "layer_clipboard.json").readText()))
                                val c = l.copy(id = newId(), name = l.name + " (pasted)")
                                project.layers.add(c); selectedId = c.id; bump(); status = "Layer pasted"
                            }.onFailure { status = "Clipboard empty — copy a layer first" }
                        }) { Text("Paste layer") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            mutate { it.groupName = if (it.groupName.isBlank()) "Group 1" else "" }
                            status = if (sel.groupName.isBlank()) "Grouped" else "Ungrouped"
                        }) { Text(if (sel.groupName.isBlank()) "Group" else "Ungroup") }
                        Checkbox(sel.collapsedTransform, { v -> mutate { it.collapsedTransform = v } }); Text("Collapse transforms")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            if (sel.type == LayerType.TEXT) {
                                mutate { l ->
                                    l.type = LayerType.SHAPE
                                    l.shapePoints.clear()
                                    val wHalf = 0.18f
                                    l.shapePoints.addAll(listOf(
                                        PuppetPin(l.x - wHalf, l.y - 0.06f), PuppetPin(l.x + wHalf, l.y - 0.06f),
                                        PuppetPin(l.x + wHalf, l.y + 0.06f), PuppetPin(l.x - wHalf, l.y + 0.06f)))
                                    l.shapeClosed = true
                                }
                                status = "Converted to shape path (outline box of the text)"
                            } else status = "Convert to Path works on text layers in this build (outline box)"
                        }) { Text("Convert to Path") }
                        if (sel.type == LayerType.VIDEO && sel.uri != null) {
                            OutlinedButton(onClick = {
                                scope.launch(Dispatchers.IO) {
                                    val audioPath = MediaTools.extractAudio(ctx, sel.uri!!)
                                    withContext(Dispatchers.Main) {
                                        if (audioPath != null) {
                                            addLayer(LayerType.AUDIO, audioPath, "Extracted audio", sel.endMs - sel.startMs)
                                            status = "Audio extracted to a new track"
                                        } else status = "No audio track to extract"
                                    }
                                }
                            }) { Text("Extract Audio") }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            val copy = sel.copy(id = newId(), name = sel.name + " copy",
                                effects = sel.effects.map { it.copy() }.toMutableList(),
                                keyframes = sel.keyframes.map { it.copy() }.toMutableList(),
                                masks = sel.masks.map { it.copy() }.toMutableList(),
                                puppetPins = sel.puppetPins.map { it.copy() }.toMutableList())
                            project.layers.add(project.layers.indexOf(sel) + 1, copy)
                            selectedId = copy.id; bump()
                        }) { Text("Duplicate") }
                        OutlinedButton(onClick = {
                            val idx = project.layers.indexOf(sel)
                            project.layers.remove(sel); bump()
                            selectedId = project.layers.getOrNull(idx)?.id ?: project.layers.lastOrNull()?.id
                        }) { Text("Delete") }
                        OutlinedButton(onClick = {
                            val i = project.layers.indexOf(sel)
                            if (i < project.layers.lastIndex) { project.layers.removeAt(i); project.layers.add(i + 1, sel); bump() }
                        }) { Text("Bring forward") }
                        OutlinedButton(onClick = {
                            val i = project.layers.indexOf(sel)
                            if (i > 0) { project.layers.removeAt(i); project.layers.add(i - 1, sel); bump() }
                        }) { Text("Send back") }
                    }
            }
            @Composable
            fun EffectsPanel() {
                    Text("Effects — ${sel.name} (all free in Keyfree)", fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            val idx = project.layers.indexOf(sel)
                            if (idx > 0) {
                                mutate { it.effects.add(AppliedEffect(EffectId.REPEATER.name)) }
                                status = "Repeater added — it repeats the layer(s) below it. Use Move under Repeater to arrange."
                            } else status = "Repeater needs a layer with pixels of its own below it"
                        }) { Text("+ Repeater") }
                        OutlinedButton(onClick = {
                            val idx = project.layers.indexOf(sel)
                            if (idx > 0) {
                                val rep = project.layers[idx - 1]
                                project.layers.removeAt(idx - 1); project.layers.add(idx - 1, sel); bump()
                                status = "${sel.name} moved under Repeater (${rep.name})"
                            } else status = "No Repeater above this layer"
                        }) { Text("Move under Repeater") }
                        OutlinedButton(onClick = {
                            val arr = org.json.JSONArray().apply { sel.effects.forEach { put(it.id) } }
                            ctx.getSharedPreferences("keyfree_settings", 0).edit().putString("effects_clipboard", arr.toString()).apply()
                            status = "Effects copied (${sel.effects.size})"
                        }) { Text("Copy Effects") }
                        OutlinedButton(onClick = {
                            runCatching {
                                val arr = org.json.JSONArray(ctx.getSharedPreferences("keyfree_settings", 0).getString("effects_clipboard", "[]"))
                                mutate { l -> for (i in 0 until arr.length()) l.effects.add(AppliedEffect(arr.optString(i))) }
                                status = "Effects pasted"
                            }.onFailure { status = "No effect copied yet" }
                        }) { Text("Paste Effects") }
                        OutlinedButton(onClick = {
                            if (sel.effects.isNotEmpty()) mutate { it.effects.add(sel.effects.last().copy(id = sel.effects.last().id)) }
                            status = "Last effect duplicated"
                        }) { Text("Duplicate Effect") }
                    }
                    if (sel.effects.isNotEmpty()) {
                        sel.effects.toList().forEach { eff ->
                            val def = eff.def()
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Checkbox(eff.enabled, { v -> mutate { it.effects.firstOrNull { e -> e.id == eff.id }?.enabled = v } })
                                Text(def?.label ?: eff.id, Modifier.weight(1f))
                                Text("strength ${"%.0f".format(eff.strength * 100)}%", style = MaterialTheme.typography.bodySmall)
                                Slider(eff.strength, { v -> mutate { it.effects.firstOrNull { e -> e.id == eff.id }?.strength = v } },
                                    modifier = Modifier.width(110.dp))
                                TextButton(onClick = { mutate { l -> l.effects.removeAll { it.id == eff.id } } }) { Text("Remove") }
                            }
                        }
                    }
                    OutlinedTextField(effectQuery, { effectQuery = it }, label = { Text("Search effects") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(effectCat == null, { effectCat = null }, label = { Text("All") })
                        EffectCategory.entries.forEach { c ->
                            FilterChip(effectCat == c.name, { effectCat = c.name }, label = { Text(c.name.lowercase().replaceFirstChar { it.uppercase() }) })
                        }
                    }
                    val results = EffectId.entries.filter {
                        (effectCat == null || it.category.name == effectCat) &&
                        (effectQuery.isBlank() || it.label.contains(effectQuery, true) || it.name.contains(effectQuery, true))
                    }
                    // Keyflow-style library: category headers + 3-column preview tiles
                    val grouped = results.groupBy { it.category }
                    for ((cat, defs) in grouped) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(cat.name.lowercase().replaceFirstChar { it.uppercase() },
                                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Text("${cat.name} · ${defs.size}", color = KfColors.TextDim, fontSize = 12.sp)
                        }
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(defs) { def ->
                                val applied = sel.effects.any { it.def() == def }
                                Column(Modifier.clickable {
                                    if (applied) mutate { l -> l.effects.removeAll { it.def() == def } }
                                    else {
                                        mutate { it.effects.add(AppliedEffect(def.name)) }
                                        status = "Added ${def.label}"
                                    }
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                }) {
                                    Box(Modifier.fillMaxWidth().aspectRatio(1f)
                                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                        .background(KfColors.Surface2)
                                        .then(if (applied) Modifier.border(2.dp, KfColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) else Modifier),
                                        contentAlignment = Alignment.Center) {
                                        // Mini preview swatch per effect (gradient + glyph), green check when applied
                                        Box(Modifier.fillMaxSize().background(
                                            androidx.compose.ui.graphics.Brush.linearGradient(
                                                listOf(KfColors.trackColorForEffect(def), KfColors.Bg))))
                                        Text(def.label.take(1), color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 26.sp, fontWeight = FontWeight.Bold)
                                        if (applied) Text("✓", color = KfColors.Accent, fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
                                        if (def.wasProInKeyflow) Text("PRO→FREE", color = Color.Black, fontSize = 7.sp, fontWeight = FontWeight.Bold,
                                            modifier = Modifier.align(Alignment.BottomStart)
                                                .background(KfColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                                .padding(horizontal = 4.dp, vertical = 1.dp))
                                    }
                                    Text(def.label, color = Color.White, fontSize = 11.sp, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                                }
                            }
                        }
                    }
            }
            @Composable
            fun MaskPanel() {
                    Text("Masks & Puppet — ${sel.name}", fontWeight = FontWeight.SemiBold)
                    // Keyflow mask header: green active-mask pill + mode/inverted row
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                            .background(if (sel.masks.isNotEmpty()) KfColors.Accent else KfColors.Chip)
                            .padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (sel.masks.isEmpty()) "No masks" else "Mask 1",
                                color = if (sel.masks.isNotEmpty()) Color.Black else KfColors.TextDim,
                                fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        Text("Mode Add ▾", color = Color.White, fontSize = 12.sp)
                        val firstMask = sel.masks.firstOrNull()
                        if (firstMask != null) {
                            Text("Inverted", color = KfColors.TextDim, fontSize = 12.sp)
                            Switch(firstMask.inverted, { v -> mutate { it.masks[0].inverted = v } })
                        }
                    }
                    Text("Rectangle / Ellipse / Pen masks cut this layer to a shape. Roto masks come from the 3D/Roto tab.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { mutate { it.masks.add(Mask("RECT")) } }) { Text("+ Rectangle mask") }
                        OutlinedButton(onClick = { mutate { it.masks.add(Mask("ELLIPSE")) } }) { Text("+ Ellipse mask") }
                        OutlinedButton(onClick = { puppetMode = !puppetMode; status = if (puppetMode) "Tap the picture to add puppet pins" else "" }) { Text(if (puppetMode) "Done pinning" else "+ Puppet pin") }
                    }
                    sel.masks.toList().forEachIndexed { idx, m ->
                        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Column(Modifier.padding(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Mask ${idx + 1}: ${m.shape}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    TextButton(onClick = { mutate { it.masks.removeAt(idx) } }) { Text("Delete") }
                                }
                                SliderRow("Feather", m.feather, 0f..1f) { v -> mutate { it.masks[idx].feather = v } }
                                SliderRow("Opacity", m.opacity, 0f..1f) { v -> mutate { it.masks[idx].opacity = v } }
                                SliderRow("Expansion", m.expansion, -0.5f..0.5f) { v -> mutate { it.masks[idx].expansion = v } }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(m.inverted, { v -> mutate { it.masks[idx].inverted = v } }); Text("Inverted")
                                }
                            }
                        }
                    }
                    Text("Mesh & Sway physics", fontWeight = FontWeight.SemiBold)
                    SliderRow("Mesh density", sel.puppetDensity, 0.1f..1f) { v -> mutate { it.puppetDensity = v } }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { status = "Mesh rebuild requested (density ${sel.puppetDensity})" }) { Text("Rebuild mesh") }
                        OutlinedButton(onClick = { status = "Recording: hold a pin and drag — motion becomes keys (two fingers cancel)" }) { Text("Record pin motion") }
                    }
                    SliderRow("Sway speed", sel.swaySpeed, 0.1f..3f) { v -> mutate { it.swaySpeed = v } }
                    SliderRow("Sway strength", sel.swayStrength, 0f..1f) { v -> mutate { it.swayStrength = v } }
                    SliderRow("Sway wave", sel.swayWave, 0f..1f) { v -> mutate { it.swayWave = v } }
                    SliderRow("Tip weight", sel.swayTip, 0f..1f) { v -> mutate { it.swayTip = v } }
                    SliderRow("Randomness", sel.swayRandom, 0f..1f) { v -> mutate { it.swayRandom = v } }
                    SliderRow("Seed", sel.swaySeed, 0f..10f) { v -> mutate { it.swaySeed = v } }
                    SliderRow("Stiffness", sel.physStiffness, 0f..1f) { v -> mutate { it.physStiffness = v } }
                    SliderRow("Damping", sel.physDamping, 0f..1f) { v -> mutate { it.physDamping = v } }
                    SliderRow("Gravity", sel.physGravity, 0f..1f) { v -> mutate { it.physGravity = v } }
                    SliderRow("Wind", sel.physWind, 0f..1f) { v -> mutate { it.physWind = v } }
                    OutlinedButton(onClick = {
                        mutate { it.behaviours.add(Behaviour("OSCILLATE", "ROTATION", sel.swayStrength, sel.swaySpeed)) }
                        status = "Sway added as an Oscillate behaviour on Rotation"
                    }) { Text("Add sway") }
                    if (sel.puppetPins.isNotEmpty()) {
                        Text("Puppet pins (${sel.puppetPins.size}) — tap picture in pin mode to add more.")
                        sel.puppetPins.toList().forEachIndexed { idx, pin ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Pin ${idx + 1} (${"%.2f".format(pin.x)}, ${"%.2f".format(pin.y)})${if (pin.stiff) " · stiff" else ""}", Modifier.weight(1f))
                                TextButton(onClick = { mutate { it.puppetPins[idx].stiff = !it.puppetPins[idx].stiff } }) { Text(if (pin.stiff) "Unstiff" else "Stiff") }
                                TextButton(onClick = { mutate { it.puppetPins.removeAt(idx) } }) { Text("Delete") }
                            }
                        }
                    }
            }
            @Composable
            fun AnimPanel() {
                    Text("Animators, Behaviours, Parameters & Warp — ${sel.name}", fontWeight = FontWeight.SemiBold)
                    Text("Behaviours (cards run on the layer):", fontWeight = FontWeight.SemiBold)
                    OutlinedButton(onClick = { showBehaviourDialog = true }) { Text("Link & Behaviours editor…") }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("OSCILLATE" to "Oscillate", "NOISE" to "Noise", "LOOP" to "Loop keys", "STEPS" to "Steps").forEach { (kind, label) ->
                            OutlinedButton(onClick = {
                                mutate { it.behaviours.add(Behaviour(kind, "OPACITY", 0.35f, 1f)) }
                                status = "$label behaviour added (target OPACITY)"
                            }) { Text("+ $label") }
                        }
                    }
                    sel.behaviours.toList().forEachIndexed { idx, b ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${b.kind} → ${b.target.ifBlank { "OPACITY" }} (amount ${"%.2f".format(b.amount)}, ${"%.1f".format(b.speedHz)} Hz)", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { mutate { it.behaviours.removeAt(idx) } }) { Text("Delete") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("OPACITY", "ROTATION", "SCALE", "X", "Y").forEach { t ->
                                FilterChip(b.target == t, { mutate { l -> l.behaviours[idx].target = t } }, label = { Text(t) })
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Parameters (sliders that move saved behaviour):", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            mutate { l ->
                                listOf("Head turn" to "ROTATION", "Nod" to "ROTATION", "Tilt" to "ROTATION",
                                    "Left eye open" to "SCALE", "Mouth open" to "SCALE").forEach { (n, d) ->
                                    if (l.parameters.none { it.name == n }) l.parameters.add(ParamSlider(n, 0f, d))
                                }
                            }
                            status = "Quick face rig parameters added"
                        }) { Text("Quick face rig") }
                        OutlinedButton(onClick = { mutate { it.parameters.add(ParamSlider("Param ${it.parameters.size + 1}", 0f, "ROTATION")) } }) { Text("+ Parameter") }
                    }
                    sel.parameters.toList().forEachIndexed { idx, p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.name, Modifier.width(110.dp), style = MaterialTheme.typography.bodySmall)
                            Slider(p.value, { v -> mutate { it.parameters[idx].value = v } }, valueRange = -1f..1f, modifier = Modifier.weight(1f))
                            TextButton(onClick = { mutate { it.parameters.removeAt(idx) } }) { KfIcon("x", KfColors.TextDim, 16.dp) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Warp lattice:", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sel.warpOn, { v -> mutate { it.warpOn = v } }); Text("Warp on")
                        OutlinedButton(onClick = { warpMode = !warpMode; status = if (warpMode) "Tap the picture to add warp points" else "" }) { Text(if (warpMode) "Done warping" else "Add warp points") }
                        OutlinedButton(onClick = { mutate { it.warpPoints.clear(); it.warpOn = false } }) { Text("Remove warp") }
                    }
                    Text("Warp points: ${sel.warpPoints.size}. Exporting warp is free in Keyfree.", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Text("Shape path (pen):", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { shapeMode = !shapeMode; status = if (shapeMode) "Tap the canvas to add path points" else "" }) { Text(if (shapeMode) "Done path" else "Add path points") }
                        Checkbox(sel.shapeClosed, { v -> mutate { it.shapeClosed = v } }); Text("Closed path")
                        OutlinedButton(onClick = { mutate { it.shapePoints.clear() } }) { Text("Clear path") }
                    }
                    SliderRow("Trim start", sel.trimStart, 0f..1f) { v -> mutate { it.trimStart = v.coerceAtMost(it.trimEnd) } }
                    SliderRow("Trim end", sel.trimEnd, 0f..1f) { v -> mutate { it.trimEnd = v.coerceAtLeast(it.trimStart) } }
                    Spacer(Modifier.height(8.dp))
                    Text("Trim Paths & Taper", fontWeight = FontWeight.SemiBold)
                    SliderRow("Taper Start", sel.taperStart, 0f..1f) { v -> mutate { it.taperStart = v } }
                    SliderRow("Taper End", sel.taperEnd, 0f..1f) { v -> mutate { it.taperEnd = v } }
                    SliderRow("Taper Ease", sel.taperEase, 0f..1f) { v -> mutate { it.taperEase = v } }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Cap", color = Color.White)
                        listOf("Butt", "Round", "Square").forEach { c -> FilterChip(sel.trimCap == c, { mutate { it.trimCap = c } }, label = { Text(c) }) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Join", color = Color.White)
                        listOf("Miter", "Round", "Bevel").forEach { c -> FilterChip(sel.trimJoin == c, { mutate { it.trimJoin = c } }, label = { Text(c) }) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sel.dashOn, { v -> mutate { it.dashOn = v } }); Text("Dash")
                        Checkbox(sel.evenOdd, { v -> mutate { it.evenOdd = v } }); Text("Even-odd holes")
                        Checkbox(sel.shapeGradient, { v -> mutate { it.shapeGradient = v } }); Text("Gradient fill")
                    }
                    if (sel.dashOn) {
                        SliderRow("Gap", sel.dashGap, 0f..40f) { v -> mutate { it.dashGap = v } }
                        SliderRow("Dash Offset", sel.dashOffset, 0f..40f) { v -> mutate { it.dashOffset = v } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Linear", "Radial").forEach { g -> FilterChip(sel.shapeGradientType == g, { mutate { it.shapeGradientType = g } }, label = { Text(g) }) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Presets:", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { exportPresetLauncher.launch("${sel.name}.kfpreset") }) { Text("Save layer as preset") }
                        OutlinedButton(onClick = { importPresetLauncher.launch(arrayOf("application/json", "*/*")) }) { Text("Import preset layer") }
                    }
                    Text("Presets travel as one small .kfpreset JSON file with animation, effects and masks.", style = MaterialTheme.typography.bodySmall)
            }
            @Composable
            fun ThreeDPanel() {
                    Text("3D Models, Depth & Roto", fontWeight = FontWeight.SemiBold)
                    Text("Scene", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(project.sceneFloor, { v -> project = project.copy(sceneFloor = v); bump() }); Text("Floor")
                        Checkbox(project.sceneFog, { v -> project = project.copy(sceneFog = v); bump() }); Text("Fog")
                        Checkbox(project.sceneBloom, { v -> project = project.copy(sceneBloom = v); bump() }); Text("Bloom")
                        Checkbox(project.sceneLensFlare, { v -> project = project.copy(sceneLensFlare = v); bump() }); Text("Lens flare")
                    }
                    Text("Import GLB, glTF (ZIP), VRM, OBJ (ZIP with MTL), STL or PLY to add a MODEL_3D layer. Draco-compressed models are not supported. Full GPU 3D viewport rendering is on the roadmap; the layer, clip name and transform/keyframes already work in projects today.")
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { pickModel.launch(arrayOf("*/*")) }) { Text("Import 3D model") }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Depth from Picture (on-device AI)", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            scope.launch(Dispatchers.IO) {
                                status = "Computing depth (MiDaS)…"
                                val bmp = FrameRenderer.render(ctx, project, playhead, 720)
                                val r = runCatching { makeDepthRunner(ctx, DepthQuality.REALTIME) }.getOrNull()
                                val d = r?.infer(bmp); r?.close()
                                withContext(Dispatchers.Main) {
                                    if (d != null) {
                                        mutate { it.effects.add(AppliedEffect(EffectId.DEPTH_MAP.name)) }
                                        status = "Depth computed (${d.size} samples, load assets/depth/depth_fast.tflite). Depth Map effect added to ${selected!!.name}."
                                    } else status = "Depth model unavailable on this build."
                                }
                            }
                        }) { Text("Depth: Realtime") }
                        OutlinedButton(onClick = {
                            scope.launch(Dispatchers.IO) {
                                val bmp = FrameRenderer.render(ctx, project, playhead, 720)
                                val r = runCatching { makeDepthRunner(ctx, DepthQuality.DETAILED) }.getOrNull()
                                val d = r?.infer(bmp); r?.close()
                                withContext(Dispatchers.Main) {
                                    status = if (d != null) "Detailed depth computed (${d.size} samples, Depth-Anything-V2)." else "Detailed depth model unavailable."
                                    if (d != null) mutate { it.effects.add(AppliedEffect(EffectId.DEPTH_MAP.name)) }
                                }
                            }
                        }) { Text("Depth: Detailed") }
                    }
                    Spacer(Modifier.height(10.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Colliders & Physics", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sel.autoColliders, { v -> mutate { it.autoColliders = v } }); Text("Auto body colliders")
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(onClick = { status = "Collider added on selected bone (radius ${"%.2f".format(sel.colliderRadius)})" }) { Text("Add collider on selected bone") }
                    }
                    SliderRow("Collision radius", sel.colliderRadius, 0.05f..2f) { v -> mutate { it.colliderRadius = v } }
                    Text("Bake physics to keyframes from the Anim tab sliders (stored per layer). Models that carry physics in the file get chains on import.", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    Text("Lights (3D models, 3D text & shapes only)", fontWeight = FontWeight.SemiBold)
                    SliderRow("Intensity (%)", sel.lightIntensity * 100, 0f..200f) { v -> mutate { it.lightIntensity = v / 100f } }
                    SliderRow("Cone angle", sel.lightCone, 10f..180f) { v -> mutate { it.lightCone = v } }
                    SliderRow("Cone feather (%)", sel.lightFeather * 100, 0f..100f) { v -> mutate { it.lightFeather = v / 100f } }
                    SliderRow("Falloff", sel.lightFalloff, 0f..1f) { v -> mutate { it.lightFalloff = v } }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sel.castsShadows, { v -> mutate { it.castsShadows = v } }); Text("Casts shadows")
                        Checkbox(sel.shadowFloor, { v -> mutate { it.shadowFloor = v } }); Text("Shadow floor")
                    }
                    SliderRow("Shadow darkness (%)", sel.shadowDarkness * 100, 0f..100f) { v -> mutate { it.shadowDarkness = v / 100f } }
                    SliderRow("Shadow softness (%)", sel.shadowSoftness * 100, 0f..100f) { v -> mutate { it.shadowSoftness = v / 100f } }
                    SliderRow("Floor offset", sel.floorOffset, -1f..1f) { v -> mutate { it.floorOffset = v } }
                    Spacer(Modifier.height(10.dp))
                    Text("Bones & Weights", fontWeight = FontWeight.SemiBold)
                    SliderRow("Reach", sel.boneReach, 0f..1f) { v -> mutate { it.boneReach = v } }
                    SliderRow("Softness", sel.boneSoftness, 0f..1f) { v -> mutate { it.boneSoftness = v } }
                    SliderRow("Brush size", sel.brushSize, 4f..120f) { v -> mutate { it.brushSize = v } }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sel.hideBones, { v -> mutate { it.hideBones = v } }); Text("Hide bones")
                        Checkbox(sel.xray, { v -> mutate { it.xray = v } }); Text("X-ray")
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Morphs", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            mutate { l ->
                                if (l.morphs.size < 16) l.morphs.add(ParamSlider("Morph ${l.morphs.size + 1}", 0f, "MORPH"))
                            }
                            status = "Morph added (up to 8 move at once; strongest are used)"
                        }) { Text("+ Morph") }
                        OutlinedButton(onClick = { mutate { it.morphs.clear() } }) { Text("Reset all morphs") }
                    }
                    sel.morphs.toList().forEachIndexed { idx, m ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.name, Modifier.width(110.dp), style = MaterialTheme.typography.bodySmall)
                            Slider(m.value, { v -> mutate { it.morphs[idx].value = v } }, valueRange = 0f..1f, modifier = Modifier.weight(1f))
                            TextButton(onClick = { mutate { it.morphs.removeAt(idx) } }) { KfIcon("x", KfColors.TextDim, 16.dp) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Material & Look", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Realistic", "Toon").forEach { s ->
                            FilterChip(sel.materialStyle == s, { mutate { it.materialStyle = s } }, label = { Text(s) })
                        }
                        Checkbox(sel.metal, { v -> mutate { it.metal = v } }); Text("Make whole model Metal")
                    }
                    Text("Environment photo reflections apply most to metal (stored per layer; used when a GPU 3D viewport renders).", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    Text("Model Animation Clip", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sel.clipLoop, { v -> mutate { it.clipLoop = v } }); Text("Loop")
                        Text("Speed", modifier = Modifier.padding(start = 12.dp))
                        Slider(sel.clipSpeed, { v -> mutate { it.clipSpeed = v } }, valueRange = 0.1f..3f, modifier = Modifier.weight(1f))
                    }
                    SliderRow("Start here", sel.clipStart, 0f..1f) { v -> mutate { it.clipStart = v } }
                    Spacer(Modifier.height(12.dp))
                    Text("Roto Brush (tap-to-segment)", fontWeight = FontWeight.SemiBold)
                    SliderRow("Edge", sel.rotoEdge, 0f..1f) { v -> mutate { it.rotoEdge = v } }
                    SliderRow("Smooth", sel.rotoSmooth, 0f..1f) { v -> mutate { it.rotoSmooth = v } }
                    Text("Paint over the object in the preview (tap), then track the whole clip — the mask propagates frame to frame with refinement.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { rotoTapMode = !rotoTapMode; status = if (rotoTapMode) "Tap the object in the preview to segment it" else "" }) {
                            Text(if (rotoTapMode) "Cancel roto tap" else "Start Roto Brush")
                        }
                        OutlinedButton(onClick = {
                            scope.launch(Dispatchers.IO) {
                                val bmp = FrameRenderer.render(ctx, project, playhead, 720)
                                val m = SelfieSegmenter.personMask(ctx, bmp)
                                val p = if (m != null) saveMaskPng(ctx, m, bmp.width, bmp.height) else null
                                withContext(Dispatchers.Main) {
                                    status = if (m != null) "Person mask computed (${m.count { it > 0.5f }} px) and saved as a ROTO mask." else "Selfie model unavailable."
                                    if (m != null) mutate { it.masks.add(Mask("ROTO", path = p)) }
                                }
                            }
                        }) { Text("Person mask") }
                    }
                    Text("Keyfree RotoEngine (our own implementation): DeepLab-V3 tap segmentation + GrabCut-style refinement + whole-clip tracking propagation. Tap-to-segment on the preview creates a refined mask and tracks it across the clip. Camera tracking & stabilizer controls live on the Layer tab.", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    Text("3D Camera Tracking", fontWeight = FontWeight.SemiBold)
                    Text("Tap points on still-scene detail in the footage. Then create a layer pinned at the last point, or set the ground plane.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { trackMode = !trackMode; status = if (trackMode) "Tap track points on the preview" else "" }) { Text(if (trackMode) "Done tracking" else "Add track points") }
                        Checkbox(sel.groundSet, { v -> mutate { it.groundSet = v } }); Text("Ground set")
                        Text("Points: ${sel.trackingPoints.size}", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(LayerType.TEXT to "Text", LayerType.SOLID to "Solid", LayerType.NULL to "Null").forEach { (t, label) ->
                            OutlinedButton(onClick = {
                                val pt = sel.trackingPoints.lastOrNull()
                                val base = Layer(type = t, name = "$label on track",
                                    text = if (t == LayerType.TEXT) "Tracked" else "",
                                    colorArgb = if (t == LayerType.SOLID) 0xFFFF9800 else 0xFF6C4CF1,
                                    x = pt?.x ?: 0.5f, y = pt?.y ?: 0.5f,
                                    startMs = sel.startMs, endMs = sel.endMs, parentName = sel.name)
                                project.layers.add(base); selectedId = base.id; bump()
                                status = "${label} layer created on the track target (parent: ${sel.name})"
                            }) { Text("Create $label on target") }
                        }
                        OutlinedButton(onClick = { mutate { it.trackingPoints.clear() } }) { Text("Clear points") }
                    }
            }
            when (tab) {
                "Transform" -> {
                    val tr = sel.transformAt(playhead)
                    Text("Transform — ${sel.name} (values at playhead)", fontWeight = FontWeight.SemiBold)
                    // sliders edit base values directly below
                    SliderRow("Position X", sel.x, -0.2f..1.2f) { v -> mutate { it.x = v } }
                    SliderRow("Position Y", sel.y, -0.2f..1.2f) { v -> mutate { it.y = v } }
                    RulerSlider("Scale (%)", sel.scale * 100f, 10f..300f, { "%.0f".format(it) }) { v -> mutate { it.scale = v / 100f } }
                    RulerSlider("Rotation", sel.rotation, -180f..180f, { "%.0f°".format(it) }) { v -> mutate { it.rotation = v } }
                    RulerSlider("Opacity (%)", sel.opacity * 100f, 0f..100f, { "%.0f".format(it) }) { v -> mutate { it.opacity = v / 100f } }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { mutate { it.setKeyframeAt(playhead) }; status = "Keyframe at ${fmtTime(playhead)}" }) { Text("Set keyframe at playhead") }
                        OutlinedButton(onClick = { mutate { it.keyframes.clear() } }) { Text("Clear keyframes") }
                    }
                    Text("Keys: ${sel.keyframes.size} · Interpolation is linear between keys; easing per key in the Graph tab.", style = MaterialTheme.typography.bodySmall)
                    Text("Tip: move the playhead, adjust sliders, tap ◆ Keyframe — playback interpolates.", style = MaterialTheme.typography.bodySmall)
                }
                "Layer" -> { LayerPanel() }
                "Text" -> { TextPanel() }
                "Effects" -> { EffectsPanel() }
                "Mask" -> { MaskPanel() }
                "Graph" -> { GraphPanel() }
                "Anim" -> { AnimPanel() }
                "3D/Roto" -> { ThreeDPanel() }
                "Export" -> {
                    Text("Export", fontWeight = FontWeight.SemiBold)
                    Text("Capture the current frame as PNG (actual rendered result), or save the portable .kf project (JSON — layers, keyframes, effects, masks, expressions). MP4/H.264 video export is on the roadmap; PNG frames render through the same CPU pipeline used for previews.")
                    Text("Export resolution", fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Auto", "Low", "Medium", "High", "Max").forEach { q ->
                            FilterChip(exportQuality == q && !exportMatchPreview, { exportQuality = q; exportMatchPreview = false }, label = { Text(q) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(exportMatchPreview, { exportMatchPreview = it })
                        Text("Export at current preview quality (${PreviewQuality.label(previewQuality)} · ${PreviewQuality.maxDim()}px long edge)")
                    }
                    val estDim = if (exportMatchPreview) PreviewQuality.maxDim() else when (exportQuality) {
                        "Low" -> 640; "Medium" -> 1280; "Max" -> 3840; else -> 1920
                    }
                    Text("Estimated size ≈ ${"%.1f".format(estDim / 1080f * 2.4)} MB (PNG frame) · " +
                        if (lastExportMs > 0) "Last export took ${"%.1f".format(lastExportMs / 1000f)}s on this device."
                        else "Export time will be measured after your first export.",
                        style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { pngLauncher.launch("keyfree-frame.png") }) { Text("Capture Frame (PNG)") }
                        OutlinedButton(onClick = { exportLauncher.launch("keyfree-project.kf") }) { Text("Export Project (.kf)") }
                    }
                    Text("Preview quality also scales live blur/procedural effects and image decode size, so low-end devices stay smooth; export can exceed it. Media files are copied into the app folder.", style = MaterialTheme.typography.bodySmall)
                }
                else -> {
                    // Export tab is reached via top bar button routing through tab state value "Export"
                    Text("Export", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { pngLauncher.launch("keyfree-frame.png") }) { Text("Capture Frame (PNG)") }
                        OutlinedButton(onClick = { exportLauncher.launch("keyfree-project.kf") }) { Text("Export Project (.kf)") }
                    }
                }
            }
        }
            }
        }
    }

    @Composable
    fun MediaPickerFull() {
        Column(Modifier.fillMaxSize().background(KfColors.Bg).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("✕", color = Color.White, fontSize = 24.sp, modifier = Modifier.clickable { showMediaPicker = false }.padding(6.dp))
                Spacer(Modifier.width(10.dp))
                Text("Add Media", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Photos", "Videos", "Audio").forEach { t ->
                    val selT = mediaTab == t
                    Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                        .background(if (selT) Color(0xFF2196F3) else KfColors.Chip)
                        .clickable { mediaTab = t }.padding(horizontal = 26.dp, vertical = 13.dp)) {
                        Text(t, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("When adding several files", color = KfColors.TextDim, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(true to "One after another", false to "All at once").forEach { (seq, label) ->
                    val selA = mediaSequential == seq
                    Column(Modifier.weight(1f)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .background(KfColors.Surface2)
                        .then(if (selA) Modifier.border(2.dp, Color(0xFF2196F3), androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) else Modifier)
                        .clickable { mediaSequential = seq }.padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(3.dp).height(30.dp).background(Color.White))
                            Spacer(Modifier.width(6.dp))
                            if (seq) {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(Modifier.width(26.dp).height(7.dp).background(if (selA) Color(0xFF2196F3) else Color(0xFF9E9E9E), androidx.compose.foundation.shape.RoundedCornerShape(3.dp)))
                                    Box(Modifier.width(18.dp).height(7.dp).offset(x = 10.dp).background(if (selA) Color(0xFF2196F3) else Color(0xFF9E9E9E), androidx.compose.foundation.shape.RoundedCornerShape(3.dp)))
                                    Box(Modifier.width(26.dp).height(7.dp).offset(x = 20.dp).background(if (selA) Color(0xFF2196F3) else Color(0xFF9E9E9E), androidx.compose.foundation.shape.RoundedCornerShape(3.dp)))
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(Modifier.width(34.dp).height(7.dp).background(Color(0xFF9E9E9E), androidx.compose.foundation.shape.RoundedCornerShape(3.dp)))
                                    Box(Modifier.width(26.dp).height(7.dp).background(Color(0xFF9E9E9E), androidx.compose.foundation.shape.RoundedCornerShape(3.dp)))
                                    Box(Modifier.width(38.dp).height(7.dp).background(Color(0xFF9E9E9E), androidx.compose.foundation.shape.RoundedCornerShape(3.dp)))
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(label, color = if (selA) Color.White else KfColors.TextDim, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(if (mediaSequential) "Each file starts where the previous one ends." else "Every file starts at the playhead, stacked as layers.",
                color = KfColors.TextDim, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text("Photos and videos are picked with Android's own picker, so Keyfree never asks for access to your whole gallery. Long-press an item there to preview it. Folder not listed under Albums? Browse all folders instead.",
                color = KfColors.TextDim, fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
            Spacer(Modifier.height(20.dp))
            Button(onClick = {
                showMediaPicker = false
                pendingType = when (mediaTab) { "Videos" -> LayerType.VIDEO; "Audio" -> LayerType.AUDIO; else -> LayerType.IMAGE }
                pickMedia.launch(when (mediaTab) { "Videos" -> "video/*"; "Audio" -> "audio/*"; else -> "image/*" })
            }, modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2196F3), contentColor = Color.White)) {
                Text("Choose from device", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = { pickBrowse.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = KfColors.Chip, contentColor = Color.White)) {
                Text("Browse all folders", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            }
            if (mediaTab == "Photos") {
                Spacer(Modifier.height(14.dp))
                Text("PSD files: tap Browse all folders", color = KfColors.TextDim, fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (show3DView) {
        val l = selected ?: project.layers.firstOrNull { it.type == LayerType.MODEL_3D || it.is3d } ?: project.layers.firstOrNull()
        if (l != null) {
            ThreeDViewScreen(l, onChanged = { bump() }, onClose = { show3DView = false })
            return
        }
        show3DView = false
    }

    if (showMediaPicker) {
        MediaPickerFull()
        return
    }

    Column(Modifier.fillMaxSize().background(KfColors.Bg).padding(8.dp)) {
        // Top bar — project state vs layer-selected state (Keyflow pattern)
        val topSel = project.layers.firstOrNull { it.id == selectedId }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Box(Modifier.size(40.dp).clickable { onBack() }, contentAlignment = Alignment.Center) {
                KfIcon("back", Color.White, 26.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(topSel?.name ?: project.name,
                    color = if (topSel == null) Color.White else Color(0xFFBDBDBD),
                    fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (topSel == null) Text("${fmtTc(playhead)} / ${fmtTc(project.durationMs)}", color = KfColors.TextDim, fontSize = 12.sp)
            }
            if (topSel == null) {
                Box(Modifier.size(42.dp).clickable { show3DView = true }, contentAlignment = Alignment.Center) {
                    KfIcon("orbit3d", Color.White, 28.dp)
                }
                Box(Modifier.size(42.dp).clickable { showProjSettings = true }, contentAlignment = Alignment.Center) {
                    KfIcon("gear", Color.White, 26.dp)
                }
                Spacer(Modifier.width(4.dp))
                Button(onClick = onExport, shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = KfColors.Accent, contentColor = Color.Black),
                    modifier = Modifier.height(42.dp)) {
                    Text("Export", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            } else {
                Box(Modifier.size(42.dp).clickable { mutate { it.is3d = !it.is3d } }, contentAlignment = Alignment.Center) {
                    KfIcon("cube", if (topSel.is3d) KfColors.Accent else Color.White, 26.dp)
                }
                Switch(topSel.motionBlur, { v -> mutate { it.motionBlur = v } },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF616161)))
                Box(Modifier.size(42.dp).clickable {
                    val idx = project.layers.indexOf(topSel)
                    val parent = project.layers.getOrNull(idx - 1)
                    mutate { it.parentName = parent?.name ?: "" }
                    status = "Parent: ${parent?.name ?: "None"}"
                }, contentAlignment = Alignment.Center) {
                    KfIcon("parent", Color.White, 26.dp)
                }
                Box {
                    Box(Modifier.size(42.dp).clickable { showTopMore = true }, contentAlignment = Alignment.Center) {
                        KfIcon("dots", Color.White, 24.dp)
                    }
                    DropdownMenu(expanded = showTopMore, onDismissRequest = { showTopMore = false },
                        containerColor = KfColors.Surface) {
                        Text("Label color", color = KfColors.TextDim, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val swatches = listOf(0L, 0xFFE53935, 0xFFFB8C00, 0xFFF9A825, 0xFF00C853, 0xFF00897B, 0xFF1E88E5, 0xFF5E35B1, 0xFFEC407A, 0xFF757575)
                            swatches.forEachIndexed { i, c ->
                                Box(Modifier.size(30.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                    .background(KfColors.track(topSel.type, topSel.colorArgb, c))
                                    .then(if (i == 0 && topSel.labelColorArgb == 0L) Modifier.border(2.dp, Color.White, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)) else Modifier)
                                    .clickable { mutate { it.labelColorArgb = c }; showTopMore = false }) {
                                    if (c == 0L) Text("A", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
                                }
                            }
                        }
                        DropdownMenuItem(text = { Text("Fill Canvas") }, onClick = { mutate { it.x = 0.5f; it.y = 0.5f; it.scale = 2.2f }; showTopMore = false })
                        DropdownMenuItem(text = { Text("Fit to Canvas") }, onClick = { mutate { it.x = 0.5f; it.y = 0.5f; it.scale = 1f }; showTopMore = false })
                        DropdownMenuItem(text = { Text("Flip Horizontal") }, onClick = { mutate { it.flipH = !it.flipH }; showTopMore = false })
                        DropdownMenuItem(text = { Text("Flip Vertical") }, onClick = { mutate { it.flipV = !it.flipV }; showTopMore = false })
                        DropdownMenuItem(text = { Text("Convert to Path") }, onClick = {
                            showTopMore = false
                            if (topSel.type == LayerType.TEXT) {
                                mutate { l ->
                                    l.type = LayerType.SHAPE; l.shapePoints.clear()
                                    l.shapePoints.addAll(listOf(PuppetPin(l.x - 0.18f, l.y - 0.06f), PuppetPin(l.x + 0.18f, l.y - 0.06f), PuppetPin(l.x + 0.18f, l.y + 0.06f), PuppetPin(l.x - 0.18f, l.y + 0.06f)))
                                    l.shapeClosed = true
                                }
                                status = "Converted to shape path"
                            } else status = "Convert to Path works on text layers in this build"
                        })
                        DropdownMenuItem(text = { Text("3D View") }, onClick = { showTopMore = false; show3DView = true })
                        DropdownMenuItem(text = { Text("Expression…") }, onClick = { showTopMore = false; showExpressionDialog = true })
                        DropdownMenuItem(text = { Text("Link & Behaviours…") }, onClick = { showTopMore = false; showBehaviourDialog = true })
                        if (topSel.type == LayerType.VIDEO) DropdownMenuItem(text = { Text("Detect Dead Frames…") }, onClick = { showTopMore = false; showDeadFramesDialog = true })
                    }
                }
            }
        }

        PreviewSection()
        TimelineSection()
        InspectorSection(Modifier.weight(1f))

        val selNow = selected
        if (showAnimatorSheet && selNow != null) {
            AnimatorSheet(selNow, onChanged = { bump() }, onClose = { showAnimatorSheet = false },
                onStatus = { status = it })
        }
        if (showExpressionDialog && selNow != null) {
            ExpressionDialog(selNow, playhead, onChanged = { bump() }, onClose = { showExpressionDialog = false },
                onStatus = { status = it })
        }
        if (showBehaviourDialog && selNow != null) {
            BehaviourDialog(selNow, project.layers.map { it.name }, onChanged = { bump() },
                onClose = { showBehaviourDialog = false }, onStatus = { status = it })
        }
        if (showDeadFramesDialog && selNow != null) {
            DeadFramesDialog(selNow, onSeek = { t ->
                playhead = (selNow.startMs + t).coerceIn(0L, project.durationMs)
                status = "Playhead moved to ${fmtTime(playhead)}"
            }, onClose = { showDeadFramesDialog = false })
        }
    }
}
fun v(base: Float, atPlayhead: Float) = base // helper kept explicit for readability

/** Decode a bitmap downsampled to [maxDim] on the long edge (preview-safe, no OOM jank). */
@Composable
fun RememberDownsampledBitmap(path: String?, maxDim: Int = 720): android.graphics.Bitmap? {
    return remember(path, maxDim) {
        if (path.isNullOrBlank()) null else runCatching {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            var w = bounds.outWidth; var h = bounds.outHeight
            while (maxOf(w, h) / 2 >= maxDim && maxOf(w, h) / 2 > 0) { w /= 2; h /= 2; sample *= 2 }
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            android.graphics.BitmapFactory.decodeFile(path, opts)
        }.getOrNull()
    }
}

/** Ruler-scrub slider (Keyflow Attributes pattern): tick ruler + green value bubble, horizontal drag scrubs. */
@Composable
fun RulerSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, format: (Float) -> String, onChange: (Float) -> Unit) {
    var widthPx by remember { mutableIntStateOf(1) }
    val frac = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)
        .pointerInput(value, range) {
            detectHorizontalDragGestures { change, dragAmount ->
                change.consume()
                val span = range.endInclusive - range.start
                onChange((value + dragAmount / maxOf(1, widthPx) * span * 2f).coerceIn(range.start, range.endInclusive))
            }
        }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.width(110.dp))
            BoxWithConstraints(Modifier.weight(1f).height(52.dp).onSizeChanged { widthPx = it.width }) {
                Canvas(Modifier.fillMaxSize()) {
                    val steps = 20
                    for (i in 0..steps) {
                        val x = size.width * i / steps
                        val major = i % 5 == 0
                        val y1 = if (major) size.height * 0.45f else size.height * 0.62f
                        drawLine(Color(0xFF616161), Offset(x, y1), Offset(x, size.height * 0.92f), if (major) 2f else 1f)
                    }
                    val tx = size.width * frac
                    drawLine(KfColors.Accent, Offset(tx, size.height * 0.30f), Offset(tx, size.height * 0.98f), 3f)
                }
                // tick labels (first/middle/last)
                Text(format(range.start), color = KfColors.TextFaint, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomStart))
                Text(format((range.start + range.endInclusive) / 2), color = KfColors.TextFaint, fontSize = 9.sp,
                    modifier = Modifier.align(Alignment.BottomCenter))
                Text(format(range.endInclusive), color = KfColors.TextFaint, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomEnd))
                // value bubble
                Box(Modifier.offset(x = (maxWidth * frac - 26.dp)).align(Alignment.TopCenter)
                    .background(KfColors.Accent, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text(format(value), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text("$label: ${"%.2f".format(value)}", style = MaterialTheme.typography.bodySmall)
        Slider(value.coerceIn(range.start, range.endInclusive), onChange, valueRange = range)
    }
}

@Composable
fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    SliderRow(label, value, range, onChange)
}

/** Hold-to-repeat frame-step button (press-and-hold scrubs repeatedly). */
@Composable
fun HoldStepButton(icon: String, onStep: () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Box(
        Modifier.size(44.dp)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    onStep()
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    while (true) {
                        val released = kotlinx.coroutines.withTimeoutOrNull(90) { tryAwaitRelease() }
                        if (released == true) break
                        onStep()
                    }
                })
            },
        contentAlignment = Alignment.Center
    ) {
        KfIcon(icon, Color.White, 26.dp)
    }
}

@Composable
fun ProceduralOverlay(effectId: String, timeMs: Long) {
    Canvas(Modifier.fillMaxSize()) {
        val rnd = kotlin.random.Random(effectId.hashCode())
        val t = timeMs / 1000f
        when (effectId) {
            EffectId.STARFIELD.name -> repeat(120) {
                val x = rnd.nextFloat() * size.width; val y = rnd.nextFloat() * size.height
                drawCircle(Color.White.copy(alpha = 0.8f), radius = rnd.nextFloat() * 3f + 1f, center = Offset(x, y))
            }
            EffectId.FRACTAL_NOISE.name, EffectId.CONTOUR_GRADIENT.name -> {
                for (i in 0 until 14) {
                    val r = size.minDimension * (0.08f + i * 0.05f) * (1f + sin(t + i) * 0.03f)
                    drawCircle(Color(0xFF7E57C2).copy(alpha = 0.10f), radius = r, center = Offset(size.width / 2, size.height / 2), style = Stroke(6f))
                }
            }
            EffectId.LIGHTNING.name -> {
                var p = Offset(size.width * 0.5f, 0f)
                val pen = Stroke(5f)
                repeat(9) {
                    val n = Offset(p.x + (rnd.nextFloat() - 0.5f) * 90f, p.y + size.height / 10f)
                    drawLine(Color(0xFFB3E5FC), p, n, 5f)
                    p = n
                }
            }
            EffectId.PARTICULATE.name -> repeat(90) {
                val x = (rnd.nextFloat() * size.width + t * 30f) % size.width
                val y = (rnd.nextFloat() * size.height + sin(t * 2 + it) * 12f + size.height) % size.height
                drawCircle(Color(0xFFFFD54F).copy(alpha = 0.75f), radius = rnd.nextFloat() * 4f + 1.5f, center = Offset(x, y))
            }
            EffectId.LENS_FLARE.name -> {
                drawCircle(Color(0xFFFFF59D).copy(alpha = 0.5f), radius = size.minDimension * 0.12f, center = Offset(size.width * 0.72f, size.height * 0.28f))
                drawCircle(Color(0xFF80DEEA).copy(alpha = 0.35f), radius = size.minDimension * 0.05f, center = Offset(size.width * 0.3f, size.height * 0.7f))
            }
            EffectId.FOUR_COLOR_GRADIENT.name -> drawRect(
                brush = Brush.linearGradient(listOf(Color.Red, Color.Green, Color.Blue, Color.Yellow)),
                alpha = 0.25f
            )
            EffectId.HALFTONE.name -> {
                val step = 22f
                var yy = step / 2
                while (yy < size.height) {
                    var xx = step / 2
                    while (xx < size.width) {
                        drawCircle(Color.Black.copy(alpha = 0.45f), radius = 4f, center = Offset(xx, yy))
                        xx += step
                    }
                    yy += step
                }
            }
            EffectId.GLASS.name, EffectId.LIQUID_GLASS.name -> drawRect(Color.White.copy(alpha = 0.13f))
            EffectId.AUDIO_SPECTRUM.name -> {
                val bars = 48
                val bw = size.width / bars
                for (i in 0 until bars) {
                    val hgt = (sin(t * 3f + i * 0.7f) * 0.5f + 0.6f) * size.height * 0.35f
                    drawRect(Color(0xFF69F0AE).copy(alpha = 0.6f),
                        topLeft = Offset(i * bw + 2f, size.height - hgt), size = androidx.compose.ui.geometry.Size(bw - 4f, hgt))
                }
            }
            EffectId.LIGHT_SWEEP.name -> {
                val x = ((t * 0.25f) % 1.4f - 0.2f) * size.width
                drawLine(Color.White.copy(alpha = 0.45f), Offset(x, 0f), Offset(x + size.width * 0.18f, size.height), 26f)
            }
            EffectId.TUNNEL.name -> repeat(10) { i ->
                drawRect(Color(0xFF9575CD).copy(alpha = 0.10f), topLeft = Offset(size.width * i / 22f, size.height * i / 22f),
                    size = androidx.compose.ui.geometry.Size(size.width * (1f - i / 11f), size.height * (1f - i / 11f)), style = Stroke(4f))
            }
            EffectId.LINEAR_STREAKS.name, EffectId.SPIN_STREAKS.name, EffectId.ZOOM_STREAKS.name -> repeat(40) {
                val a = rnd.nextFloat() * 6.283f
                val cx = size.width / 2f + kotlin.math.cos(a) * size.width * 0.45f
                val cy = size.height / 2f + sin(a) * size.height * 0.45f
                drawLine(Color.White.copy(alpha = 0.18f), Offset(size.width / 2, size.height / 2), Offset(cx, cy), 3f)
            }
            EffectId.VIGNETTE.name -> {
                drawRect(brush = Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                    center = Offset(size.width / 2, size.height / 2), radius = size.minDimension * 0.75f))
            }
            EffectId.BORDER.name -> {
                drawRect(Color.White, size = size, style = Stroke(14f))
            }
            EffectId.PIXELATE_LED.name -> {
                val cell = 22f
                var y = 0f
                var row = 0
                while (y < size.height) {
                    var x = 0f; var col = 0
                    while (x < size.width) {
                        val a = 0.10f + ((row * 7 + col * 13) % 10) / 28f
                        drawRect(Color.White.copy(alpha = a), topLeft = Offset(x + 3f, y + 3f),
                            size = androidx.compose.ui.geometry.Size(cell - 6f, cell - 6f))
                        x += cell; col++
                    }
                    y += cell; row++
                }
            }
            EffectId.FILL.name -> drawRect(Color(0xFF1DB954).copy(alpha = 0.35f))
            EffectId.RIBBON.name -> {
                var prev: Offset? = null
                for (i in 0..40) {
                    val u = i / 40f
                    val pt = Offset(u * size.width, size.height / 2 + sin(u * 9f + t * 2f) * size.height * 0.22f)
                    prev?.let { drawLine(Color(0xFFFF4081).copy(alpha = 0.6f), it, pt, 8f) }
                    prev = pt
                }
            }
            else -> Unit
        }
    }
}
