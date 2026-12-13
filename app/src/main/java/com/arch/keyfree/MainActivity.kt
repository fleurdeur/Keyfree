package com.arch.keyfree

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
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
    override fun attachBaseContext(newBase: Context) {
        val prefs = newBase.getSharedPreferences("keyfree_settings", 0)
        val code = prefs.getString("language", "system")
        val wrapped = if (code.isNullOrBlank() || code == "system") newBase else runCatching {
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(Locale.forLanguageTag(code))
            newBase.createConfigurationContext(config)
        }.getOrDefault(newBase)
        super.attachBaseContext(wrapped)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After an in-app update installs, remove the downloaded APK automatically.
        UpdateChecker.cleanupAfterUpdate(this)
        installCrashHandler()
        setContent {
            KeyfreeTheme {
                Surface(Modifier.fillMaxSize(), color = KfColors.Bg) { KeyfreeApp() }
            }
        }
    }

    /** Save a local crash report; the dialog on next launch offers to send it. */
    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val text = buildString {
                    appendLine("Keyfree crash report")
                    appendLine("Time: " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(java.util.Date()))
                    appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    appendLine("Device: ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    appendLine("Thread: ${thread.name}")
                    appendLine(error.stackTraceToString())
                }
                File(filesDir, "crash.log").writeText(text)
            }
            previous?.uncaughtException(thread, error)
        }
    }
}

private enum class Screen { HOME, EDITOR, SETTINGS, PLUGINS, PROFILE, EXPORT, PRO, LANGUAGE, REPORT }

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
    // Offer to send a crash report saved by the global handler on the previous run.
    var crashText by remember {
        mutableStateOf(File(ctx.filesDir, "crash.log").takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() })
    }
    if (crashText != null) {
        CrashReportDialog(crashText!!, onDismiss = { crashText = null })
    }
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
                onRename = { p, newName ->
                    projects = projects.map {
                        if (it.id == p.id) it.copy(name = newName) else it
                    }.toMutableList()
                    ProjectStore.saveAll(ctx, projects)
                },
                onDuplicate = { p ->
                    val copy = p.copy(id = newId(), name = p.name + " copy")
                    projects = (projects + copy).toMutableList()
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
                        },
                        onExport = { screen = Screen.EXPORT },
                        onOpenSettings = { screen = Screen.SETTINGS }
                    )
                } else screen = Screen.HOME
            }
            Screen.SETTINGS -> SettingsScreen(
                onBack = { screen = Screen.HOME },
                onUiScale = { uiScale = it },
                onPlugins = { screen = Screen.PLUGINS },
                onLanguage = { screen = Screen.LANGUAGE },
                onPro = { screen = Screen.PRO },
                onReport = { screen = Screen.REPORT }
            )
            Screen.EXPORT -> {
                val p = projects.firstOrNull { it.id == currentId }
                if (p != null) ProjectExportScreen(p, onBack = { screen = Screen.EDITOR })
                else screen = Screen.EDITOR
            }
            Screen.PLUGINS -> PluginsScreen(onBack = { screen = Screen.HOME })
            Screen.PROFILE -> ProfileScreen(onBack = { screen = Screen.HOME }, onPro = { screen = Screen.PRO })
            Screen.PRO -> ProScreen(onBack = { screen = Screen.PROFILE })
            Screen.LANGUAGE -> LanguageScreen(
                current = ctx.getSharedPreferences("keyfree_settings", 0).getString("language", "system") ?: "system",
                onPick = { code ->
                    ctx.getSharedPreferences("keyfree_settings", 0).edit().putString("language", code).apply()
                    (ctx as? android.app.Activity)?.recreate()
                },
                onBack = { screen = Screen.SETTINGS }
            )
            Screen.REPORT -> ReportProblemScreen(onBack = { screen = Screen.SETTINGS })
        }
        }
    }
}

