package io.github.juniorsir.vido.engine

import android.content.Context
import android.os.Build
import io.github.juniorsir.vido.core.model.EngineComponentStatus
import io.github.juniorsir.vido.core.model.RuntimeHealth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class NativeCommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
)

@Singleton
class PythonRuntimeManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val diagnostics: EngineDiagnosticsManager
) {
    private val nativeDir: File?
        get() = context.applicationInfo.nativeLibraryDir?.takeIf { it.isNotBlank() }?.let { File(it) }
    private val packagesDir: File get() = File(context.noBackupFilesDir, "youtubedl-android/packages")

    fun resolvePythonBinary(): File? {
        val candidates = buildList {
            nativeDir?.let {
                add(File(it, "libpython.so"))
                add(File(it, "libpython3.11.so"))
            }
            add(File(packagesDir, "python/usr/bin/python3"))
        }
        return candidates.firstOrNull { it.exists() }
    }

    fun resolvePythonHome(): File? {
        val candidates = listOf(
            File(packagesDir, "python/usr"),
            File(packagesDir, "python")
        )
        return candidates.firstOrNull { it.exists() }
    }

    fun isRuntimeUnpacked(): Boolean {
        val usrLib = File(packagesDir, "python/usr/lib")
        return File(usrLib, "libandroid-support.so").exists()
    }

    fun standbyStatus(): EngineComponentStatus {
        val pythonBin = resolvePythonBinary()
        val libPythonZip = nativeDir?.let { File(it, "libpython.zip.so") }
        val unpacked = isRuntimeUnpacked()
        val bundledVersion = if (unpacked) {
            detectBundledPythonVersion(File(packagesDir, "python/usr/lib"))
        } else {
            "Python 3.12 (bundled)"
        }
        val available = pythonBin != null && (unpacked || libPythonZip?.exists() == true)
        return EngineComponentStatus(
            name = "CPython Runtime",
            version = if (available) bundledVersion else null,
            resolvedPath = pythonBin?.absolutePath ?: nativeDir?.absolutePath,
            health = if (available) RuntimeHealth.READY else RuntimeHealth.FAILED,
            detail = when {
                !available -> "Embedded CPython binary missing from nativeLibraryDir."
                unpacked -> "Bionic-compatible CPython unpacked · ABIs: ${Build.SUPPORTED_ABIS.joinToString()}"
                else -> "On-demand · unpacks only when inspecting or downloading links."
            }
        )
    }

    suspend fun verify(): EngineComponentStatus = withContext(Dispatchers.IO) {
        val pythonBin = resolvePythonBinary()
        val pythonHome = resolvePythonHome()
        val dir = nativeDir
        val libPythonZip = dir?.let { File(it, "libpython.zip.so") }

        if (pythonBin == null) {
            diagnostics.log("Python", "WARN", "libpython.so not found in ${dir?.absolutePath ?: "null"}")
            return@withContext EngineComponentStatus(
                name = "CPython Runtime",
                version = null,
                resolvedPath = dir?.absolutePath,
                health = RuntimeHealth.FAILED,
                detail = "Embedded CPython binary missing from nativeLibraryDir. Verify extractNativeLibs=true and ABI packaging."
            )
        }

        val pythonUsrLib = File(packagesDir, "python/usr/lib")
        val hasSupportLib = File(pythonUsrLib, "libandroid-support.so").exists()

        val bundledVersion = detectBundledPythonVersion(pythonUsrLib)

        // Only exec libpython.so directly when its extracted support library is present,
        // otherwise Android's dynamic linker logs a fatal CANNOT LINK EXECUTABLE error.
        if (hasSupportLib) {
            val probe = runPythonCommand(listOf("--version"), pythonBin, pythonHome)
            val output = (probe.stdout + "\n" + probe.stderr).trim()
            if (probe.exitCode == 0 && output.contains("Python", ignoreCase = true)) {
                val version = output.lineSequence().firstOrNull { it.contains("Python", ignoreCase = true) }?.trim() ?: output
                diagnostics.log("Python", "INFO", "Verified $version at ${pythonBin.absolutePath}")
                return@withContext EngineComponentStatus(
                    name = "CPython Runtime",
                    version = version,
                    resolvedPath = pythonBin.absolutePath,
                    health = RuntimeHealth.READY,
                    detail = "Bionic-compatible CPython active · ABIs: ${Build.SUPPORTED_ABIS.joinToString()}",
                    exitCode = 0
                )
            }
            diagnostics.log("Python", "INFO", "libpython.so present at ${pythonBin.absolutePath}; direct exec returned code ${probe.exitCode}")
            val hasZip = libPythonZip?.exists() == true
            val zipInfo = if (hasZip) " (stdlib archive present: ${(libPythonZip?.length() ?: 0L) / 1024} KB)" else ""
            return@withContext EngineComponentStatus(
                name = "CPython Runtime",
                version = bundledVersion,
                resolvedPath = pythonBin.absolutePath,
                health = if (hasZip || pythonHome != null) RuntimeHealth.READY else RuntimeHealth.WARNING,
                detail = "Packaged runtime located$zipInfo. Direct shell exit=${probe.exitCode}: ${output.take(180).ifBlank { "invoked via youtubedl-android loader" }}",
                exitCode = probe.exitCode
            )
        }

        // Fallback when support libs haven't finished extracting yet (managed by youtubedl-android loader)
        val hasZip = libPythonZip?.exists() == true
        val zipInfo = if (hasZip) " (stdlib archive present: ${(libPythonZip?.length() ?: 0L) / 1024} KB)" else ""
        diagnostics.log("Python", "INFO", "libpython.so present ($bundledVersion); skipping direct exec until python/usr/lib/libandroid-support.so is unpacked")
        return@withContext EngineComponentStatus(
            name = "CPython Runtime",
            version = bundledVersion,
            resolvedPath = pythonBin.absolutePath,
            health = if (hasZip || pythonHome != null) RuntimeHealth.READY else RuntimeHealth.WARNING,
            detail = "Packaged runtime located$zipInfo; invoked via youtubedl-android loader."
        )
    }

    private fun detectBundledPythonVersion(pythonUsrLib: File): String {
        val detected = pythonUsrLib.listFiles()
            ?.firstOrNull { it.isDirectory && it.name.matches(Regex("""python\d+\.\d+""")) }
            ?.name
            ?.removePrefix("python")
        return if (!detected.isNullOrBlank()) "Python $detected (bundled)" else "Python (bundled)"
    }

    private fun runPythonCommand(args: List<String>, binary: File, pythonHome: File?): NativeCommandResult {
        return try {
            val pb = ProcessBuilder(listOf(binary.absolutePath) + args)
            val env = pb.environment()
            val libPaths = buildList {
                add(File(packagesDir, "python/usr/lib").absolutePath)
                add(File(packagesDir, "ffmpeg/usr/lib").absolutePath)
                add(File(packagesDir, "quickjs/usr/lib").absolutePath)
                nativeDir?.let { add(it.absolutePath) }
                if (pythonHome != null) add(File(pythonHome, "lib").absolutePath)
            }.distinct().joinToString(":")
            env["LD_LIBRARY_PATH"] = libPaths
            if (pythonHome != null) {
                env["PYTHONHOME"] = pythonHome.absolutePath
            }
            val certFile = File(packagesDir, "python/usr/etc/tls/cert.pem")
            if (certFile.exists()) {
                env["SSL_CERT_FILE"] = certFile.absolutePath
            }
            ProcessExecutor.exec(pb, timeoutMs = 15_000L)
        } catch (e: Exception) {
            NativeCommandResult(-1, "", e.message ?: "Process execution failed")
        }
    }
}
