package com.arch.keyfree

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Keyflow-style text animator sheet: multiple animators, selectors, copy/paste, reorder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimatorSheet(
    layer: Layer,
    onChanged: () -> Unit,
    onClose: () -> Unit,
    onStatus: (String) -> Unit
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var clipboard by remember { mutableStateOf<TextAnimator?>(null) }
    var renameIndex by remember { mutableIntStateOf(-1) }
    var renameText by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet,
        containerColor = KfColors.Panel, dragHandle = { BottomSheetDefaults.DragHandle() }) {
        Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Text Animation", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                Text("${layer.textAnimators.size} animator${if (layer.textAnimators.size == 1) "" else "s"}", color = KfColors.TextDim, fontSize = 13.sp)
            }
            Text("Animators run in order. Each drives its properties from the selector you pick.", color = KfColors.TextDim, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val n = layer.textAnimators.size + 1
                    layer.textAnimators.add(TextAnimator("CHAR", "RISE", 0.6f, 60, 500, "Animator $n"))
                    onChanged(); onStatus("Animator $n added")
                }, colors = ButtonDefaults.buttonColors(containerColor = KfColors.Accent, contentColor = Color.Black)) {
                    Text("+ Add Animator")
                }
                OutlinedButton(onClick = {
                    val copy = layer.textAnimators.map { it.copy() }
                    clipboard = copy.firstOrNull()
                    onStatus(if (copy.isEmpty()) "No animation copied" else "Animation copied")
                }) { Text("Copy All") }
                OutlinedButton(onClick = {
                    val c = clipboard
                    if (c == null) onStatus("No animation copied")
                    else {
                        val n = layer.textAnimators.size + 1
                        layer.textAnimators.add(c.copy(name = "Animator $n")); onChanged(); onStatus("Animation pasted")
                    }
                }) { Text("Paste") }
            }
            if (layer.textAnimators.isEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("No animators yet.", color = KfColors.TextDim)
                Text("Add Animator", color = KfColors.Accent, fontWeight = FontWeight.SemiBold)
            }
            layer.textAnimators.toList().forEachIndexed { idx, a ->
                Spacer(Modifier.height(12.dp))
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = KfColors.Surface),
                    shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(a.name.ifBlank { "Animator ${idx + 1}" }, color = Color.White, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f).clickable {
                                    renameIndex = idx; renameText = a.name.ifBlank { "Animator ${idx + 1}" }
                                })
                            TextButton(onClick = {
                                if (idx > 0) {
                                    val prev = layer.textAnimators[idx - 1]
                                    layer.textAnimators[idx - 1] = layer.textAnimators[idx]
                                    layer.textAnimators[idx] = prev; onChanged()
                                }
                            }) { KfIcon("chevU", KfColors.TextDim, 18.dp) }
                            TextButton(onClick = {
                                if (idx < layer.textAnimators.size - 1) {
                                    val next = layer.textAnimators[idx + 1]
                                    layer.textAnimators[idx + 1] = layer.textAnimators[idx]
                                    layer.textAnimators[idx] = next; onChanged()
                                }
                            }) { KfIcon("chevD", KfColors.TextDim, 18.dp) }
                            TextButton(onClick = {
                                layer.textAnimators.add(a.copy(name = "Animator ${layer.textAnimators.size + 1}"))
                                onChanged(); onStatus("Animator duplicated")
                            }) { KfIcon("copy", KfColors.TextDim, 18.dp) }
                            TextButton(onClick = {
                                layer.textAnimators.removeAt(idx); onChanged(); onStatus("Animator deleted")
                            }) { KfIcon("x", KfColors.Danger, 18.dp) }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("CHAR" to "Per Character", "WORD" to "Per Word", "LINE" to "Per Line").forEach { (u, label) ->
                                FilterChip(a.unit == u, { layer.textAnimators[idx].unit = u; onChanged() },
                                    label = { Text(label, fontSize = 11.sp) })
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("RISE", "FADE", "SCALE", "ROTATE").forEach { p ->
                                FilterChip(a.property == p, { layer.textAnimators[idx].property = p; onChanged() },
                                    label = { Text(p.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 11.sp) })
                            }
                        }
                        Text("Strength ${"%.0f".format(a.strength * 100)}%", color = KfColors.TextDim, fontSize = 12.sp)
                        Slider(a.strength, { layer.textAnimators[idx].strength = it; onChanged() }, valueRange = 0f..1f)
                        Text("Delay ${a.delayMs} ms · Duration ${a.durationMs} ms", color = KfColors.TextDim, fontSize = 12.sp)
                        Row {
                            Slider(a.delayMs.toFloat(), { layer.textAnimators[idx].delayMs = it.toLong(); onChanged() },
                                valueRange = 0f..500f, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Slider(a.durationMs.toFloat(), { layer.textAnimators[idx].durationMs = it.toLong(); onChanged() },
                                valueRange = 100f..2000f, modifier = Modifier.weight(1f))
                        }
                        Text("Selector drives every ${a.unit.lowercase()} in order — entrance in one go uses Strength, Delay and the property.",
                            color = KfColors.TextDim, fontSize = 11.sp)
                    }
                }
            }
            if (renameIndex >= 0 && renameIndex < layer.textAnimators.size) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(renameText, { renameText = it }, label = { Text("Animator name") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val nm = renameText.trim()
                        if (nm.isNotBlank()) {
                            if (layer.textAnimators.withIndex().any { it.index != renameIndex && it.value.name.equals(nm, true) })
                                onStatus("Another animator on this layer already has this name")
                            else {
                                layer.textAnimators[renameIndex].name = nm; onChanged(); renameIndex = -1
                            }
                        }
                    }) { Text("Save name") }
                    TextButton(onClick = { renameIndex = -1 }) { Text("Cancel") }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

