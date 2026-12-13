package com.arch.keyfree

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After an in-app update installs, remove the downloaded APK automatically.
        UpdateChecker.cleanupAfterUpdate(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF6C4CF1))) {
                Surface(Modifier.fillMaxSize()) { KeyfreeApp() }
            }
        }
    }
}

private enum class Screen { HOME, EDITOR, SETTINGS, PLUGINS, PROFILE }

@Composable
fun KeyfreeApp() {
    val ctx = LocalContext.current
    var projects by remember { mutableStateOf(ProjectStore.loadAll(ctx)) }
    var screen by remember { mutableStateOf(Screen.HOME) }
    var currentId by remember { mutableStateOf<String?>(null) }
    var uiScale by remember {
        mutableStateOf(ctx.getSharedPreferences("keyfree_settings", 0).getFloat("ui_scale", 1f))
    }
    val baseDensity = LocalDensity.current
    CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
            baseDensity.density * uiScale, baseDensity.fontScale * uiScale
        )
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = screen,
            transitionSpec = {
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                    androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(220)) { it / 4 } togetherWith
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160))
            },
            label = "screen"
        ) { scr ->
        when (scr) {
            Screen.HOME -> HomeScreen(
                projects = projects,
                onNew = { p ->
                    projects = (projects + p).toMutableList()
                    ProjectStore.saveAll(ctx, projects)
                },
                onOpen = { currentId = it.id; screen = Screen.EDITOR },
                onDelete = { p ->
                    projects = projects.filter { it.id != p.id }.toMutableList()
                    ProjectStore.saveAll(ctx, projects)
                },
                onImport = { p ->
                    projects = (projects + p).toMutableList()
                    ProjectStore.saveAll(ctx, projects)
                },
                onSettings = { screen = Screen.SETTINGS },
                onPlugins = { screen = Screen.PLUGINS },
                onProfile = { screen = Screen.PROFILE }
            )
            Screen.EDITOR -> {
                val p = projects.firstOrNull { it.id == currentId }
                if (p != null) {
                    EditorScreen(
                        initial = p,
                        onBack = { screen = Screen.HOME },
                        onChanged = { updated ->
                            projects = projects.map { if (it.id == updated.id) updated else it }.toMutableList()
                            ProjectStore.saveAll(ctx, projects)
                        }
                    )
                } else screen = Screen.HOME
            }
            Screen.SETTINGS -> SettingsScreen(
                onBack = { screen = Screen.HOME },
                onUiScale = { uiScale = it }
            )
            Screen.PLUGINS -> PluginsScreen(onBack = { screen = Screen.HOME })
            Screen.PROFILE -> ProfileScreen(onBack = { screen = Screen.HOME })
        }
        }
    }
}

/** Button with press-scale micro-animation + haptic tick (small-touch feel). */
@Composable
fun BouncyButton(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium),
        label = "pressScale")
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Button(onClick = {
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        onClick()
    }, interactionSource = interaction, modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }, content = content)
}

