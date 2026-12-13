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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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

@Composable
fun EditorScreen(initial: Project, onBack: () -> Unit, onChanged: (Project) -> Unit) {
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
                        .then(if (isSel) Modifier.border(2.dp, Color(0xFFFFC107)) else Modifier)
                        .clickable { selectedId = layer.id }
                        .graphicsLayer {
                            scaleX = tr[2]; scaleY = tr[2]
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
                                    fontSize = layer.fontSizeSp.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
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
            // Preview quality + guides + zoom (top-end / bottom-end overlays)
            Column(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (q in 0..3) {
                        FilterChip(previewQuality == q, {
                            previewQuality = q; PreviewQuality.level = q
                            ctx.getSharedPreferences("keyfree_settings", 0).edit().putInt("preview_quality", q).apply()
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        }, label = { Text(PreviewQuality.label(q), style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Text("Preview quality affects blur, procedural effects & decode size live.", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
            }
            Row(Modifier.align(Alignment.BottomEnd).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                FilterChip(showGrid, { showGrid = !showGrid }, label = { Text("Grid", style = MaterialTheme.typography.labelSmall) })
                FilterChip(showSafe, { showSafe = !showSafe }, label = { Text("Safe", style = MaterialTheme.typography.labelSmall) })
                FilterChip(snapOn, { snapOn = !snapOn }, label = { Text("Snap", style = MaterialTheme.typography.labelSmall) })
                FilterChip(previewZoom > 1f, { previewZoom = if (previewZoom > 1f) 1f else 1.8f }, label = { Text("Zoom ×${"%.1f".format(previewZoom)}", style = MaterialTheme.typography.labelSmall) })
            }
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
        // Transport + timeline (hold frame-step buttons to scrub repeatedly)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            HoldStepButton("⏮", { playhead = (playhead - 33).coerceAtLeast(0) })
            Spacer(Modifier.width(2.dp))
            Button(onClick = { playing = !playing }) { Text(if (playing) "❚❚ Pause" else "▶ Play") }
            Spacer(Modifier.width(2.dp))
            HoldStepButton("⏭", { playhead = (playhead + 33).coerceAtMost(project.durationMs - 1) })
            Spacer(Modifier.width(4.dp))
            OutlinedButton(onClick = { showMarkerDialog = true }) { Text("⚑ Marker") }
            Spacer(Modifier.width(8.dp))
            Text("${fmtTime(playhead)} / ${fmtTime(project.durationMs)}", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            if (selected != null) {
                OutlinedButton(onClick = {
                    mutate { it.setKeyframeAt(playhead) }
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    status = "Keyframe set at ${fmtTime(playhead)} on ${selected!!.name}"
                }) { Text("◆ Keyframe") }
            }
        }
        Slider(
            value = playhead.toFloat(),
            onValueChange = { playhead = it.toLong().coerceIn(0, project.durationMs - 1) },
            valueRange = 0f..project.durationMs.toFloat().coerceAtLeast(1f)
        )
        if (project.markers.isNotEmpty()) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(18.dp)) {
                for (m in project.markers) {
                    Text(if (m.name.isBlank()) "⚑" else "⚑${m.name}", color = Color(0xFF80DEEA), fontSize = 10.sp,
                        modifier = Modifier.offset(x = (m.timeMs.toFloat() / project.durationMs * maxWidth.value).dp)
                            .clickable { playhead = m.timeMs })
                }
            }
        }
        // Layer timeline rows (topmost first)
        Column(Modifier.fillMaxWidth().heightIn(max = 150.dp).verticalScroll(rememberScrollState())) {
            for (layer in project.layers.reversed()) {
                val isSel = layer.id == selectedId
                Row(Modifier.fillMaxWidth().height(32.dp)
                    .background(if (isSel) Color(0xFF2A2440) else Color.Transparent)
                    .clickable { selectedId = layer.id },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${if (layer.visible) "👁" else "—"} ${layer.name}", fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(96.dp))
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                        val dur = project.durationMs.toFloat()
                        val left = (layer.startMs / dur * maxWidth.value).dp
                        val wdt = ((layer.endMs - layer.startMs) / dur * maxWidth.value).dp.coerceAtLeast(12.dp)
                        Box(Modifier.offset(x = left).width(wdt).fillMaxHeight(0.7f)
                            .background(Color(layer.colorArgb).copy(alpha = 0.75f),
                                androidx.compose.foundation.shape.RoundedCornerShape(4.dp)))
                        if (isSel) for (k in layer.keyframes) {
                            Text("◆", color = Color(0xFFFFC107), fontSize = 10.sp,
                                modifier = Modifier.offset(x = (k.timeMs / dur * maxWidth.value).dp, y = 6.dp)
                                    .clickable { playhead = k.timeMs })
                        }
                    }
                }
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

        // Add-layer row
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { pendingType = LayerType.VIDEO; pickMedia.launch("video/*") }) { Text("+ Video") }
            TextButton(onClick = { pendingType = LayerType.IMAGE; pickMedia.launch("image/*") }) { Text("+ Image") }
            TextButton(onClick = { pendingType = LayerType.AUDIO; pickMedia.launch("audio/*") }) { Text("+ Audio") }
            TextButton(onClick = { addLayer(LayerType.TEXT, null, "Text"); status = "Text layer added — edit it in the Text tab" }) { Text("+ Text") }
            TextButton(onClick = { addLayer(LayerType.SOLID, null, "Solid", color = 0xFF8E24AA) }) { Text("+ Solid") }
            TextButton(onClick = { addLayer(LayerType.SHAPE, null, "Shape", color = 0xFF26A69A) }) { Text("+ Shape") }
            TextButton(onClick = { addLayer(LayerType.NULL, null, "Null") }) { Text("+ Null") }
            TextButton(onClick = { addLayer(LayerType.CAMERA, null, "Camera") }) { Text("+ Camera") }
            TextButton(onClick = { addLayer(LayerType.ADJUSTMENT, null, "Adjustment", color = 0xFF90A4AE) }) { Text("+ Adjustment") }
            TextButton(onClick = { pickModel.launch(arrayOf("*/*")) }) { Text("+ 3D Model") }
            TextButton(onClick = {
                if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.READ_MEDIA_AUDIO)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    showAudioLibrary = true
                } else {
                    audioPermLauncher.launch(android.Manifest.permission.READ_MEDIA_AUDIO)
                }
            }) { Text("+ Audio Library") }
            TextButton(onClick = { pickPsd.launch(arrayOf("*/*")) }) { Text("+ PSD") }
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
        // Inspector tabs
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Transform", "Layer", "Text", "Effects", "Mask", "Graph", "Anim", "3D/Roto").forEach { t ->
                FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t) })
            }
        }
        val sel = selected
        Column(modifier.verticalScroll(rememberScrollState()).padding(top = 6.dp)) {
            if (sel == null) {
                Text("Select a layer to edit it. Add one above to begin.")
                return@Column
            }
            when (tab) {
                "Transform" -> {
                    val tr = sel.transformAt(playhead)
                    Text("Transform — ${sel.name} (values at playhead)", fontWeight = FontWeight.SemiBold)
                    // sliders edit base values directly below
                    SliderRow("Position X", sel.x, -0.2f..1.2f) { v -> mutate { it.x = v } }
                    SliderRow("Position Y", sel.y, -0.2f..1.2f) { v -> mutate { it.y = v } }
                    SliderRow("Scale", sel.scale, 0.1f..3f) { v -> mutate { it.scale = v } }
                    SliderRow("Rotation °", sel.rotation, -180f..180f) { v -> mutate { it.rotation = v } }
                    SliderRow("Opacity", sel.opacity, 0f..1f) { v -> mutate { it.opacity = v } }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { mutate { it.setKeyframeAt(playhead) }; status = "Keyframe at ${fmtTime(playhead)}" }) { Text("Set keyframe at playhead") }
                        OutlinedButton(onClick = { mutate { it.keyframes.clear() } }) { Text("Clear keyframes") }
                    }
                    Text("Keys: ${sel.keyframes.size} · Interpolation is linear between keys; easing per key in the Graph tab.", style = MaterialTheme.typography.bodySmall)
                    Text("Tip: move the playhead, adjust sliders, tap ◆ Keyframe — playback interpolates.", style = MaterialTheme.typography.bodySmall)
                }
                "Layer" -> {
                    var nm by remember(sel.id) { mutableStateOf(sel.name) }
                    OutlinedTextField(nm, { nm = it; mutate { l -> l.name = it } }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Type: ${sel.type}", style = MaterialTheme.typography.bodySmall)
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
                "Text" -> {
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
                }
                "Effects" -> {
                    Text("Effects — ${sel.name} (all free in Keyfree)", fontWeight = FontWeight.SemiBold)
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
                    for (def in results) {
                        val applied = sel.effects.any { it.def() == def }
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(def.label)
                                Text("${def.category}${if (def.wasProInKeyflow) " · was Pro in Keyflow — free here" else ""}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (applied) Text("Added ✓", color = MaterialTheme.colorScheme.primary)
                            else TextButton(onClick = {
                                mutate { it.effects.add(AppliedEffect(def.name)) }
                                status = "Added ${def.label}"
                            }) { Text("Add") }
                        }
                    }
                }
                "Mask" -> {
                    Text("Masks & Puppet — ${sel.name}", fontWeight = FontWeight.SemiBold)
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
                "Graph" -> {
                    Text("Graph Editor — ${sel.name}", fontWeight = FontWeight.SemiBold)
                    Text("Curves of Position X/Y, Scale, Rotation and Opacity over time. Pick an easing for keys at the playhead — playback interpolates with it.")
                    if (sel.keyframes.isEmpty()) Text("No keyframes yet. Set one with ◆ Keyframe in Transform.")
                    Canvas(Modifier.fillMaxWidth().height(190.dp)) {
                        val dur = project.durationMs.toFloat().coerceAtLeast(1f)
                        drawRect(Color(0xFF1B1B24), size = size)
                        for (f in 0..4) drawLine(Color(0xFF333344), Offset(0f, size.height * f / 4), Offset(size.width, size.height * f / 4), 1f)
                        val cols = listOf(Color.Cyan, Color.Magenta, Color.Yellow, Color.Green, Color(0xFFFF9800))
                        if (sel.keyframes.size >= 2) {
                            for (pi in 0..4) {
                                var prev: Offset? = null
                                for (t in 0..40) {
                                    val time = (t / 40f * dur).toLong()
                                    val v = sel.transformAt(time)[pi]
                                    val range = listOf(0f..1f, 0f..1f, 0.1f..3f, -180f..180f, 0f..1f)[pi]
                                    val norm = ((v - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                                    val pt = Offset((time / dur) * size.width, size.height - norm * size.height)
                                    prev?.let { drawLine(cols[pi], it, pt, 2.5f) }
                                    prev = pt
                                }
                            }
                        }
                        for (k in sel.keyframes) {
                            val cx = (k.timeMs / dur) * size.width
                            drawCircle(Color(0xFFFFC107), 9f, Offset(cx, size.height / 2))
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
                "Anim" -> {
                    Text("Animators, Behaviours, Parameters & Warp — ${sel.name}", fontWeight = FontWeight.SemiBold)
                    Text("Behaviours (cards run on the layer):", fontWeight = FontWeight.SemiBold)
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
                            TextButton(onClick = { mutate { it.parameters.removeAt(idx) } }) { Text("✕") }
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
                    Text("Presets:", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { exportPresetLauncher.launch("${sel.name}.kfpreset") }) { Text("Save layer as preset") }
                        OutlinedButton(onClick = { importPresetLauncher.launch(arrayOf("application/json", "*/*")) }) { Text("Import preset layer") }
                    }
                    Text("Presets travel as one small .kfpreset JSON file with animation, effects and masks.", style = MaterialTheme.typography.bodySmall)
                }
                "3D/Roto" -> {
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
                    Text("Roto Brush (tap-to-segment)", fontWeight = FontWeight.SemiBold)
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

    Column(Modifier.fillMaxSize().padding(8.dp)) {
        // Top bar
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text("← Projects") }
            Text(project.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = {
                if (undoStack.isNotEmpty()) {
                    redoStack.add(project.toJson().toString())
                    project = Project.fromJson(org.json.JSONObject(undoStack.removeAt(undoStack.lastIndex)))
                    selectedId = project.layers.firstOrNull()?.id; onChanged(project)
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                }
            }) { Text("↩ Undo") }
            TextButton(onClick = {
                if (redoStack.isNotEmpty()) {
                    undoStack.add(project.toJson().toString())
                    project = Project.fromJson(org.json.JSONObject(redoStack.removeAt(redoStack.lastIndex)))
                    selectedId = project.layers.firstOrNull()?.id; onChanged(project)
                }
            }) { Text("Redo ↪") }
            TextButton(onClick = { tab = "Export" }) { Text("Export") }
        }

        PreviewSection()
        TimelineSection()
        InspectorSection(Modifier.weight(1f))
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
fun HoldStepButton(label: String, onStep: () -> Unit) {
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
        Text(label, style = MaterialTheme.typography.titleMedium)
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
