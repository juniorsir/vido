package io.github.juniorsir.vido.engine

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/**
 * Fixed-capacity trailing text buffer that retains at most [maxChars] characters
 * of recent output so long-running native processes cannot cause OutOfMemoryError.
 */
class BoundedOutputBuffer(private val maxChars: Int = DEFAULT_MAX_CHARS) {
    private val builder = StringBuilder(minOf(maxChars, 1024))
    private var truncated = false

    @Synchronized
    fun appendLine(line: String) {
        if (builder.isNotEmpty()) {
            builder.append('\n')
        }
        builder.append(line)
        trimToMax()
    }

    @Synchronized
    fun appendChunk(chunk: CharArray, count: Int) {
        if (count <= 0) return
        if (count >= maxChars) {
            builder.setLength(0)
            builder.append(chunk, count - maxChars, maxChars)
            truncated = true
            return
        }
        builder.append(chunk, 0, count)
        trimToMax()
    }

    private fun trimToMax() {
        val overflow = builder.length - maxChars
        if (overflow > 0) {
            builder.delete(0, overflow)
            truncated = true
        }
    }

    @Synchronized
    fun wasTruncated(): Boolean = truncated

    @Synchronized
    override fun toString(): String = builder.toString()

    companion object {
        const val DEFAULT_MAX_CHARS = 16 * 1024
    }
}

/**
 * Runs native subprocesses with concurrent stdout/stderr draining and bounded timeouts
 * so full OS pipe buffers (~64 KB) can never deadlock calling threads.
 */
object ProcessExecutor {
    const val DEFAULT_TIMEOUT_MS = 30_000L
    const val EXIT_CODE_TIMEOUT = -124

    fun exec(
        processBuilder: ProcessBuilder,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        maxStreamChars: Int = 2 * 1024 * 1024
    ): NativeCommandResult {
        val process = processBuilder.start()
        return awaitProcess(process, timeoutMs, maxStreamChars)
    }

    internal fun awaitProcess(
        process: Process,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        maxStreamChars: Int = 2 * 1024 * 1024
    ): NativeCommandResult {
        val stdoutBuffer = BoundedOutputBuffer(maxStreamChars)
        val stderrBuffer = BoundedOutputBuffer(maxStreamChars)
        val stdoutError = AtomicReference<Throwable?>(null)
        val stderrError = AtomicReference<Throwable?>(null)

        val stdoutThread = drainStreamAsync(process.inputStream, stdoutBuffer, stdoutError, "vido-proc-out")
        val stderrThread = drainStreamAsync(process.errorStream, stderrBuffer, stderrError, "vido-proc-err")

        val finished = try {
            process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            process.destroyForcibly()
            Thread.currentThread().interrupt()
            stdoutThread.join(1_000L)
            stderrThread.join(1_000L)
            return NativeCommandResult(-1, stdoutBuffer.toString(), "Process interrupted")
        }

        if (!finished) {
            process.destroyForcibly()
            // Wait briefly for forced termination and stream drain threads to unwind
            runCatching { process.waitFor(2_000L, TimeUnit.MILLISECONDS) }
            stdoutThread.join(1_000L)
            stderrThread.join(1_000L)
            val errText = stderrBuffer.toString().let { existing ->
                val note = "Process timed out after ${timeoutMs}ms"
                if (existing.isBlank()) note else "$existing\n$note"
            }
            return NativeCommandResult(EXIT_CODE_TIMEOUT, stdoutBuffer.toString(), errText)
        }

        stdoutThread.join(2_000L)
        stderrThread.join(2_000L)

        val exitCode = runCatching { process.exitValue() }.getOrDefault(-1)
        val errText = stderrBuffer.toString().ifBlank {
            stdoutError.get()?.message ?: stderrError.get()?.message.orEmpty()
        }
        return NativeCommandResult(exitCode, stdoutBuffer.toString(), errText)
    }

    private fun drainStreamAsync(
        stream: InputStream,
        buffer: BoundedOutputBuffer,
        errorHolder: AtomicReference<Throwable?>,
        name: String
    ): Thread = thread(start = true, isDaemon = true, name = name) {
        try {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                val chunk = CharArray(4096)
                while (true) {
                    val read = reader.read(chunk)
                    if (read < 0) break
                    buffer.appendChunk(chunk, read)
                }
            }
        } catch (t: Throwable) {
            errorHolder.set(t)
        }
    }
}
