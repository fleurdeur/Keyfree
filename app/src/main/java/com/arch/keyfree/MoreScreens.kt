package com.arch.keyfree

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Text("‹", color = Color.White, fontSize = 30.sp,
            modifier = Modifier.clickable { onBack() }.padding(8.dp).align(Alignment.CenterStart))
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = KfColors.Accent, fontWeight = FontWeight.Bold, fontSize = 21.sp)
            if (subtitle != null) Text(subtitle, color = KfColors.TextDim, fontSize = 14.sp)
        }
    }
}

/** Keyflow Pro screen, adapted: Keyfree ships every Pro feature unlocked and free. */
@Composable
fun ProScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var plan by remember { mutableStateOf("Yearly") }
    var message by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(KfColors.Bg).padding(horizontal = 20.dp, vertical = 12.dp)) {
        ScreenHeader("Keyflow Pro", "Unlock every effect and tool", onBack)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
                Column(Modifier.padding(20.dp)) {
                    Text("Pro is active", color = KfColors.Accent, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    Text("Thanks for supporting Keyflow. Every Pro effect and feature is unlocked — in Keyfree they are free for everyone, forever.",
                        color = KfColors.TextDim, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("Plans", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            listOf(
                Triple("Weekly", "$2.99", "week"),
                Triple("Monthly", "$7.99", "month"),
                Triple("Yearly", "$39.99", "year")
            ).forEach { (name, price, per) ->
                val selected = plan == name
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { plan = name },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = if (selected) KfColors.Chip else KfColors.Surface)) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                if (name == "Yearly") {
                                    Spacer(Modifier.width(8.dp))
                                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(KfColors.Accent)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)) {
                                        Text("Best value", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Text("Billed every $per · renews automatically", color = KfColors.TextDim, fontSize = 13.sp)
                        }
                        Text(price, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth()) {
                BevelButton("Subscribe") {
                    message = "In Keyfree everything is already unlocked — no subscription is needed. " +
                        "Pro effects, Camera and speed ramps all export free."
                }
            }
            if (message.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(message, color = KfColors.Accent, fontSize = 14.sp)
            }
            TextButton(onClick = {
                message = "Pro restored. Every Pro effect and feature is unlocked."
            }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Restore purchases", color = KfColors.TextDim) }
            Spacer(Modifier.height(16.dp))
            Text("What Pro unlocks", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        "All Pro effects: Glow, Particles, Chroma Key & more — unlocked",
                        "3D Camera layers — unlocked",
                        "Speed ramps — unlocked",
                        "Video stabilizer — unlocked",
                        "Warp lattice on layers and groups — unlocked",
                        "GrabCut roto brush & depth tools — unlocked",
                        "No ads and no export gate — in Keyfree, forever"
                    ).forEach { row ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✓", color = KfColors.Accent, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(10.dp))
                            Text(row, color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Keyflow Pro is the original app's subscription. Keyfree is an independent free rebuild and has no billing; this screen documents what the original offers.",
                color = KfColors.TextDim, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(70.dp))
        }
    }
}

@Composable
fun LanguageScreen(current: String, onPick: (String) -> Unit, onBack: () -> Unit) {
    val languages = listOf(
        "system" to "Use phone language", "en" to "English", "ar" to "العربية (Arabic)",
        "bn" to "বাংলা (Bengali)", "de" to "Deutsch (German)", "es" to "Español (Spanish)",
        "fr" to "Français (French)", "hi" to "हिन्दी (Hindi)", "id" to "Bahasa Indonesia",
        "it" to "Italiano (Italian)", "ja" to "日本語 (Japanese)", "ko" to "한국어 (Korean)",
        "ms" to "Bahasa Melayu", "pt" to "Português (Portuguese)", "ru" to "Русский (Russian)",
        "th" to "ไทย (Thai)", "tr" to "Türkçe (Turkish)", "vi" to "Tiếng Việt (Vietnamese)",
        "zh" to "中文 (Chinese)"
    )
    Column(Modifier.fillMaxSize().background(KfColors.Bg).padding(horizontal = 20.dp, vertical = 12.dp)) {
        ScreenHeader("Language", null, onBack)
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            items(languages.size) { i ->
                val (code, label) = languages[i]
                val selected = current == code
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (selected) KfColors.Chip else KfColors.Surface)
                    .clickable { onPick(code) }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label.substringBefore(" ("), color = if (selected) KfColors.Accent else Color.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = 16.sp)
                        if (code != "system") Text(label, color = KfColors.TextDim, fontSize = 12.sp)
                    }
                    if (selected) Text("✓", color = KfColors.Accent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ReportProblemScreen(prefill: String = "", onBack: () -> Unit) {
    val ctx = LocalContext.current
    var summary by remember { mutableStateOf("") }
    var details by remember { mutableStateOf(prefill) }
    var steps by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val build = "Keyfree ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
        "Model: ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
        "ABIs: ${Build.SUPPORTED_ABIS.joinToString()}"

    Column(Modifier.fillMaxSize().background(KfColors.Bg).padding(horizontal = 20.dp, vertical = 12.dp)) {
        ScreenHeader("Report a problem", null, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("Describe what went wrong. Your build and device details are attached automatically — they are usually what decides whether a bug can be found at all. Nothing from your projects is included.",
                color = KfColors.TextDim, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(14.dp))
            Text("One-line summary", color = KfColors.TextDim, fontSize = 13.sp)
            OutlinedTextField(summary, { summary = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. Text turns invisible after adding Glow") },
                shape = RoundedCornerShape(14.dp))
            Spacer(Modifier.height(12.dp))
            Text("What went wrong", color = KfColors.TextDim, fontSize = 13.sp)
            OutlinedTextField(details, { details = it }, modifier = Modifier.fillMaxWidth().height(130.dp),
                placeholder = { Text("What you expected, and what happened instead") },
                shape = RoundedCornerShape(14.dp))
            Spacer(Modifier.height(12.dp))
            Text("What you did just before (optional)", color = KfColors.TextDim, fontSize = 13.sp)
            OutlinedTextField(steps, { steps = it }, modifier = Modifier.fillMaxWidth().height(100.dp),
                placeholder = { Text("The steps that lead to it, if you can repeat it") },
                shape = RoundedCornerShape(14.dp))
            Spacer(Modifier.height(14.dp))
            Text("Attached automatically", color = Color.White, fontWeight = FontWeight.SemiBold)
            Card(Modifier.fillMaxWidth().padding(top = 6.dp), colors = CardDefaults.cardColors(containerColor = KfColors.Surface),
                shape = RoundedCornerShape(14.dp)) {
                Text(build, Modifier.padding(12.dp), color = KfColors.TextDim, fontSize = 12.sp)
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(status, color = KfColors.Accent, fontSize = 13.sp)
            }
            Spacer(Modifier.height(80.dp))
        }
        BevelButton("Send report") {
            if (summary.isBlank() && details.isBlank()) {
                status = "Add a summary or describe what went wrong first."
                return@BevelButton
            }
            val body = buildString {
                appendLine(details)
                if (steps.isNotBlank()) appendLine("\nSteps:\n$steps")
                appendLine("\n---\n$build")
            }
            val url = "https://github.com/fleurdeur/Keyfree/issues/new?title=" +
                Uri.encode(summary.ifBlank { "Keyfree problem report" }) + "&body=" + Uri.encode(body)
            runCatching {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                status = "Opening GitHub Issues with your report attached…"
            }.onFailure {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("report", body))
                status = "Could not open a browser — the report was copied to the clipboard."
            }
            // Keep a local copy too.
            runCatching {
                val dir = File(ctx.filesDir, "reports").apply { mkdirs() }
                File(dir, "report_${System.currentTimeMillis()}.txt").writeText("$summary\n\n$body")
            }
        }
    }
}

@Composable
fun CrashReportDialog(crashText: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF111113),
        shape = RoundedCornerShape(24.dp),
        title = { Text("The app closed unexpectedly", color = KfColors.Accent, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                Text("A report about what went wrong was saved on this device. Sending it is the only way this bug can be fixed — it contains the error and your device model, nothing from your projects.",
                    color = KfColors.TextDim, fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                Card(colors = CardDefaults.cardColors(containerColor = KfColors.Surface)) {
                    Text(crashText.takeLast(1200), Modifier.padding(10.dp), color = Color(0xFFBDBDBD), fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val build = "Keyfree ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                    "Model: ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
                val body = "$crashText\n\n---\n$build"
                val url = "https://github.com/fleurdeur/Keyfree/issues/new?title=" +
                    Uri.encode("Keyfree crash report") + "&body=" + Uri.encode(body)
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                runCatching { File(ctx.filesDir, "crash.log").delete() }
                onDismiss()
            }) { Text("Send report") }
        },
        dismissButton = {
            TextButton(onClick = {
                runCatching { File(ctx.filesDir, "crash.log").delete() }
                onDismiss()
            }) { Text("Not now") }
        }
    )
}