/** Expression editor: same language as the animation engine (Expr), with live evaluation. */
@Composable
fun ExpressionDialog(
    layer: Layer,
    playheadMs: Long,
    onChanged: () -> Unit,
    onClose: () -> Unit,
    onStatus: (String) -> Unit
) {
    var code by remember { mutableStateOf(layer.expression) }
    var showCode by remember { mutableStateOf(true) }
    val base = layer.transformAt(playheadMs)
    val result = Expr.evaluate(code, mapOf(
        "time" to playheadMs / 1000f, "value" to layer.opacity,
        "opacity" to layer.opacity, "x" to layer.x, "y" to layer.y,
        "scale" to layer.scale, "rotation" to layer.rotation
    ))
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF111113),
        shape = RoundedCornerShape(24.dp),
        title = { Text("Expression", color = KfColors.Accent, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text("Variables: time, value, opacity, x, y, scale, rotation. Functions: sin cos abs min max clamp lerp sqrt floor round. Markers are reachable as marker.key(\"name\").",
                    color = KfColors.TextDim, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(code, { code = it }, modifier = Modifier.fillMaxWidth().height(130.dp),
                    label = { Text("Code editor") }, textStyle = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { code = "value + sin(time * 2) * 20"; showCode = true }) { Text("Wiggle") }
                    OutlinedButton(onClick = { code = "clamp(value, 0, 100)"; showCode = true }) { Text("Clamp") }
                    OutlinedButton(onClick = { code = "lerp(0, 100, time)"; showCode = true }) { Text("Ramp") }
                }
                Spacer(Modifier.height(6.dp))
                Text(if (!showCode) "Code hidden" else if (result != null) "Result at playhead: $result" else "Not valid yet — check names and brackets.",
                    color = if (result != null) KfColors.Accent else Color(0xFFFFB300), fontSize = 13.sp)
                Text("Values at playhead: opacity ${"%.2f".format(base[4])} · x ${"%.2f".format(base[0])} · y ${"%.2f".format(base[1])} · scale ${"%.2f".format(base[2])}",
                    color = KfColors.TextDim, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { showCode = !showCode }) { Text(if (showCode) "Hide code" else "Show code") }
            }
        },
        confirmButton = {
            Button(onClick = {
                layer.expression = code.trim(); onChanged()
                onStatus(if (code.isBlank()) "Expression cleared" else "Expression applied (evaluated each frame)")
                onClose()
            }) { Text(if (code.isBlank()) "Remove" else "Convert to expression") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }
    )
}

