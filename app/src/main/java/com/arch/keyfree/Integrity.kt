package com.arch.keyfree

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * Keyfree's own build-integrity check (clean-room equivalent of a signer check).
 * For open-source debug builds the expected fingerprint is empty and the check
 * is informational only. Release builds can bake RELEASE_SIGNER_SHA256 via
 * gradle property `keyfree.releaseSignerSha256` (see app/build.gradle.kts).
 */
object Integrity {
    fun signerSha256Hex(ctx: Context): String? = runCatching {
        val pm = ctx.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(ctx.packageName, flags)
        val sigs: List<android.content.pm.Signature?> = if (Build.VERSION.SDK_INT >= 28) {
            val si = info.signingInfo ?: return null
            val arr = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            arr?.toList() ?: emptyList()
        } else {
            @Suppress("DEPRECATION") (info.signatures?.toList() ?: emptyList())
        }
        val first = sigs.firstOrNull() ?: return null
        val digest = MessageDigest.getInstance("SHA-256").digest(first.toByteArray())
        digest.joinToString("") { "%02X".format(it) }
    }.getOrNull()

    val expectedRelease: String = BuildConfig.RELEASE_SIGNER_SHA256.uppercase()

    fun status(ctx: Context): String {
        val actual = signerSha256Hex(ctx) ?: return "unavailable"
        if (expectedRelease.isBlank()) return "open-build (expected fingerprint not baked; signer=$actual)"
        return if (actual.equals(expectedRelease, ignoreCase = true)) "trusted" else "foreign signer (expected $expectedRelease, got $actual)"
    }
}