/** Full-width green bevel button (dark edge underneath), Keyflow home pattern. */
@Composable
fun BevelButton(label: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(58.dp).offset(y = 4.dp)
            .background(KfColors.AccentDark, androidx.compose.foundation.shape.RoundedCornerShape(24.dp)))
        Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(58.dp),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(containerColor = KfColors.Accent, contentColor = Color.White)) {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.sp)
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    projects: List<Project>,
    onNew: (Project) -> Unit,
    onOpen: (Project) -> Unit,
    onDelete: (Project) -> Unit,
    onImport: (Project) -> Unit,
    onSettings: () -> Unit,
    onPlugins: () -> Unit,
    onProfile: () -> Unit,
    onRename: (Project, String) -> Unit = { _, _ -> },
    onDuplicate: (Project) -> Unit = {}
) {
    val ctx = LocalContext.current
    var showNew by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("Project 1") }
    var aspect by remember { mutableStateOf("16:9") }
    var dialogTab by remember { mutableStateOf("Canvas") }
    var customW by remember { mutableStateOf("16") }
    var customH by remember { mutableStateOf("10") }
    var fps by remember { mutableStateOf(30f) }
    var menuProject by remember { mutableStateOf<Project?>(null) }
    var renameProject by remember { mutableStateOf<Project?>(null) }
    var renameText by remember { mutableStateOf("") }
    var pendingExport by remember { mutableStateOf<Project?>(null) }
    val projectExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        val p = pendingExport
        if (uri != null && p != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(p.toJson().toString().toByteArray()) }
            Toast.makeText(ctx, "Project exported", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(ctx, "Could not export the project file", Toast.LENGTH_LONG).show() }
        pendingExport = null
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val text = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText()
                val p = Project.fromJson(JSONObject(text))
                onImport(p.copy(name = p.name + " (imported)", id = newId()))
            }.onFailure { Toast.makeText(ctx, "Not a Keyfree project file", Toast.LENGTH_LONG).show() }
        }
    }

    Column(Modifier.fillMaxSize().background(KfColors.Bg).padding(horizontal = 24.dp, vertical = 16.dp)) {
        // Soft green glow wash top-right (decorative, behind header)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("KEYFREE", color = KfColors.Accent, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                letterSpacing = 3.sp)
            Spacer(Modifier.weight(1f))
            Row(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                .border(1.dp, Color(0xFF3A3A3E), androidx.compose.foundation.shape.RoundedCornerShape(50))
                .clickable { onProfile() }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("○", color = Color.White, fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                Text("FREE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .border(1.dp, Color(0xFF3A3A3E), androidx.compose.foundation.shape.CircleShape)
                .clickable { onSettings() }, contentAlignment = Alignment.Center) {
                Text("⚙", color = Color.White, fontSize = 20.sp)
            }
        }
        Spacer(Modifier.height(28.dp))
        Text("Your\nworkbench", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 54.sp, lineHeight = 58.sp)
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(KfColors.Divider))
        Spacer(Modifier.height(20.dp))
        if (projects.isEmpty()) {
            Text("No projects yet", color = KfColors.TextDim, fontSize = 15.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(projects) { p ->
                Card(Modifier.fillMaxWidth().combinedClickable(
                        onClick = { onOpen(p) },
                        onLongClick = { menuProject = p }),
                    colors = CardDefaults.cardColors(containerColor = KfColors.Surface),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(54.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                            .background(androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(KfColors.track(p.layers.firstOrNull()?.type ?: LayerType.VIDEO, p.layers.firstOrNull()?.colorArgb ?: 0xFF00ACC1), KfColors.Panel))),
                            contentAlignment = Alignment.Center) {
                            Text(p.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("${p.width}×${p.height} · ${p.fps}fps · ${p.layers.size} layers · ${(p.durationMs / 1000f).let { "%.1fs".format(it) }}",
                                style = MaterialTheme.typography.bodySmall, color = KfColors.TextDim)
                        }
                        TextButton(onClick = { onOpen(p) }) { Text("Open", color = KfColors.Accent) }
                        TextButton(onClick = { onDelete(p) }) { Text("Delete", color = KfColors.TextDim) }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        // Bottom bevel buttons (Keyflow home pattern)
        BevelButton("▭  IMPORT PROJECT FILE") { importLauncher.launch(arrayOf("application/json", "*/*")) }
        Spacer(Modifier.height(12.dp))
        BevelButton("+  NEW PROJECT") { showNew = true }
    }

    if (showNew) {
        val (resW, resH) = when (aspect) {
            "16:9" -> 1920 to 1080
            "9:16" -> 1080 to 1920
            "1:1" -> 1080 to 1080
            "4:5" -> 1080 to 1350
            "4:3" -> 1440 to 1080
            "3:4" -> 1080 to 1440
            "3:2" -> 1620 to 1080
            "21:9" -> 1920 to 823
            "Custom" -> {
                val cw = customW.toIntOrNull() ?: 16; val ch = customH.toIntOrNull() ?: 10
                if (cw >= ch) 1920 to (1920 * ch / cw).coerceAtLeast(16)
                else (1920 * cw / ch).coerceAtLeast(16) to 1920
            }
            else -> 1920 to 1080
        }
        AlertDialog(
            onDismissRequest = { showNew = false },
            containerColor = Color(0xFF111113),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            title = { Text("New Project", color = KfColors.Accent, fontWeight = FontWeight.Bold, fontSize = 24.sp) },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text("Project Name", color = Color(0xFFBDBDBD), fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF3A3A3E), unfocusedBorderColor = Color(0xFF3A3A3E),
                            focusedContainerColor = Color(0xFF17171A), unfocusedContainerColor = Color(0xFF17171A),
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                    Spacer(Modifier.height(14.dp))
                    // Segmented Canvas | Quality & FPS
                    Row(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .background(Color(0xFF17171A)).padding(4.dp)) {
                        listOf("Canvas", "Quality & FPS").forEach { t ->
                            val selTab = dialogTab == t
                            Box(Modifier.weight(1f)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .background(if (selTab) Color(0xFF2A2A2E) else Color.Transparent)
                                .clickable { dialogTab = t }.padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center) {
                                Text(t, color = if (selTab) KfColors.Accent else Color(0xFFBDBDBD),
                                    fontWeight = if (selTab) FontWeight.Bold else FontWeight.Normal, fontSize = 15.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (dialogTab == "Canvas") {
                        Text("Aspect Ratio", color = Color(0xFFBDBDBD), fontSize = 14.sp)
                        Spacer(Modifier.height(10.dp))
                        val ratios = listOf("16:9", "9:16", "1:1", "4:5", "4:3", "3:4", "3:2", "21:9")
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ratios.chunked(4).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    row.forEach { a ->
                                        val selA = aspect == a
                                        val (aw, ah) = a.split(":").map { it.toInt() }
                                        val boxW = (34f * aw / maxOf(aw, ah)).dp.coerceAtLeast(14.dp)
                                        val boxH = (26f * ah / maxOf(aw, ah)).dp.coerceAtLeast(12.dp)
                                        Column(Modifier.weight(1f)
                                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                                            .background(if (selA) Color(0xFF232326) else Color.Transparent)
                                            .clickable { aspect = a }.padding(vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally) {
                                            Box(Modifier.size(boxW, boxH)
                                                .border(if (selA) 1.5.dp else 1.dp,
                                                    if (selA) KfColors.Accent else Color(0xFF616161),
                                                    androidx.compose.foundation.shape.RoundedCornerShape(3.dp)))
                                            Spacer(Modifier.height(6.dp))
                                            Text(a, color = if (selA) KfColors.Accent else Color(0xFFBDBDBD),
                                                fontWeight = if (selA) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                            // Custom row
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                .clickable { aspect = "Custom" }.padding(vertical = 8.dp)) {
                                Box(Modifier.size(36.dp, 24.dp).padding(start = 2.dp)
                                    .border(1.dp, if (aspect == "Custom") KfColors.Accent else Color(0xFF616161),
                                        androidx.compose.foundation.shape.RoundedCornerShape(3.dp)))
                                Spacer(Modifier.width(12.dp))
                                Text("Custom", color = Color.White, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                OutlinedTextField(customW, { customW = it.filter { c -> c.isDigit() }.take(3) },
                                    singleLine = true, modifier = Modifier.width(64.dp),
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color(0xFF3A3A3E), unfocusedBorderColor = Color(0xFF3A3A3E),
                                        focusedContainerColor = Color(0xFF17171A), unfocusedContainerColor = Color(0xFF17171A),
                                        focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                                Text(" : ", color = Color.White)
                                OutlinedTextField(customH, { customH = it.filter { c -> c.isDigit() }.take(3) },
                                    singleLine = true, modifier = Modifier.width(64.dp),
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color(0xFF3A3A3E), unfocusedBorderColor = Color(0xFF3A3A3E),
                                        focusedContainerColor = Color(0xFF17171A), unfocusedContainerColor = Color(0xFF17171A),
                                        focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                            }
                        }
                    } else {
                        Text("Frame Rate: ${fps.toInt()} FPS", color = Color.White)
                        Slider(fps, { fps = it }, valueRange = 12f..60f, steps = 47,
                            colors = SliderDefaults.colors(thumbColor = KfColors.Accent, activeTrackColor = KfColors.Accent))
                        Text("Resolution derives from the aspect ratio on the Canvas tab (long edge 1920).", color = KfColors.TextDim, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .border(1.dp, Color(0xFF333338), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("$resW × $resH", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text("${if (maxOf(resW, resH) >= 3840) "4K" else if (maxOf(resW, resH) >= 1920) "1080p" else "720p"} · ${fps.toInt()} FPS", color = KfColors.TextDim)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onNew(Project.preset(name.ifBlank { "Project 1" }, resW, resH, fps.toInt()))
                    showNew = false
                }, shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = KfColors.Accent, contentColor = Color.Black),
                    modifier = Modifier.width(168.dp).height(52.dp)) { Text("Create Project", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                Button(onClick = { showNew = false }, shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A2A2E), contentColor = Color.White),
                    modifier = Modifier.width(110.dp).height(52.dp)) { Text("Cancel", fontWeight = FontWeight.SemiBold) }
            }
        )
    }

    // Long-press project: rename / duplicate / export file / delete
    menuProject?.let { p ->
        AlertDialog(
            onDismissRequest = { menuProject = null },
            containerColor = Color(0xFF111113),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            title = { Text(p.name, color = KfColors.Accent, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf(
                        "Rename" to {
                            renameProject = p; renameText = p.name; menuProject = null
                        },
                        "Duplicate" to { onDuplicate(p); menuProject = null },
                        "Export project file" to {
                            pendingExport = p; projectExportLauncher.launch(p.name.replace(" ", "_") + ".kf"); menuProject = null
                        },
                        "Delete Project" to { onDelete(p); menuProject = null }
                    ).forEach { (label, action) ->
                        Text(label, color = if (label == "Delete Project") KfColors.Danger else Color.White,
                            modifier = Modifier.fillMaxWidth().clickable { action() }.padding(vertical = 14.dp))
                    }
                    Text("The project and everything in it will be removed from this phone. This cannot be undone.",
                        color = KfColors.TextDim, fontSize = 12.sp)
                    Text("Layers keep their animation in an exported file, but media is copied separately only when it stays in the app folder.",
                        color = KfColors.TextDim, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { menuProject = null }) { Text("Close") } }
        )
    }

    renameProject?.let { p ->
        AlertDialog(
            onDismissRequest = { renameProject = null },
            containerColor = Color(0xFF111113),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            title = { Text("Rename Project", color = KfColors.Accent, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(renameText, { renameText = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Name") })
                    if (projects.any { it.id != p.id && it.name.equals(renameText.trim(), true) })
                        Text("Another project already uses this name", color = Color(0xFFFFB300), fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val nm = renameText.trim()
                    if (nm.isNotBlank()) { onRename(p, nm); renameProject = null }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameProject = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onUiScale: (Float) -> Unit,
    onPlugins: () -> Unit = {},
    onLanguage: () -> Unit = {},
    onPro: () -> Unit = {},
    onReport: () -> Unit = {}
) {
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

    Column(Modifier.fillMaxSize().background(KfColors.Bg).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable { onBack() }.padding(8.dp))
            Text("Settings", color = KfColors.Accent, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(44.dp))
        }
        Spacer(Modifier.height(8.dp))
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
                Text("Keyfree", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
                    Column(Modifier.padding(18.dp)) {
                        Text("Keyfree — all unlocked", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("All Pro effects, Camera and speed ramps are free in Keyfree.", color = KfColors.TextDim, fontSize = 14.sp)
                    }
                }
            }
            item {
                Text("Language", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Card(Modifier.fillMaxWidth().clickable { onLanguage() },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("◎", color = KfColors.TextDim, fontSize = 18.sp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            val label = languages.firstOrNull { it.first == language }?.second ?: "Use phone language"
                            Text(label.substringBefore(" ("), color = Color.White, fontSize = 16.sp)
                            if (language == "system") Text("Use phone language", color = KfColors.TextDim, fontSize = 13.sp)
                        }
                        Text("›", color = KfColors.TextDim, fontSize = 22.sp)
                    }
                }
            }
            item {
                Text("Keyflow Pro", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Card(Modifier.fillMaxWidth().clickable { onPro() },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Pro is active — everything unlocked", color = KfColors.Accent, fontWeight = FontWeight.SemiBold)
                            Text("All Pro effects, Camera and speed ramps are free and export free in Keyfree.",
                                color = KfColors.TextDim, fontSize = 13.sp)
                        }
                        Text("›", color = KfColors.TextDim, fontSize = 22.sp)
                    }
                }
            }
            item {
                Text("Interface size", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        scales.forEach { (label, v) ->
                            val selScale = uiScaleLabel == label
                            Column(Modifier.fillMaxWidth().clickable {
                                uiScaleLabel = label
                                prefs.edit().putString("ui_scale_label", label).putFloat("ui_scale", v).apply()
                                onUiScale(v)
                            }.padding(horizontal = 18.dp, vertical = 11.dp)) {
                                Text(label, color = if (selScale) KfColors.Accent else Color.White,
                                    fontWeight = if (selScale) FontWeight.Bold else FontWeight.Normal, fontSize = 16.sp)
                                if (label == "Automatic") Text("Keeps buttons and panels at this phone's normal size, even when Smallest width (Developer options) or Display size makes everything smaller",
                                    color = KfColors.TextDim, fontSize = 13.sp)
                                if (label == "Follow Android") Text("Use the size from Android's display settings as it is",
                                    color = KfColors.TextDim, fontSize = 13.sp)
                            }
                        }
                        Row(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                            Text("Size in use (vs. Android)", color = KfColors.TextDim, modifier = Modifier.weight(1f))
                            Text("${(prefs.getFloat("ui_scale", 1f) * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            item {
                Text("Plugins", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Card(Modifier.fillMaxWidth().clickable { onPlugins() },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Plugins", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(
                                File(ctx.filesDir, "plugins").listFiles()?.size?.let { if (it == 0) "No plugins installed" else "$it installed" } ?: "No plugins installed",
                                color = KfColors.TextDim, fontSize = 13.sp)
                        }
                        Text("›", color = KfColors.TextDim, fontSize = 22.sp)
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
                val info = "Keyfree ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nModel: ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\nABIs: ${Build.SUPPORTED_ABIS.joinToString()}"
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onReport() }) { Text("Report a problem") }
                    OutlinedButton(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://discord.gg/keyflow")))
                    }) { Text("Join the Discord") }
                }
                val crashFile = File(ctx.filesDir, "crash.log")
                if (crashFile.exists()) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        val text = runCatching { crashFile.readText() }.getOrDefault("")
                        val url = "https://github.com/fleurdeur/Keyfree/issues/new?title=" +
                            Uri.encode("Keyfree crash report") + "&body=" + Uri.encode(text)
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        runCatching { crashFile.delete() }
                    }) { Text("Send last crash report") }
                }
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
fun ExportScreen(project: Project, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var resolution by remember { mutableStateOf("1080p") }
    var fpsSel by remember { mutableStateOf("30 FPS") }
    var bitrate by remember { mutableStateOf("Auto") }
    var status by remember { mutableStateOf("") }
    val encoderMax = remember {
        runCatching {
            val list = android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS)
            var best: Pair<Int, Int>? = null
            for (info in list.codecInfos) {
                if (!info.isEncoder) continue
                val types = info.supportedTypes
                if (!types.any { it.equals("video/avc", true) }) continue
                val caps = info.getCapabilitiesForType("video/avc").videoCapabilities ?: continue
                val sz = caps.supportedWidths.upper to caps.supportedHeights.upper
                val b = best
                if (b == null || (sz.first ?: 0) > b.first) best = (sz.first ?: 0) to (sz.second ?: 0)
            }
            best
        }.getOrNull()
    }
    val dim = when (resolution) { "720p" -> 1280; "4K" -> 3840; else -> 1920 }
    val mbps = when (bitrate) {
        "Low" -> 3.0; "Medium" -> 6.0; "High" -> 15.0; "Max" -> 28.0; "Custom" -> 12.0
        else -> when (resolution) { "720p" -> 5.0; "4K" -> 40.0; else -> 10.0 }
    }
    val estMb = mbps * (project.durationMs / 1000.0) / 8.0
    val outUriState = remember { mutableStateOf<Uri?>(null) }
    var exporting by remember { mutableStateOf(false) }
    val pngLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri: Uri? ->
        if (uri != null) {
            exporting = true
            scope.launch(Dispatchers.IO) {
                val t0 = System.currentTimeMillis()
                runCatching {
                    val bmp = FrameRenderer.render(ctx, project, 0L, dim)
                    ctx.contentResolver.openOutputStream(uri)!!.use { FrameRenderer.savePngTo(bmp, it) }
                }
                val elapsed = System.currentTimeMillis() - t0
                ctx.getSharedPreferences("keyfree_settings", 0).edit().putLong("last_export_ms", elapsed).apply()
                withContext(Dispatchers.Main) {
                    exporting = false
                    status = "Frame saved (${dim}px, ${"%.1f".format(elapsed / 1000f)}s). MP4 video export is on the roadmap."
                    Toast.makeText(ctx, "Exported frame saved", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    @Composable
    fun Pill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
        Box(modifier.height(56.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(if (selected) KfColors.Accent else KfColors.Surface)
            .border(1.dp, if (selected) KfColors.Accent else Color(0xFF333338), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .clickable { onClick() }, contentAlignment = Alignment.Center) {
            Text(label, color = if (selected) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }

    Column(Modifier.fillMaxSize().background(KfColors.Bg).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Box(Modifier.fillMaxWidth()) {
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable { onBack() }.padding(8.dp).align(Alignment.CenterStart))
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Export Project", color = KfColors.Accent, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                Text(project.name, color = KfColors.TextDim, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
        Column(Modifier.weight(1f).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            Text("Video Output Format", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF333338), androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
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
                listOf("720p", "1080p", "4K").forEach { r -> Pill(r, resolution == r, { resolution = r }, Modifier.weight(1f)) }
            }
            if (encoderMax != null) {
                Spacer(Modifier.height(10.dp))
                Text("ⓘ This phone's video encoder supports up to ${encoderMax.first}×${encoderMax.second} — the file will be ${encoderMax.first}×${encoderMax.second}.",
                    color = Color(0xFFFFB300), fontSize = 14.sp, lineHeight = 19.sp)
            }
            Spacer(Modifier.height(20.dp))
            Text("Frame Rate (FPS)", color = KfColors.TextDim, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("24 FPS", "30 FPS", "60 FPS").forEach { f -> Pill(f, fpsSel == f, { fpsSel = f }, Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(20.dp))
            Text("Bitrate", color = KfColors.TextDim, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(listOf("Auto", "Low", "Medium"), listOf("High", "Max", "Custom")).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { b -> Pill(b, bitrate == b, { bitrate = b }, Modifier.weight(1f)) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("The encoder will use ${"%.1f".format(mbps)} Mbps.", color = KfColors.TextDim, fontSize = 14.sp)
            Spacer(Modifier.height(22.dp))
            Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Estimated File Size", color = KfColors.TextDim, fontSize = 14.sp)
                        Text("~${"%.2f".format(estMb)} MB", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                    }
                    Box(Modifier.size(52.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                        .background(KfColors.Chip), contentAlignment = Alignment.Center) {
                        Text("↓", color = KfColors.Accent, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(status, color = KfColors.Accent, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f).height(58.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                .border(1.dp, Color(0xFF3A3A3E), androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                .clickable { onBack() }, contentAlignment = Alignment.Center) {
                Text("Cancel", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            }
            Box(Modifier.weight(1.25f)
                .clickable(enabled = !exporting) { pngLauncher.launch("keyfree-export.png") }) {
                BevelButton(if (exporting) "Exporting…" else "Export Project") { pngLauncher.launch("keyfree-export.png") }
            }
        }
    }
}

@Composable
fun ProfileScreen(onBack: () -> Unit, onPro: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().background(KfColors.Bg).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable { onBack() }.padding(8.dp))
            Text("Profile", color = KfColors.Accent, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(44.dp))
        }
        Spacer(Modifier.height(16.dp))
        Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(76.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .border(2.dp, Color(0xFF3A3A3E), androidx.compose.foundation.shape.CircleShape)
                    .background(KfColors.Chip), contentAlignment = Alignment.Center) {
                    Text("○", color = Color.White, fontSize = 34.sp)
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Free plan", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                            .border(1.dp, Color(0xFF616161), androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)) {
                            Text("FREE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Every effect, camera tool and speed ramp works in the editor — and exports free. No subscription, no ads.",
                        color = KfColors.TextDim, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("Subscription", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
            Column(Modifier.padding(18.dp)) {
                Row {
                    Text("Status", color = KfColors.TextDim, modifier = Modifier.weight(1f))
                    Text("Active — all unlocked", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(18.dp))
                Row {
                    Text("Plan", color = KfColors.TextDim, modifier = Modifier.weight(1f))
                    Text("Free forever", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        BevelButton("ALL FEATURES UNLOCKED") { onPro() }
        Spacer(Modifier.height(10.dp))
        Text("Manage subscription", color = KfColors.TextDim, modifier = Modifier.align(Alignment.CenterHorizontally)
            .clickable { onPro() }.padding(8.dp))
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Included free", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text("No export limits", color = KfColors.TextFaint, fontSize = 13.sp)
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
            Column(Modifier.padding(vertical = 6.dp)) {
                listOf(
                    "3D Camera layers", "Speed ramps", "Video stabilizer",
                    "Warp lattice on layers and groups", "${EffectId.entries.size} effects"
                ).forEach { label ->
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("✓", color = KfColors.Accent, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Spacer(Modifier.width(16.dp))
                        Text(label, color = Color.White, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}
