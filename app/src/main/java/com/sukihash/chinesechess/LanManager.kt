package com.sukihash.chinesechess

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

class LanManager(private val onMove:(Move)->Unit, private val onStatus:(String)->Unit) {
    private val io=Executors.newSingleThreadExecutor()
    @Volatile private var socket:Socket?=null
    @Volatile private var writer:PrintWriter?=null
    fun host(port:Int=39876) {
        io.execute {
            try {
                onStatus("等待对手连接，端口 $port")
                val server=ServerSocket(port)
                val s=server.accept(); socket=s; writer=PrintWriter(s.getOutputStream(),true)
                server.close(); onStatus("局域网对手已连接")
                listen(s)
            } catch(e:Exception) { onStatus("联机失败：${e.message}") }
        }
    }
    fun connect(ip:String,port:Int=39876) {
        io.execute {
            try {
                val s=Socket(ip,port); socket=s; writer=PrintWriter(s.getOutputStream(),true)
                onStatus("已连接到 $ip"); listen(s)
            } catch(e:Exception) { onStatus("连接失败：${e.message}") }
        }
    }
    private fun listen(s:Socket) {
        try {
            val reader=BufferedReader(InputStreamReader(s.getInputStream()))
            while(true) {
                val line=reader.readLine() ?: break
                val p=line.split(",").map{it.toInt()}
                if(p.size==4) onMove(Move(p[0],p[1],p[2],p[3]))
            }
        } catch(e:Exception) { onStatus("连接已断开") }
    }
    fun send(m:Move) { writer?.println("${m.fr},${m.fc},${m.tr},${m.tc}") }
    fun close() { try { socket?.close() } catch(_:Exception){}; socket=null; writer=null }
}