@Composable
fun HomeScreen(
    projects: List<Project>,
    onNew: (Project) -> Unit,
    onOpen: (Project) -> Unit,
    onDelete: (Project) -> Unit,
    onImport: (Project) -> Unit,
    onSettings: () -> Unit,
    onPlugins: () -> Unit,
    onProfile: () -> Unit
) {
    val ctx = LocalContext.current
    var showNew by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("Untitled project") }
    var aspect by remember { mutableStateOf("9:16") }
    var fps by remember { mutableStateOf(30f) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val text = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText()
                val p = Project.fromJson(JSONObject(text))
                onImport(p.copy(name = p.name + " (imported)", id = newId()))
            }.onFailure { Toast.makeText(ctx, "Not a Keyfree project file", Toast.LENGTH_LONG).show() }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Keyfree", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            AssistChip(onClick = onProfile, label = { Text("FREE · all unlocked") })
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onPlugins) { Text("Plugins") }
            TextButton(onClick = onSettings) { Text("Settings") }
        }
        Text("Your workbench — every tool and effect is free. No Pro, no ads.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BouncyButton(onClick = { showNew = true }) { Text("New Project") }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }) { Text("Import .kf") }
        }
        Spacer(Modifier.height(12.dp))
        if (projects.isEmpty()) {
            Text("No projects yet. Create one to start editing.")
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(projects) { p ->
                Card(Modifier.fillMaxWidth().clickable { onOpen(p) }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.SemiBold)
                            Text("${p.width}×${p.height} · ${p.fps}fps · ${p.layers.size} layers · ${(p.durationMs / 1000f).let { "%.1fs".format(it) }}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onOpen(p) }) { Text("Open") }
                        TextButton(onClick = { onDelete(p) }) { Text("Delete") }
                    }
                }
            }
        }
    }

    if (showNew) {
        AlertDialog(
            onDismissRequest = { showNew = false },
            title = { Text("New Project") },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, label = { Text("Project Name") }, singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    Text("Aspect Ratio")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("9:16", "16:9", "1:1", "4:5").forEach { a ->
                            FilterChip(selected = aspect == a, onClick = { aspect = a }, label = { Text(a) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Frame Rate: ${fps.toInt()} fps")
                    Slider(fps, { fps = it }, valueRange = 12f..60f, steps = 47)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val (w, h) = when (aspect) {
                        "16:9" -> 1920 to 1080
                        "1:1" -> 1080 to 1080
                        "4:5" -> 1080 to 1350
                        else -> 1080 to 1920
                    }
                    onNew(Project.preset(name.ifBlank { "Untitled" }, w, h, fps.toInt()))
                    showNew = false
                }) { Text("Create Project") }
            },
            dismissButton = { TextButton(onClick = { showNew = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onUiScale: (Float) -> Unit) {
    val ctx = LocalContext.current
    val prefs = ctx.getSharedPreferences("keyfree_settings", 0)
    var language by remember { mutableStateOf(prefs.getString("language", "system") ?: "system") }
    var uiScaleLabel by remember { mutableStateOf(prefs.getString("ui_scale_label", "Follow Android") ?: "Follow Android") }
    var pinchZoom by remember { mutableStateOf(prefs.getBoolean("canvas_pinch_zoom", true)) }
    val languages = listOf(
        "system" to "Use phone language", "en" to "English", "bn" to "বাংলা (Bengali)",
        "ar" to "العربية (Arabic)", "ms" to "Bahasa Melayu", "hi" to "हिन्दी (Hindi)",
        "vi" to "Tiếng Việt", "th" to "ไทย (Thai)", "id" to "Bahasa Indonesia"
    )
    val scales = listOf(
        "Follow Android" to 1f, "Smaller (70%)" to 0.7f, "Small (85%)" to 0.85f,
        "Automatic" to 1f, "Large (115%)" to 1.15f, "Larger (130%)" to 1.3f
    )

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back") }
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        // Check for Updates — topmost settings card (GitHub Releases API)
        var updateStatus by remember { mutableStateOf("Current version: ${UpdateChecker.currentVersion()}") }
        var latest by remember { mutableStateOf<ReleaseInfo?>(null) }
        var checking by remember { mutableStateOf(false) }
        var downloading by remember { mutableStateOf(false) }
        var downloadPct by remember { mutableFloatStateOf(0f) }
        var downloadedApk by remember { mutableStateOf<java.io.File?>(null) }
        val updScope = rememberCoroutineScope()
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Updates", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (checking) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    BouncyButton(onClick = {
                        if (!checking) {
                            checking = true
                            updateStatus = "Checking GitHub for the latest Keyfree release…"
                            updScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                val info = UpdateChecker.fetchLatest()
                                withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    checking = false
                                    when {
                                        info == null -> updateStatus = "Could not reach GitHub. Check your connection and try again."
                                        UpdateChecker.isNewer(info.tag) -> {
                                            latest = info
                                            updateStatus = "Update available: ${info.tag} (${info.name}). Installed: ${UpdateChecker.currentVersion()}"
                                        }
                                        else -> {
                                            latest = null
                                            updateStatus = "You're up to date (${UpdateChecker.currentVersion()} is the latest release)."
                                        }
                                    }
                                }
                            }
                        }
                    }) { Text(if (checking) "Checking…" else "Check for Updates") }
                }
                Spacer(Modifier.height(4.dp))
                Text(updateStatus, style = MaterialTheme.typography.bodySmall)
                val rel = latest
                if (rel != null) {
                    if (rel.body.isNotBlank()) Text(rel.body.take(500), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (downloadedApk == null) {
                            Button(onClick = {
                                if (!UpdateChecker.canInstall(ctx)) {
                                    updateStatus = "Allow 'Install unknown apps' for Keyfree, then tap Download again."
                                    UpdateChecker.openInstallPermissionSettings(ctx)
                                    return@Button
                                }
                                if (!downloading && rel.apkUrl != null) {
                                    downloading = true; downloadPct = 0f
                                    updScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        val f = UpdateChecker.downloadApk(ctx, rel) { p ->
                                            updScope.launch(kotlinx.coroutines.Dispatchers.Main) { downloadPct = p }
                                        }
                                        withContext(kotlinx.coroutines.Dispatchers.Main) {
                                            downloading = false
                                            if (f != null) {
                                                downloadedApk = f
                                                updateStatus = "Downloaded ${rel.tag} (${f.length() / 1024 / 1024} MB). Tap Install to update — the downloaded file deletes itself automatically after updating."
                                            } else updateStatus = "Download failed. Try again, or open the release page."
                                        }
                                    }
                                }
                            }) { Text(if (downloading) "Downloading ${(downloadPct * 100).toInt()}%" else "Download Update") }
                        } else {
                            Button(onClick = {
                                val ok = UpdateChecker.installApk(ctx, downloadedApk!!)
                                if (!ok) updateStatus = "Allow installs for Keyfree in system settings, then tap Install again."
                            }) { Text("Install Update") }
                        }
                        OutlinedButton(onClick = {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rel.htmlUrl)))
                        }) { Text("Release Notes") }
                    }
                    if (downloading) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { downloadPct }, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Text("Language", fontWeight = FontWeight.SemiBold)
                languages.forEach { (code, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(language == code, {
                            language = code
                            prefs.edit().putString("language", code).apply()
                        })
                        Text(label)
                    }
                }
                Text("Additional translations are community-driven via pull requests.", style = MaterialTheme.typography.bodySmall)
            }
            item {
                Text("Interface size", fontWeight = FontWeight.SemiBold)
                scales.forEach { (label, v) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(uiScaleLabel == label, {
                            uiScaleLabel = label
                            prefs.edit().putString("ui_scale_label", label).putFloat("ui_scale", v).apply()
                            onUiScale(v)
                        })
                        Text(label)
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(pinchZoom, {
                        pinchZoom = it
                        prefs.edit().putBoolean("canvas_pinch_zoom", it).apply()
                    })
                    Text("Canvas pinch zoom")
                }
            }
            item {
                Text("Device info", fontWeight = FontWeight.SemiBold)
                val info = "Keyfree 0.1.0\nModel: ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\nABIs: ${Build.SUPPORTED_ABIS.joinToString()}"
                Text(info, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("device info", info))
                    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                }) { Text("Copy device info") }
            }
            item {
                Text("About", fontWeight = FontWeight.SemiBold)
                Text("Keyfree is free and open source (MIT). Every effect and tool is unlocked — no subscription, no rewarded ads. Report crashes: reports stay on your device until you share them.")
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/fleurdeur/Keyfree/issues")))
                }) { Text("Report a problem (GitHub Issues)") }
            }
            item {
                // Advanced — hidden behind 7 taps (like Android's developer options).
                var taps by remember { mutableIntStateOf(0) }
                var advanced by remember { mutableStateOf(prefs.getBoolean("advanced_unlocked", false)) }
                var models by remember { mutableStateOf(ModelImporter.list(ctx)) }
                var importStatus by remember { mutableStateOf("") }
                val advScope = rememberCoroutineScope()
                val advHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                val modelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                    if (uri != null) {
                        advScope.launch(Dispatchers.IO) {
                            val name = runCatching {
                                ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                                    if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
                                }
                            }.getOrNull() ?: "model.tflite"
                            val res = runCatching { ModelImporter.import(ctx, uri, name) }
                            withContext(Dispatchers.Main) {
                                res.onSuccess { m ->
                                    models = ModelImporter.list(ctx)
                                    importStatus = "Imported ${m.name}: ${m.detail} · ${m.sizeBytes / 1024} KB → ${m.compressedBytes / 1024} KB compressed"
                                }.onFailure { importStatus = "Import failed: ${it.message}" }
                            }
                        }
                    }
                }
                Column {
                    TextButton(onClick = {
                        if (advanced) return@TextButton
                        taps++
                        advHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        if (taps >= 7) {
                            advanced = true
                            prefs.edit().putBoolean("advanced_unlocked", true).apply()
                        }
                    }) {
                        Text(if (advanced) "Advanced unlocked ✓" else "Advanced" + if (taps in 1..6) " (${7 - taps} more taps…)" else "")
                    }
                    if (advanced) {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text("Custom Model Importer", fontWeight = FontWeight.SemiBold)
                                Text("Upload .tflite (and .task/.onnx/.pt/.pb) models. Keyfree reads the format, validates .tflite by loading it, compresses it for storage, and indexes its tensor shapes — then you can use any runnable .tflite as your own depth model.", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = { modelLauncher.launch(arrayOf("*/*")) }) { Text("Import Model") }
                                if (importStatus.isNotBlank()) Text(importStatus, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(8.dp))
                                if (models.isEmpty()) Text("No custom models imported yet.", style = MaterialTheme.typography.bodySmall)
                                models.forEach { m ->
                                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        Column(Modifier.padding(10.dp)) {
                                            Text("${m.name} · ${m.kind}", fontWeight = FontWeight.SemiBold)
                                            Text(m.detail, style = MaterialTheme.typography.bodySmall)
                                            Text("${m.sizeBytes / 1024} KB → ${m.compressedBytes / 1024} KB stored · SHA-256 ${m.sha256.take(10)}…", style = MaterialTheme.typography.bodySmall)
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (m.runnable) {
                                                    OutlinedButton(onClick = {
                                                        advScope.launch(Dispatchers.IO) {
                                                            val f = ModelImporter.materialize(ctx, m)
                                                            withContext(Dispatchers.Main) {
                                                                if (f != null) {
                                                                    prefs.edit().putString("custom_depth_path", f.absolutePath).apply()
                                                                    importStatus = "Using ${m.name} as the custom depth model (Editor → 3D/Roto → Depth)."
                                                                } else importStatus = "Could not open stored model."
                                                            }
                                                        }
                                                    }) { Text("Use as Depth Model") }
                                                }
                                                OutlinedButton(onClick = {
                                                    ModelImporter.delete(ctx, m)
                                                    models = ModelImporter.list(ctx)
                                                    importStatus = "Deleted ${m.name}"
                                                }) { Text("Delete") }
                                            }
                                        }
                                    }
                                }
                                if (prefs.getString("custom_depth_path", null) != null) {
                                    OutlinedButton(onClick = {
                                        prefs.edit().remove("custom_depth_path").apply()
                                        importStatus = "Custom depth model cleared — using bundled MiDaS/Depth-Anything again."
                                    }) { Text("Clear custom depth model") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PluginsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var plugins by remember {
        mutableStateOf<List<JSONObject>>(
            File(ctx.filesDir, "plugins").listFiles()?.mapNotNull { f ->
                runCatching { JSONObject(f.readText()) }.getOrNull()
            } ?: emptyList()
        )
    }
    var status by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            var meta: JSONObject? = null
            ctx.contentResolver.openInputStream(uri)!!.use { input ->
                ZipInputStream(input).use { zip ->
                    var e = zip.nextEntry
                    while (e != null) {
                        if (e.name == "plugin.json") {
                            meta = JSONObject(zip.readBytes().decodeToString())
                            break
                        }
                        e = zip.nextEntry
                    }
                }
            }
            val m = meta ?: throw IllegalArgumentException("plugin.json not found in .kfplug pack")
            // Keyfree's own signing scheme: optional "checksum" = SHA-256 hex of the
            // comma-joined effect ids. Verified when present; unsigned packs install
            // with a warning status (everything is free in Keyfree).
            val effArr = m.optJSONArray("effects")
            val effNames = if (effArr != null) (0 until effArr.length()).joinToString(",") { effArr.optString(it) } else ""
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(effNames.toByteArray())
            val actual = digest.joinToString("") { "%02x".format(it) }
            val expected = m.optString("checksum", "")
            val sigNote = when {
                expected.isBlank() -> " (unsigned pack — Keyfree allows it)"
                expected.equals(actual, ignoreCase = true) -> " (checksum verified ✓)"
                else -> " (checksum mismatch — pack contents changed since signing)"
            }
            val dir = File(ctx.filesDir, "plugins").apply { mkdirs() }
            File(dir, "${m.optString("name", "plugin")}.json").writeText(m.toString())
            plugins = (plugins + m)
            status = "Installed ${m.optString("name")}$sigNote"
        }.onFailure { status = "Could not install: ${it.message}" }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back") }
            Text("Plugins", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Text("A plugin is a pack of extra effects — shaders and their controls in one .kfplug file (a ZIP containing plugin.json). Installed plugin effects appear in the effect library under the Plugin category. Everything is free; there are no signed/Pro packs here.")
        Spacer(Modifier.height(12.dp))
        Button(onClick = { launcher.launch(arrayOf("*/*")) }) { Text("Install from file (.kfplug)") }
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
        if (plugins.isEmpty()) Text("No plugins yet.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(plugins) { p ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(p.optString("name", "Plugin"), fontWeight = FontWeight.SemiBold)
                        Text(p.optString("description", ""), style = MaterialTheme.typography.bodySmall)
                        Text("Effects: ${p.optJSONArray("effects")?.let { arr -> (0 until arr.length()).joinToString { arr.optString(it) } } ?: ""}",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back") }
            Text("Profile", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Text("FREE plan — every effect and tool is unlocked in Keyfree, forever. No subscription, no ads, no export limits.")
        Spacer(Modifier.height(12.dp))
        Text("Unlocked in Keyfree:", fontWeight = FontWeight.SemiBold)
        listOf(
            "All effects (${EffectId.entries.size} built-in + plugins)",
            "3D models, camera tracking & stabilizer",
            "Speed ramps, roto brush, depth effects",
            "Unlimited exports (PNG frames + project files)"
        ).forEach { Text("• $it") }
    }
}