/** Behaviours editor: Link / Noise / Oscillate / Loop keyframes / Steps cards. */
@Composable
fun BehaviourDialog(
    layer: Layer,
    layerNames: List<String>,
    onChanged: () -> Unit,
    onClose: () -> Unit,
    onStatus: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF111113),
        shape = RoundedCornerShape(24.dp),
        title = { Text("Link & Behaviours", color = KfColors.Accent, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text("Cards run on this layer, in order. Link copies another layer's value; Noise and Oscillate add motion; Loop repeats the keyframes; Steps snaps to a beat.",
                    color = KfColors.TextDim, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                layer.behaviours.toList().forEachIndexed { idx, b ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        colors = CardDefaults.cardColors(containerColor = KfColors.Surface),
                        shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(b.kind, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                TextButton(onClick = { layer.behaviours.removeAt(idx); onChanged() }) {
                                    Text("Delete", color = KfColors.Danger, fontSize = 12.sp)
                                }
                            }
                            Text("Target", color = KfColors.TextDim, fontSize = 11.sp)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("OPACITY", "X", "Y", "SCALE", "ROTATION").forEach { t ->
                                    FilterChip(b.target == t, { layer.behaviours[idx].target = t; onChanged() },
                                        label = { Text(t.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 10.sp) })
                                }
                            }
                            if (b.kind == "LINK") {
                                Text("Source layer", color = KfColors.TextDim, fontSize = 11.sp)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    layerNames.filter { it != layer.name }.forEach { nm ->
                                        FilterChip(b.sourceLayer == nm, { layer.behaviours[idx].sourceLayer = nm; onChanged() },
                                            label = { Text(nm.take(14), fontSize = 10.sp) })
                                    }
                                }
                            } else {
                                Text("Amount ${"%.2f".format(b.amount)} · Speed ${"%.2f".format(b.speedHz)} Hz", color = KfColors.TextDim, fontSize = 11.sp)
                                Slider(b.amount, { layer.behaviours[idx].amount = it; onChanged() }, valueRange = 0f..1f)
                                Slider(b.speedHz, { layer.behaviours[idx].speedHz = it; onChanged() }, valueRange = 0.1f..8f)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Add a card", color = Color.White, fontWeight = FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("LINK", "NOISE", "OSCILLATE", "LOOP", "STEPS").forEach { k ->
                        OutlinedButton(onClick = {
                            layer.behaviours.add(Behaviour(k, "OPACITY", 0.3f, 1f,
                                if (k == "LINK") layerNames.firstOrNull { it != layer.name } ?: "" else ""))
                            onChanged(); onStatus("$k behaviour added")
                        }) { Text(k.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 11.sp) }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onClose) { Text("Done") } }
    )
}

