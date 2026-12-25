package com.sukihash.chinesechess

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * UCI adapter for the bundled ARM64 Pikafish executable.
 *
 * The executable is packaged under jniLibs so Android can launch it from the
 * read-only native library directory. The NNUE file is data, so it is safely
 * downloaded and cached in the app's private files directory.
 */
internal class PikafishEngine(context: Context) {
    private val appContext = context.applicationContext
    private val lock = Any()
    private val outputLines = LinkedBlockingQueue<String>()
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var networkVerified = false

    fun chooseMove(
        position: XiangqiGame,
        difficulty: Int,
        onStatus: (String) -> Unit = {}
    ): Move? = synchronized(lock) {
        try {
            val network = ensureNetwork(onStatus)
            ensureStarted(network)
            val profile = EnginePerformanceProfile.detect()
            val threads = profile.workers.coerceIn(1, 4)
            val hashMb = when (profile.tier) {
                "省电" -> 16
                "均衡" -> 32
                else -> 64
            }
            val moveTime = when (difficulty.coerceIn(1, 7)) {
                1 -> 350L
                2 -> 650L
                3 -> 1_000L
                4 -> 1_600L
                5 -> 2_400L
                6 -> 3_500L
                else -> 5_000L
            }

            outputLines.clear()
            send("setoption name Threads value $threads")
            send("setoption name Hash value $hashMb")
            send("ucinewgame")
            send("isready")
            if (awaitLine("readyok", 10_000L) == null) {
                throw IOException("Pikafish 未能完成就绪握手")
            }

            send("position ${position.toPikafishPositionCommand()}")
            send("go movetime $moveTime")
            onStatus("Pikafish 正在思考…")

            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(moveTime + 12_000L)
            while (System.nanoTime() < deadline) {
                val remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()).coerceAtLeast(1L)
                val line = outputLines.poll(minOf(remaining, 500L), TimeUnit.MILLISECONDS) ?: continue
                if (line.startsWith("info string ERROR") || line.startsWith("CRITICAL ERROR")) {
                    throw IOException(line)
                }
                if (line.startsWith("bestmove ")) {
                    val token = line.removePrefix("bestmove ").trim().substringBefore(' ')
                    return@synchronized position.parsePikafishMove(token)
                }
                if (!isRunning(process)) {
                    throw IOException("Pikafish 进程意外退出")
                }
            }
            send("stop")
            awaitLine("bestmove ", 3_000L)
            throw IOException("Pikafish 搜索超时")
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        } catch (e: Exception) {
            Log.e("Pikafish", "Engine search failed", e)
            stopProcess()
            throw e
        }
    }

    private fun ensureNetwork(onStatus: (String) -> Unit): File {
        val directory = File(appContext.filesDir, "pikafish").apply { mkdirs() }
        val target = File(directory, "pikafish.nnue")
        if (networkVerified && target.isFile) return target

        if (target.isFile && target.length() == NETWORK_SIZE && sha256(target) == NETWORK_SHA256) {
            networkVerified = true
            return target
        }
        target.delete()
        onStatus("首次使用 Pikafish：正在下载约 50 MB 的棋力网络…")

        val temporary = File(directory, "pikafish.nnue.download")
        val connection = (URL(NETWORK_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ChineseChess/1.0")
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IOException("网络下载失败：HTTP ${connection.responseCode}")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                }
            }
            val actualHash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            if (temporary.length() != NETWORK_SIZE || actualHash != NETWORK_SHA256) {
                throw IOException("棋力网络校验失败，已拒绝加载")
            }
            if (target.exists() && !target.delete()) throw IOException("无法替换旧网络文件")
            if (!temporary.renameTo(target)) throw IOException("无法保存棋力网络")
            networkVerified = true
            return target
        } finally {
            connection.disconnect()
            temporary.delete()
        }
    }

    private fun ensureStarted(network: File) {
        if (isRunning(process)) return
        stopProcess()

        val executable = File(appContext.applicationInfo.nativeLibraryDir, ENGINE_FILE)
        if (!executable.isFile || !executable.canExecute()) {
            throw IOException("当前 APK 未包含可运行的 ARM64 Pikafish 引擎")
        }

        val started = ProcessBuilder(executable.absolutePath)
            .directory(network.parentFile)
            .start()
        process = started
        writer = BufferedWriter(OutputStreamWriter(started.outputStream, Charsets.UTF_8))
        outputLines.clear()

        Thread({
            try {
                BufferedReader(InputStreamReader(started.inputStream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        outputLines.offer(line.trim())
                    }
                }
            } catch (e: IOException) {
                Log.w("Pikafish", "Engine output reader stopped", e)
            }
        }, "Pikafish-stdout").apply { isDaemon = true }.start()

        Thread({
            try {
                started.errorStream.bufferedReader().useLines { lines ->
                    lines.forEach { Log.d("Pikafish-stderr", it) }
                }
            } catch (_: Exception) {
            }
        }, "Pikafish-stderr").apply { isDaemon = true }.start()

        send("uci")
        if (awaitLine("uciok", 15_000L) == null) {
            stopProcess()
            throw IOException("Pikafish UCI 握手失败")
        }
        send("setoption name EvalFile value ${network.absolutePath}")
    }

    private fun send(command: String) {
        val activeWriter = writer ?: throw IOException("Pikafish 尚未启动")
        activeWriter.write(command)
        activeWriter.newLine()
        activeWriter.flush()
    }

    private fun awaitLine(prefix: String, timeoutMs: Long): String? {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (System.nanoTime() < deadline) {
            val remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()).coerceAtLeast(1L)
            val line = outputLines.poll(minOf(remaining, 500L), TimeUnit.MILLISECONDS) ?: continue
            if (line.startsWith("info string ERROR") || line.startsWith("CRITICAL ERROR")) {
                throw IOException(line)
            }
            if (line.startsWith(prefix)) return line
            if (!isRunning(process)) throw IOException("Pikafish 进程已退出：$line")
        }
        return null
    }

    fun shutdown() = synchronized(lock) {
        stopProcess()
    }

    private fun stopProcess() {
        val old = process
        try {
            if (old != null && isRunning(old)) {
                writer?.write("quit")
                writer?.newLine()
                writer?.flush()
                if (!waitForExit(old, 300L)) old.destroy()
                if (!waitForExit(old, 300L)) old.destroy()
            }
        } catch (_: Exception) {
            old?.destroy()
        } finally {
            process = null
            writer = null
            outputLines.clear()
        }
    }

    // Use exitValue polling for compatibility with older Android releases.
    private fun isRunning(candidate: Process?): Boolean {
        if (candidate == null) return false
        return try {
            candidate.exitValue()
            false
        } catch (_: IllegalThreadStateException) {
            true
        }
    }

    private fun waitForExit(candidate: Process, timeoutMs: Long): Boolean {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (System.nanoTime() < deadline) {
            if (!isRunning(candidate)) return true
            Thread.sleep(10L)
        }
        return !isRunning(candidate)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private companion object {
        const val ENGINE_FILE = "libpikafish.so"
        const val NETWORK_URL =
            "https://github.com/official-pikafish/Networks/releases/download/master-net/pikafish.nnue"
        const val NETWORK_SIZE = 50_308_806L
        const val NETWORK_SHA256 =
            "071aefc0730e124876a97609a4a75624d62fa5d3155858c9646a1a8272e9e458"
    }
}
