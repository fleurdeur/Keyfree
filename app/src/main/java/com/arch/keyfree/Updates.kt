package com.arch.keyfree

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tag: String,
    val name: String,
    val body: String,
    val htmlUrl: String,
    val apkUrl: String?,
    val apkSize: Long
)

object UpdateChecker {
    const val REPO = "fleurdeur/Keyfree"
    const val LATEST_API = "https://api.github.com/repos/$REPO/releases/latest"

    fun currentVersion(): String = BuildConfig.VERSION_NAME

    fun isNewer(remote: String, local: String = currentVersion()): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").split("-")[0].split(".")
            .map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val r = parts(remote); val l = parts(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val rv = r.getOrElse(i) { 0 }; val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    /** Blocking network call — call from IO dispatcher. Returns null on failure. */
    fun fetchLatest(): ReleaseInfo? = runCatching {
        val conn = (URL(LATEST_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Keyfree-Android")
            connectTimeout = 15000; readTimeout = 20000
        }
        if (conn.responseCode !in 200..299) return null
        val text = conn.inputStream.bufferedReader().readText()
        conn.disconnect()
        val o = JSONObject(text)
        var apkUrl: String? = null; var apkSize = 0L
        o.optJSONArray("assets")?.let { arr ->
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                val n = a.optString("name")
                if (n.endsWith(".apk", true)) {
                    apkUrl = a.optString("browser_download_url").ifBlank { null }
                    apkSize = a.optLong("size", 0)
                    break
                }
            }
        }
        ReleaseInfo(
            tag = o.optString("tag_name"), name = o.optString("name"),
            body = o.optString("body"), htmlUrl = o.optString("html_url"),
            apkUrl = apkUrl, apkSize = apkSize
        )
    }.getOrNull()

    /** Blocking download with progress callbacks (0..1). Returns file or null. */
    fun downloadApk(ctx: Context, info: ReleaseInfo, onProgress: (Float) -> Unit): File? {
        val url = info.apkUrl ?: return null
        return runCatching {
            val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
            val out = File(dir, "keyfree-${info.tag}.apk")
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000; readTimeout = 60000
                setRequestProperty("User-Agent", "Keyfree-Android")
            }
            if (conn.responseCode !in 200..299) return null
            val total = conn.contentLengthLong.coerceAtLeast(1L)
            var done = 0L
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        onProgress(done.toFloat() / total)
                    }
                }
            }
            conn.disconnect()
            out
        }.getOrNull()
    }

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(ctx: Context): Boolean = runCatching {
        val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(settings)
        true
    }.getOrDefault(false)

    /**
     * Delete a downloaded update APK (and marker) left over from a completed install.
     * Called on every app start; the marker is written when the installer launches,
     * so the file disappears automatically on the first launch after updating.
     */
    fun cleanupAfterUpdate(ctx: Context) {
        runCatching {
            val dir = File(ctx.cacheDir, "updates")
            val marker = File(dir, ".pending_delete")
            if (marker.exists()) {
                val target = marker.readText().trim()
                if (target.isNotBlank()) runCatching { File(target).delete() }
                marker.delete()
            }
        }
    }

    /** Open system installer for a downloaded APK (FileProvider + grant).
     *  Writes the pending-delete marker first so the APK is removed automatically
     *  on the next launch after the update completes. */
    fun installApk(ctx: Context, file: File): Boolean {
        runCatching {
            val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
            File(dir, ".pending_delete").writeText(file.absolutePath)
        }
        val uri: Uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(settings)
                false
            } else {
                ctx.startActivity(intent)
                true
            }
        }.getOrDefault(false)
    }
}
