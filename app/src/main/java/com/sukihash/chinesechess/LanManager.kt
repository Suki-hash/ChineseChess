package com.sukihash.chinesechess

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ConcurrentHashMap
import android.util.Log

data class LanRoom(val name: String, val ip: String, val port: Int, val code: String = "")

class LanManager(
    private val onMove: (Move, Long, Long) -> Boolean,
    private val onStatus: (String) -> Unit,
    private val onUndoRequest: () -> Unit,
    private val onUndoResponse: (Boolean) -> Unit,
    private val onRoomFound: (LanRoom) -> Unit,
    private val snapshotProvider: () -> Pair<List<Move>, Long>,
    private val onSnapshot: (List<Move>, Long) -> Boolean
) {
    private val io = Executors.newCachedThreadPool()
    private val heartbeatExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var heartbeatTask: ScheduledFuture<*>? = null
    @Volatile private var lastPongAt = 0L
    @Volatile private var server: ServerSocket? = null
    @Volatile private var socket: Socket? = null
    @Volatile private var writer: PrintWriter? = null
    @Volatile private var connected = false
    @Volatile private var advertising = false
    @Volatile private var searching = false
    private val discovered = ConcurrentHashMap.newKeySet<String>()
    private val discoveryPort = 39877
    @Volatile private var localClosing = false
    @Volatile private var localCloseReason: String? = null
    private val writeLock = Any()
    private val logTag = "XiangqiLAN"
    private val random = SecureRandom()
    @Volatile private var sentMoveSequence = 0L
    @Volatile private var receivedMoveSequence = 0L

    /**
     * Start a room on an OS-assigned ephemeral TCP port.
     * Passing 0 avoids collisions with other app instances and stale listeners.
     */
    fun host() {
        closeConnection()
        localClosing = false
        Log.i(logTag, "host requested dynamic port")
        io.execute {
            var listening: ServerSocket? = null
            try {
                val ss = ServerSocket()
                listening = ss
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(0))
                val actualPort = ss.localPort
                val roomCode = (100000 + random.nextInt(900000)).toString()
                server = ss
                advertising = true
                io.execute { advertiseRoom(actualPort, roomCode) }
                Log.i(logTag, "room listening on dynamically assigned port=$actualPort code=$roomCode")
                onStatus("等待对手连接 · 房间码 $roomCode · 端口 $actualPort")
                while (!ss.isClosed && server === ss) {
                    val peer = ss.accept()
                    Log.i(logTag, "host accepted ${peer.inetAddress.hostAddress}:${peer.port}")
                    if (connected) {
                        Log.w(logTag, "rejecting extra peer while room is occupied")
                        try { peer.close() } catch (_: Exception) {}
                        continue
                    }
                    establish(peer, isHost = true)
                }
            } catch (e: Exception) {
                if (listening?.isClosed != true) onStatus("创建房间失败：${e.message ?: "网络错误"}")
            } finally {
                advertising = false
                if (server === listening) server = null
                try { listening?.close() } catch (_: Exception) {}
            }
        }
    }

    private fun advertiseRoom(port: Int, code: String) {
        val payload = "XQ_ROOM|2|$port|$code|中国象棋".toByteArray(StandardCharsets.UTF_8)
        while (advertising) {
            try {
                DatagramSocket().use { ds ->
                    ds.broadcast = true
                    val targets = LinkedHashSet<InetAddress>()
                    targets.add(InetAddress.getByName("255.255.255.255"))
                    try {
                        val interfaces = NetworkInterface.getNetworkInterfaces()
                        while (interfaces.hasMoreElements()) {
                            val network = interfaces.nextElement()
                            if (!network.isUp || network.isLoopback) continue
                            val addresses = network.interfaceAddresses
                            for (address in addresses) address.broadcast?.let { targets.add(it) }
                        }
                    } catch (_: Exception) {}
                    for (target in targets) {
                        try { ds.send(DatagramPacket(payload, payload.size, target, discoveryPort)) } catch (_: Exception) {}
                    }
                }
            } catch (_: Exception) {}
            try { Thread.sleep(1000) } catch (_: InterruptedException) { break }
        }
    }

    fun searchRooms() {
        if (searching) return
        searching = true
        discovered.clear()
        onStatus("正在搜索局域网房间…")
        io.execute {
            val found = LinkedHashMap<String, LanRoom>()
            try {
                DatagramSocket(null).use { ds ->
                    ds.reuseAddress = true
                    ds.broadcast = true
                    ds.bind(InetSocketAddress(discoveryPort))
                    ds.soTimeout = 700
                    val endAt = System.currentTimeMillis() + 5500
                    val buffer = ByteArray(1024)
                    while (searching && System.currentTimeMillis() < endAt) {
                        try {
                            val packet = DatagramPacket(buffer, buffer.size)
                            ds.receive(packet)
                            val message = String(packet.data, packet.offset, packet.length, StandardCharsets.UTF_8)
                            val parts = message.split("|")
                            if (parts.size >= 4 && parts[0] == "XQ_ROOM" && parts[1] in setOf("1", "2")) {
                                val port = parts[2].toIntOrNull() ?: continue
                                if (port !in 1..65535) continue
                                val ip = packet.address.hostAddress ?: continue
                                val code = if (parts[1] == "2" && parts.size >= 5) parts[3] else ""
                                val name = if (parts[1] == "2" && parts.size >= 5) parts[4] else parts[3]
                                val key = "$ip:$port"
                                val room = LanRoom(name, ip, port, code)
                                if (discovered.add(key)) {
                                    found[key] = room
                                    onRoomFound(room)
                                }
                            }
                        } catch (_: java.net.SocketTimeoutException) {
                            // Keep scanning until the search window expires.
                        }
                    }
                }
            } catch (e: Exception) {
                onStatus("搜索失败：${e.message ?: "无法监听局域网广播"}")
            } finally {
                searching = false
                onStatus(if (found.isEmpty()) "搜索结束：没有发现房间" else "搜索结束：发现 ${found.size} 个房间")
            }
        }
    }

    fun stopSearch() { searching = false }

    fun connect(ip: String, port: Int = 39876) {
        val entered = ip.trim()
        if (entered.matches(Regex("\\d{6}"))) {
            connectRoomCode(entered)
            return
        }
        closeConnection()
        localClosing = false
        Log.i(logTag, "connect requested address=$ip port=$port")
        io.execute {
            try {
                if (ip.isBlank()) throw IllegalArgumentException("请先输入房主 IP 地址")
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
                Log.i(logTag, "tcp connected to $host:$targetPort")
                establish(peer, isHost = false)
            } catch (e: Exception) {
                onStatus("连接失败：${e.message ?: "请检查 IP、端口和网络"}")
            }
        }
    }

    /**
     * Resolve a six-digit room code from LAN advertisements, then connect to its TCP endpoint.
     * Codes are short discovery aliases, not internet-wide account identifiers.
     */
    fun connectRoomCode(code: String) {
        val normalized = code.trim()
        if (!normalized.matches(Regex("\\d{6}"))) {
            onStatus("房间码应为 6 位数字")
            return
        }
        closeConnection()
        localClosing = false
        onStatus("正在查找房间码 $normalized…")
        io.execute {
            var match: LanRoom? = null
            try {
                DatagramSocket(null).use { ds ->
                    ds.reuseAddress = true
                    ds.broadcast = true
                    ds.bind(InetSocketAddress(discoveryPort))
                    ds.soTimeout = 700
                    val endAt = System.currentTimeMillis() + 8000
                    val buffer = ByteArray(1024)
                    while (System.currentTimeMillis() < endAt && match == null) {
                        try {
                            val packet = DatagramPacket(buffer, buffer.size)
                            ds.receive(packet)
                            val message = String(packet.data, packet.offset, packet.length, StandardCharsets.UTF_8)
                            val parts = message.split("|")
                            if (parts.size >= 5 && parts[0] == "XQ_ROOM" && parts[1] == "2" && parts[3] == normalized) {
                                val port = parts[2].toIntOrNull() ?: continue
                                if (port !in 1..65535) continue
                                val ip = packet.address.hostAddress ?: continue
                                match = LanRoom(parts[4], ip, port, normalized)
                            }
                        } catch (_: java.net.SocketTimeoutException) {
                            // Continue until the lookup window expires.
                        }
                    }
                }
                val room = match
                if (room == null) {
                    onStatus("未找到房间码 $normalized，请确认双方在同一局域网且房间仍开放")
                } else {
                    onStatus("已找到房间，正在连接…")
                    connect(room.ip, room.port)
                }
            } catch (e: Exception) {
                onStatus("查找房间失败：${e.message ?: "无法监听局域网广播"}")
            }
        }
    }

    fun connect(room: LanRoom) = connect(room.ip, room.port)

    private fun establish(peer: Socket, isHost: Boolean) {
        try {
            peer.tcpNoDelay = true
            peer.keepAlive = true
            peer.soTimeout = 5000
            val input = BufferedReader(InputStreamReader(peer.getInputStream(), StandardCharsets.UTF_8))
            val out = PrintWriter(OutputStreamWriter(peer.getOutputStream(), StandardCharsets.UTF_8), true)
            out.println("HELLO:3")
            if (out.checkError()) throw IllegalStateException("发送握手消息失败")
            val hello = input.readLine()
            if (hello != "HELLO:3") throw IllegalStateException("协议版本不一致，请双方更新到同一版本")

            val snapshot: Pair<List<Move>, Long>
            if (isHost) {
                snapshot = requestSnapshot()
                val encodedMoves = snapshot.first.joinToString(";") { "${it.fr},${it.fc},${it.tr},${it.tc}" }
                val line = "SNAPSHOT:${snapshot.second.toString(16)}:$encodedMoves"
                if (line.length > 32768) throw IllegalStateException("棋局记录过长，无法同步")
                out.println(line)
                if (out.checkError()) throw IllegalStateException("发送棋局快照失败")
            } else {
                val line = input.readLine() ?: throw IllegalStateException("房主未发送棋局快照")
                snapshot = decodeSnapshot(line) ?: throw IllegalStateException("棋局快照无效或版本不兼容")
                if (!onSnapshot(snapshot.first, snapshot.second)) {
                    throw IllegalStateException("无法恢复房主棋局，请检查棋局记录")
                }
            }
            sentMoveSequence = snapshot.first.size.toLong()
            receivedMoveSequence = snapshot.first.size.toLong()
            peer.soTimeout = 0
            localCloseReason = null
            socket = peer
            writer = out
            connected = true
            localClosing = false
            startHeartbeat(peer)
            Log.i(logTag, "handshake complete peer=${peer.inetAddress.hostAddress}:${peer.port}")
            onStatus("局域网已连接")
            io.execute { listen(peer, input) }
        } catch (e: Exception) {
            try { peer.close() } catch (_: Exception) {}
            onStatus("握手失败：${e.message ?: "请确认双方版本一致"}")
        }
    }

    private fun requestSnapshot(): Pair<List<Move>, Long> {
        val snapshot = snapshotProvider()
        if (snapshot.first.size > 4096) throw IllegalStateException("棋局记录超过同步上限")
        return snapshot
    }

    private fun decodeSnapshot(line: String): Pair<List<Move>, Long>? {
        if (!line.startsWith("SNAPSHOT:") || line.length > 32768) return null
        val payload = line.removePrefix("SNAPSHOT:")
        val parts = payload.split(":", limit = 2)
        if (parts.size != 2) return null
        val hash = parts[0].toLongOrNull(16) ?: return null
        val moves = if (parts[1].isEmpty()) emptyList() else {
            val tokens = parts[1].split(";")
            if (tokens.size > 4096) return null
            tokens.map { token ->
                val values = token.split(",").map { it.toIntOrNull() }
                if (values.size != 4 || values.any { it == null }) return null
                Move(values[0]!!, values[1]!!, values[2]!!, values[3]!!)
            }
        }
        val verifier = XiangqiGame()
        if (!verifier.restoreReplayMoves(moves) || verifier.positionHash() != hash) return null
        return moves to hash
    }

    private fun listen(peer: Socket, reader: BufferedReader) {
        var closeReason = "对手正常关闭连接"
        try {
            while (!peer.isClosed) {
                val line = reader.readLine()
                if (line == null) {
                    Log.w(logTag, "remote EOF peer=${peer.inetAddress.hostAddress}:${peer.port}")
                    break
                }
                Log.d(logTag, "recv: $line")
                when {
                    line == "UNDO_REQUEST" -> onUndoRequest()
                    line == "UNDO_ACCEPT" -> onUndoResponse(true)
                    line == "UNDO_REJECT" -> onUndoResponse(false)
                    line.startsWith("MOVE:") -> {
                        val accepted = parseMove(line.substringAfter("MOVE:"))
                        if (!accepted) {
                            closeReason = localCloseReason ?: "收到无效或乱序棋步，棋局已停止"
                            Log.e(logTag, "invalid move payload: $line reason=$closeReason")
                            break
                        }
                    }
                    line == "PING" -> sendRaw("PONG")
                    line == "PONG" -> {
                        lastPongAt = System.currentTimeMillis()
                        Log.d(logTag, "heartbeat pong received")
                    }
                    else -> Log.w(logTag, "unknown protocol message: $line")
                }
            }
        } catch (e: Exception) {
            closeReason = if (peer.isClosed && !localCloseReason.isNullOrBlank()) {
                localCloseReason!!
            } else {
                "联机连接异常：${e.message ?: e.javaClass.simpleName}"
            }
            Log.e(logTag, "listener failed; peerClosed=${peer.isClosed}; reason=$closeReason", e)
        } finally {
            if (socket === peer) {
                stopHeartbeat()
                connected = false
                socket = null
                writer = null
                if (!localClosing) onStatus(closeReason)
            }
            try { peer.close() } catch (_: Exception) {}
            Log.i(logTag, "listener ended localClosing=$localClosing reason=$closeReason")
        }
    }

    private fun parseMove(value: String): Boolean {
        val parts = value.split(":")
        if (parts.size != 3) {
            Log.e(logTag, "MOVE rejected: expected 3 fields, got ${parts.size}")
            return false
        }
        val sequence = parts[0].toLongOrNull() ?: run {
            Log.e(logTag, "MOVE rejected: invalid sequence ${parts[0]}")
            return false
        }
        val expectedHash = parts[2].toLongOrNull(16) ?: run {
            Log.e(logTag, "MOVE rejected: invalid hash ${parts[2]}")
            return false
        }
        val p = parts[1].split(",").map { it.toIntOrNull() }
        if (p.size != 4 || p.any { it == null }) {
            Log.e(logTag, "MOVE rejected: invalid coordinates ${parts[1]}")
            return false
        }
        if (sequence != receivedMoveSequence + 1L) {
            Log.e(logTag, "MOVE rejected: sequence mismatch received=$receivedMoveSequence incoming=$sequence")
            return false
        }
        val move = Move(p[0]!!, p[1]!!, p[2]!!, p[3]!!)
        if (move.fr !in 0..9 || move.tr !in 0..9 || move.fc !in 0..8 || move.tc !in 0..8) {
            Log.e(logTag, "MOVE rejected: coordinates out of range $move")
            return false
        }
        if (!onMove(move, sequence, expectedHash)) {
            Log.e(logTag, "MOVE rejected by game-state validator: sequence=$sequence move=$move reason=${localCloseReason ?: "unknown"}")
            return false
        }
        receivedMoveSequence = sequence
        return true
    }

    fun send(m: Move, positionHash: Long): Boolean {
        // BoardView invokes this callback on the UI thread. Perform the socket write
        // on the LAN executor so Android never sees network I/O on the main thread.
        val task = io.submit<Boolean> {
            synchronized(writeLock) {
                val next = sentMoveSequence + 1L
                val message = "MOVE:$next:${m.fr},${m.fc},${m.tr},${m.tc}:${positionHash.toString(16)}"
                if (sendRawBlocking(message)) {
                    sentMoveSequence = next
                    true
                } else false
            }
        }
        return try {
            task.get(5, TimeUnit.SECONDS)
        } catch (e: Exception) {
            task.cancel(true)
            failSynchronization("棋步发送超时或失败，请重新连接")
            Log.e(logTag, "MOVE send task failed", e)
            false
        }
    }

    fun failSynchronization(reason: String) {
        stopHeartbeat()
        localCloseReason = reason
        connected = false
        Log.e(logTag, "synchronization failed: $reason")
        onStatus(reason)
        try { socket?.close() } catch (_: Exception) {}
    }

    private fun sendRaw(message: String): Boolean {
        // Also covers UI-triggered control messages and listener replies such as PONG.
        val task = io.submit<Boolean> { sendRawBlocking(message) }
        return try {
            task.get(5, TimeUnit.SECONDS)
        } catch (e: Exception) {
            task.cancel(true)
            Log.e(logTag, "send task failed: $message", e)
            failSynchronization("发送超时或失败：连接可能已断开")
            false
        }
    }

    private fun sendRawBlocking(message: String): Boolean = synchronized(writeLock) {
        val out = writer ?: run {
            Log.w(logTag, "send rejected, no active writer: $message")
            return@synchronized false
        }
        return@synchronized try {
            Log.d(logTag, "send: $message")
            out.println(message)
            if (out.checkError()) {
                connected = false
                localCloseReason = "发送失败：TCP 写入失败，请重新连接"
                Log.e(logTag, "socket writer reported an error for: $message")
                onStatus(localCloseReason!!)
                try { socket?.close() } catch (_: Exception) {}
                false
            } else true
        } catch (e: Exception) {
            connected = false
            localCloseReason = "发送失败：${e.message ?: "连接可能已断开"}"
            Log.e(logTag, "send failed: $message", e)
            onStatus(localCloseReason!!)
            try { socket?.close() } catch (_: Exception) {}
            false
        }
    }

    private fun startHeartbeat(peer: Socket) {
        stopHeartbeat()
        lastPongAt = System.currentTimeMillis()
        heartbeatTask = heartbeatExecutor.scheduleAtFixedRate({
            if (!connected || socket !== peer || peer.isClosed) {
                stopHeartbeat()
                return@scheduleAtFixedRate
            }
            val elapsed = System.currentTimeMillis() - lastPongAt
            if (elapsed > 45_000L) {
                Log.e(logTag, "heartbeat timeout: no PONG for ${elapsed}ms")
                failSynchronization("心跳超时：对方或网络长时间无响应，请重新连接")
                return@scheduleAtFixedRate
            }
            Log.d(logTag, "heartbeat ping")
            sendRawBlocking("PING")
        }, 15, 15, TimeUnit.SECONDS)
    }

    private fun stopHeartbeat() {
        heartbeatTask?.cancel(false)
        heartbeatTask = null
    }
    fun requestUndo(): Boolean = connected && sendRaw("UNDO_REQUEST")
    fun respondUndo(accepted: Boolean): Boolean = sendRaw(if (accepted) "UNDO_ACCEPT" else "UNDO_REJECT")
    fun isConnected(): Boolean = connected

    private fun closeConnection() {
        stopHeartbeat()
        localClosing = true
        connected = false
        Log.i(logTag, "local close requested")
        advertising = false
        searching = false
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
        heartbeatExecutor.shutdownNow()
    }
}
