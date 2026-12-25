package io.github.juniorsir.vido.engine

import android.content.Context
import io.github.juniorsir.vido.core.model.EngineComponentStatus
import io.github.juniorsir.vido.core.model.RuntimeHealth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

data class EjsPackageStatus(
    val version: String? = null,
    val hasSolverCore: Boolean = false,
    val hasSolverLib: Boolean = false
) {
    val isComplete: Boolean get() = hasSolverCore && hasSolverLib
}

@Singleton
class JavaScriptRuntimeManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val diagnostics: EngineDiagnosticsManager
) {
    private val nativeDir: File?
        get() = context.applicationInfo.nativeLibraryDir?.takeIf { it.isNotBlank() }?.let { File(it) }

    private val ytDlpArchive: File
        get() = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")

    fun resolveQuickJsBinary(): File? {
        val dir = nativeDir ?: return null
        val candidates = listOf(
            File(dir, "libqjs.so"),
            File(dir, "libquickjs.so")
        )
        return candidates.firstOrNull { it.exists() }
    }

    private data class CachedEjsStatus(
        val length: Long,
        val lastModified: Long,
        val status: EjsPackageStatus
    )

    @Volatile private var cachedEjs: CachedEjsStatus? = null

    fun inspectBundledEjs(): EjsPackageStatus {
        val archive = ytDlpArchive
        if (!archive.exists() || !archive.isFile) {
            cachedEjs = null
            return EjsPackageStatus()
        }
        val len = archive.length()
        val mtime = archive.lastModified()
        cachedEjs?.let { cached ->
            if (cached.length == len && cached.lastModified == mtime) {
                return cached.status
            }
        }
        val parsed = runCatching {
            ZipFile(archive).use { zip ->
                val hasCore = zip.getEntry("yt_dlp_ejs/yt/solver/core.min.js") != null
                val hasLib = zip.getEntry("yt_dlp_ejs/yt/solver/lib.min.js") != null
                val versionEntry = zip.getEntry("yt_dlp_ejs/_version.py")
                val versionText = versionEntry?.let { entry ->
                    zip.getInputStream(entry).bufferedReader().use { it.readText() }
                }
                val parsedVersion = versionText?.let { parseEjsVersion(it) }
                EjsPackageStatus(
                    version = parsedVersion,
                    hasSolverCore = hasCore,
                    hasSolverLib = hasLib
                )
            }
        }.getOrDefault(EjsPackageStatus())
        cachedEjs = CachedEjsStatus(len, mtime, parsed)
        return parsed
    }

    fun standbyStatus(): EngineComponentStatus {
        val qjs = resolveQuickJsBinary()
        val ejs = inspectBundledEjs()
        val detail = if (qjs != null) {
            if (ejs.isComplete) "QuickJS binary ready · yt-dlp-ejs ${ejs.version ?: "bundled"}"
            else "QuickJS binary ready · EJS solver unpacks with yt-dlp"
        } else {
            "libqjs.so not found in nativeLibraryDir."
        }
        return EngineComponentStatus(
            name = "QuickJS Runtime",
            version = if (qjs != null) "QuickJS (${qjs.length() / 1024} KB)" else null,
            resolvedPath = qjs?.absolutePath ?: nativeDir?.absolutePath,
            health = if (qjs != null) RuntimeHealth.READY else RuntimeHealth.WARNING,
            detail = detail
        )
    }

    suspend fun verify(): EngineComponentStatus = withContext(Dispatchers.IO) {
        val qjs = resolveQuickJsBinary()
        val ejs = inspectBundledEjs()
        val ejsSummary = when {
            ejs.isComplete && !ejs.version.isNullOrBlank() -> "yt-dlp-ejs ${ejs.version} (core+lib)"
            ejs.isComplete -> "yt-dlp-ejs bundled (core+lib)"
            else -> "yt-dlp-ejs missing from active yt-dlp archive"
        }

        if (qjs == null) {
            diagnostics.log("QuickJS", "WARN", "libqjs.so not found in ${nativeDir?.absolutePath ?: "null"} · $ejsSummary")
            return@withContext EngineComponentStatus(
                name = "QuickJS Runtime",
                version = null,
                resolvedPath = nativeDir?.absolutePath,
                health = RuntimeHealth.WARNING,
                detail = "QuickJS executable not located. $ejsSummary"
            )
        }

        val probe = runScriptProbe(qjs)
        val probeOutput = (probe.stdout + "\n" + probe.stderr).trim()
        val qjsFunctional = probe.exitCode == 0 && probeOutput.contains("VIDO_QJS_OK")
        val reportedVersion = runHelpVersionProbe(qjs) ?: "QuickJS (${qjs.length() / 1024} KB)"
        val combinedVersion = if (!ejs.version.isNullOrBlank()) {
            "$reportedVersion · ejs ${ejs.version}"
        } else {
            reportedVersion
        }

        val health = when {
            qjsFunctional && ejs.isComplete -> RuntimeHealth.READY
            qjsFunctional || ejs.isComplete -> RuntimeHealth.WARNING
            else -> RuntimeHealth.FAILED
        }

        val detail = if (qjsFunctional) {
            "QuickJS --script execution verified · $ejsSummary"
        } else {
            "QuickJS --script probe exit=${probe.exitCode}: ${probeOutput.take(160).ifBlank { "no output" }} · $ejsSummary"
        }

        diagnostics.log("QuickJS", if (health == RuntimeHealth.READY) "INFO" else "WARN", "$combinedVersion — $detail")
        return@withContext EngineComponentStatus(
            name = "QuickJS Runtime",
            version = combinedVersion,
            resolvedPath = qjs.absolutePath,
            health = health,
            detail = detail,
            exitCode = probe.exitCode
        )
    }

    // Mirrors yt-dlp QuickJSJCP which invokes `libqjs.so --script <temp.js>`
    private fun runScriptProbe(binary: File): NativeCommandResult {
        var tempFile: File? = null
        return try {
            tempFile = File.createTempFile("vido_qjs_probe_", ".js", context.cacheDir).apply {
                writeText("print('VIDO_QJS_OK');", Charsets.UTF_8)
            }
            val pb = ProcessBuilder(binary.absolutePath, "--script", tempFile.absolutePath)
            nativeDir?.let { pb.environment()["LD_LIBRARY_PATH"] = it.absolutePath }
            ProcessExecutor.exec(pb, timeoutMs = 15_000L)
        } catch (e: Exception) {
            NativeCommandResult(-1, "", e.message ?: "QuickJS --script probe error")
        } finally {
            tempFile?.delete()
        }
    }

    private fun runHelpVersionProbe(binary: File): String? {
        return runCatching {
            val pb = ProcessBuilder(binary.absolutePath, "--help")
            nativeDir?.let { pb.environment()["LD_LIBRARY_PATH"] = it.absolutePath }
            val result = ProcessExecutor.exec(pb, timeoutMs = 10_000L)
            (result.stdout + "\n" + result.stderr)
                .lineSequence()
                .map { it.trim() }
                .firstOrNull { it.contains("QuickJS", ignoreCase = true) }
        }.getOrNull()
    }

    companion object {
        internal fun parseEjsVersion(versionPy: String): String? {
            val regex = Regex("""__version__\s*=\s*(?:version\s*=\s*)?['"]([^'"]+)['"]""")
            return regex.find(versionPy)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        }
    }
}
