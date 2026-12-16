package com.sukihash.chinesechess

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

class LanManager(
    private val onMove: (Move) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onUndoRequest: () -> Unit,
    private val onUndoResponse: (Boolean) -> Unit
) {
    private val io = Executors.newCachedThreadPool()
    @Volatile private var server: ServerSocket? = null
    @Volatile private var socket: Socket? = null
    @Volatile private var writer: PrintWriter? = null
    @Volatile private var connected = false

    fun host(port: Int = 39876) {
        closeConnection()
        io.execute {
            var listening: ServerSocket? = null
            try {
                val ss = ServerSocket()
                listening = ss
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(port))
                server = ss
                onStatus("等待对手连接 · 端口 $port")
                val peer = ss.accept()
                if (server === ss) server = null
                ss.close()
                establish(peer)
            } catch (e: Exception) {
                if (listening?.isClosed != true) onStatus("创建房间失败：${e.message ?: "网络错误"}")
            } finally {
                if (server === listening) server = null
                try { listening?.close() } catch (_: Exception) {}
            }
        }
    }

    fun connect(ip: String, port: Int = 39876) {
        closeConnection()
        io.execute {
            try {
                if (ip.isBlank()) throw IllegalArgumentException("请先输入房主 IP 地址")
                // Accept a bare IP, host:port, or a pasted URL such as http://192.168.0.101:39876.
                var host = ip.trim()
                if (host.startsWith("http://", ignoreCase = true)) host = host.substringAfter("://")
                if (host.startsWith("https://", ignoreCase = true)) host = host.substringAfter("://")
                host = host.substringBefore('/').trim()
                var targetPort = port
                if (host.count { it == ':' } == 1) {
                    val parts = host.split(":", limit = 2)
                    val parsedPort = parts[1].toIntOrNull()
                    if (parsedPort != null) {
                        host = parts[0]
                        targetPort = parsedPort
                    }
                }
                if (host.isBlank()) throw IllegalArgumentException("IP 地址为空，请输入例如 192.168.0.101")
                if (targetPort !in 1..65535) throw IllegalArgumentException("端口号无效")
                onStatus("正在连接 $host:$targetPort…")
                val peer = Socket()
                peer.tcpNoDelay = true
                peer.connect(InetSocketAddress(host, targetPort), 5000)
                establish(peer)
            } catch (e: Exception) {
                onStatus("连接失败：${e.message ?: "请检查 IP、端口和网络"}")
            }
        }
    }

    private fun establish(peer: Socket) {
        try {
            peer.tcpNoDelay = true
            peer.keepAlive = true
            peer.soTimeout = 5000
            val input = BufferedReader(InputStreamReader(peer.getInputStream(), StandardCharsets.UTF_8))
            val out = PrintWriter(OutputStreamWriter(peer.getOutputStream(), StandardCharsets.UTF_8), true)
            out.println("HELLO:1")
            val hello = input.readLine()
            if (hello != "HELLO:1") throw IllegalStateException("协议版本不一致，请双方更新到同一版本")
            peer.soTimeout = 0
            socket = peer
            writer = out
            connected = true
            onStatus("局域网已连接")
            io.execute { listen(peer, input) }
        } catch (e: Exception) {
            try { peer.close() } catch (_: Exception) {}
            onStatus("握手失败：${e.message ?: "请确认双方版本一致"}")
        }
    }

    private fun listen(peer: Socket, reader: BufferedReader) {
        try {
            while (!peer.isClosed) {
                val line = reader.readLine() ?: break
                when {
                    line == "UNDO_REQUEST" -> onUndoRequest()
                    line == "UNDO_ACCEPT" -> onUndoResponse(true)
                    line == "UNDO_REJECT" -> onUndoResponse(false)
                    line.startsWith("MOVE:") -> parseMove(line.substringAfter("MOVE:"))
                    line == "PING" -> sendRaw("PONG")
                }
            }
        } catch (e: Exception) {
            if (!peer.isClosed) onStatus("联机连接异常：${e.message ?: "连接中断"}")
        } finally {
            if (socket === peer) {
                connected = false
                socket = null
                writer = null
                onStatus("对手已断开连接")
            }
            try { peer.close() } catch (_: Exception) {}
        }
    }

    private fun parseMove(value: String) {
        val p = value.split(",").map { it.toIntOrNull() }
        if (p.size != 4 || p.any { it == null }) return
        val move = Move(p[0]!!, p[1]!!, p[2]!!, p[3]!!)
        if (move.fr !in 0..9 || move.tr !in 0..9 || move.fc !in 0..8 || move.tc !in 0..8) return
        onMove(move)
    }

    fun send(m: Move): Boolean =
        sendRaw("MOVE:${m.fr},${m.fc},${m.tr},${m.tc}")

    private fun sendRaw(message: String): Boolean {
        val out = writer ?: return false
        out.println(message)
        if (out.checkError()) {
            connected = false
            onStatus("发送失败：连接可能已断开")
            return false
        }
        return true
    }

    fun requestUndo(): Boolean = connected && sendRaw("UNDO_REQUEST")

    fun respondUndo(accepted: Boolean) {
        sendRaw(if (accepted) "UNDO_ACCEPT" else "UNDO_REJECT")
    }

    fun isConnected(): Boolean = connected

    private fun closeConnection() {
        connected = false
        writer = null
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        try { server?.close() } catch (_: Exception) {}
        server = null
    }

    fun disconnect() { closeConnection() }

    fun close() {
        closeConnection()
        io.shutdownNow()
    }
}
