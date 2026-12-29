package io.github.juniorsir.vido.engine

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

sealed interface ApkCompatibilityResult {
    data object Compatible : ApkCompatibilityResult
    data object ApkUnreadable : ApkCompatibilityResult
    data class PackageNameMismatch(val expected: String, val actual: String) : ApkCompatibilityResult
    data class VersionDowngrade(val installedCode: Long, val apkCode: Long) : ApkCompatibilityResult
    data object SignatureMismatch : ApkCompatibilityResult
}

object ApkInstallValidator {

    /**
     * Checks whether a downloaded APK can be installed cleanly over the currently installed app
     * so we can explain exact reasons (e.g. signing key mismatch or downgrade) instead of
     * letting Android fail with a generic "App not installed" screen.
     */
    @Suppress("DEPRECATION")
    fun checkCompatibility(context: Context, apkFile: File): ApkCompatibilityResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return ApkCompatibilityResult.ApkUnreadable
        }

        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }

        val archiveInfo: PackageInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            }
        } catch (_: Exception) {
            null
        } ?: return ApkCompatibilityResult.ApkUnreadable

        val installedInfo: PackageInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                pm.getPackageInfo(context.packageName, flags)
            }
        } catch (_: Exception) {
            return ApkCompatibilityResult.Compatible
        }

        val installedCode = versionCodeOf(installedInfo)
        val apkCode = versionCodeOf(archiveInfo)
        val installedSigs = signatureDigestsOf(installedInfo)
        val apkSigs = signatureDigestsOf(archiveInfo)

        return evaluate(
            expectedPackage = context.packageName,
            actualPackage = archiveInfo.packageName,
            installedVersionCode = installedCode,
            apkVersionCode = apkCode,
            installedCertDigests = installedSigs,
            apkCertDigests = apkSigs
        )
    }

    internal fun evaluate(
        expectedPackage: String,
        actualPackage: String?,
        installedVersionCode: Long,
        apkVersionCode: Long,
        installedCertDigests: Set<String>,
        apkCertDigests: Set<String>
    ): ApkCompatibilityResult {
        if (actualPackage.isNullOrBlank()) {
            return ApkCompatibilityResult.ApkUnreadable
        }
        if (actualPackage != expectedPackage) {
            return ApkCompatibilityResult.PackageNameMismatch(expectedPackage, actualPackage)
        }
        if (apkVersionCode < installedVersionCode) {
            return ApkCompatibilityResult.VersionDowngrade(installedVersionCode, apkVersionCode)
        }
        if (installedCertDigests.isNotEmpty() && apkCertDigests.isNotEmpty() &&
            installedCertDigests.intersect(apkCertDigests).isEmpty()
        ) {
            return ApkCompatibilityResult.SignatureMismatch
        }
        return ApkCompatibilityResult.Compatible
    }

    @Suppress("DEPRECATION")
    private fun versionCodeOf(info: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }
    }

    @Suppress("DEPRECATION")
    private fun signatureDigestsOf(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            when {
                signingInfo == null -> null
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
                else -> signingInfo.signingCertificateHistory
            }
        } else {
            info.signatures
        } ?: return emptySet()

        return signatures.mapNotNull { sig ->
            runCatching {
                val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                digest.joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }
}