/** Dead-frame detection over the source video. */
@Composable
fun DeadFramesDialog(
    layer: Layer,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var sensitivity by remember { mutableStateOf("NORMAL") }
    var scanning by remember { mutableStateOf(false) }
    var hits by remember { mutableStateOf<List<Long>>(emptyList()) }
    var scanned by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF111113),
        shape = RoundedCornerShape(24.dp),
        title = { Text("Detect Dead Frames", color = KfColors.Accent, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text("Scan the full source video for repeated/frozen frames. Source times are shown below. Intentional stills can also be flagged; timing stays unchanged.",
                    color = KfColors.TextDim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Strict", "NORMAL", "Sensitive").forEach { s ->
                        FilterChip(sensitivity == s, { sensitivity = s }, label = { Text(s, fontSize = 11.sp) })
                    }
                }
                Button(onClick = {
                    val path = layer.uri ?: return@Button
                    scanning = true; status = "Scanning…"; hits = emptyList()
                    DeadFrames.scan(ctx, path, sensitivity) { r ->
                        scanning = false; hits = r.repeatedTimesMs; scanned = r.scanned
                        status = if (r.scanned == 0) "Could not scan source frames. The file or decoder may be unavailable."
                        else "${r.repeatedTimesMs.size} repeated moments in ${r.scanned} sampled frames"
                    }
                }, enabled = !scanning) { Text(if (scanning) "Scanning…" else "Scan source") }
                Text(status, color = KfColors.TextDim, fontSize = 12.sp)
                hits.take(60).forEach { t ->
                    Text("Frame at ${fmtTime(t)}", color = KfColors.Accent, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().clickable { onSeek(t); onClose() }.padding(vertical = 4.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}

/** Full-screen 3D View: view selector, camera/DOF controls, perspective stage. */
@Composable
fun ThreeDViewScreen(layer: Layer, onChanged: () -> Unit, onClose: () -> Unit) {
    var view by remember { mutableStateOf("Active Camera") }
    Column(Modifier.fillMaxSize().background(KfColors.Bg).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable { onClose() }.padding(8.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("3D View", color = KfColors.Accent, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text(layer.name + if (layer.is3d) "" else " · 3D switch is off", color = KfColors.TextDim, fontSize = 12.sp)
            }
            Spacer(Modifier.width(44.dp))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Active Camera", "Custom View", "Top", "Left", "Deselect").forEach { v ->
                FilterChip(view == v, { view = v }, label = { Text(v, fontSize = 11.sp) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0A0A0C))) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                val cx = w / 2f; val horizon = h * 0.42f
                val grid = Color(0xFF1DB954).copy(alpha = 0.28f)
                // perspective floor
                for (i in -6..6) {
                    val x = cx + i * (w / 12f)
                    drawLine(grid, Offset(cx, horizon), Offset(x, h), strokeWidth = 1.2f)
                }
                var y = horizon
                var step = 6f
                while (y < h) {
                    drawLine(grid, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                    y += step; step *= 1.35f
                }
                // horizon + axes
                drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, horizon), Offset(w, horizon), strokeWidth = 1.5f)
                drawLine(Color(0xFFE53935), Offset(cx, horizon - 34f), Offset(cx, horizon + 34f), strokeWidth = 2f)
                drawLine(Color(0xFF43A047), Offset(cx - 34f, horizon), Offset(cx + 34f, horizon), strokeWidth = 2f)
                // model stand-in
                drawCircle(KfColors.Accent.copy(alpha = 0.5f), radius = 26f, center = Offset(cx, horizon - 30f))
                drawCircle(Color.White.copy(alpha = 0.7f), radius = 3f, center = Offset(cx, horizon - 30f))
            }
            Text(view, color = KfColors.TextDim, fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
            if (view == "Custom View") {
                Text("not the render", color = Color(0xFFFFB300), fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp))
            }
        }
        Text("Adjust Custom View", color = Color.White, fontWeight = FontWeight.SemiBold)
        Text("Rotate horizontal / Rotate vertical / Distance are interactive in the stage (drag), and stored with this view.",
            color = KfColors.TextDim, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { layer.cameraFocus = 0.5f; onChanged() }) { Text("Focus on Layer") }
            OutlinedButton(onClick = { layer.cameraAperture = 0.3f; layer.cameraFocus = 0.5f; onChanged() }) { Text("Reset camera") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("Angle of View (${"%.0f".format(layer.angleOfView)}°)", color = KfColors.TextDim, fontSize = 12.sp)
            Slider(layer.angleOfView, { layer.angleOfView = it; onChanged() }, valueRange = 10f..120f)
            Text("Focus Distance (${"%.2f".format(layer.cameraFocus)})", color = KfColors.TextDim, fontSize = 12.sp)
            Slider(layer.cameraFocus, { layer.cameraFocus = it; onChanged() }, valueRange = 0f..1f)
            Text("Aperture (${"%.2f".format(layer.cameraAperture)})", color = KfColors.TextDim, fontSize = 12.sp)
            Slider(layer.cameraAperture, { layer.cameraAperture = it; onChanged() }, valueRange = 0f..1f)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(layer.dofEnabled, { layer.dofEnabled = it; onChanged() }); Text("Depth of Field")
            }
            Text("Depth of Field only blurs 3D layers", color = KfColors.TextDim, fontSize = 11.sp)
            Text("Iris Shape", color = KfColors.TextDim, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Circle", "Hexagon", "Triangle").forEach { s ->
                    FilterChip(layer.irisShape == s, { layer.irisShape = s; onChanged() }, label = { Text(s, fontSize = 11.sp) })
                }
            }
            Text("Iris Rotation (${"%.0f".format(layer.irisRotation)}°)", color = KfColors.TextDim, fontSize = 12.sp)
            Slider(layer.irisRotation, { layer.irisRotation = it; onChanged() }, valueRange = 0f..360f)
            Text("Highlight Boost (%) ${"%.0f".format(layer.highlightBoost * 100)}", color = KfColors.TextDim, fontSize = 12.sp)
            Slider(layer.highlightBoost, { layer.highlightBoost = it; onChanged() }, valueRange = 0f..1f)
            Text("Highlight Threshold (%) ${"%.0f".format(layer.highlightThreshold * 100)}", color = KfColors.TextDim, fontSize = 12.sp)
            Slider(layer.highlightThreshold, { layer.highlightThreshold = it; onChanged() }, valueRange = 0f..1f)
            Text("Turn on a layer's 3D switch to see it through the camera. Photos, video and 2D layers are not lit.",
                color = KfColors.TextDim, fontSize = 11.sp)
            Spacer(Modifier.height(20.dp))
        }
    }
}
