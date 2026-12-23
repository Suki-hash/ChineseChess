package com.sukihash.chinesechess

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.util.Log
import java.util.concurrent.ConcurrentHashMap

private data class ChessTheme(
    val name: String, val bg: Int, val panel: Int, val accent: Int, val muted: Int,
    val text: Int, val boardTop: Int, val boardBottom: Int, val grid: Int, val border: Int,
    val pieceTop: Int, val pieceBottom: Int, val pieceEdge: Int, val hint: Int
)

class MainActivity : Activity() {
    private val game = XiangqiGame()
    private lateinit var status: TextView
    private lateinit var board: BoardView
    private lateinit var ip: EditText
    private lateinit var modeInfo: TextView
    private lateinit var modeRow: LinearLayout
    private lateinit var difficultyRow: LinearLayout
    private lateinit var themeRow: LinearLayout
    private lateinit var lanPanel: LinearLayout
    private lateinit var lanHeader: LinearLayout
    private lateinit var lanContent: LinearLayout
    private lateinit var roomList: LinearLayout
    private lateinit var lanToggle: TextView
    private var lanCollapsed = true
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var headerMark: TextView
    private lateinit var statusCard: LinearLayout
    private lateinit var redPlayer: TextView
    private lateinit var blackPlayer: TextView
    private lateinit var boardFrame: LinearLayout
    private lateinit var root: LinearLayout
    private lateinit var controlsStack: LinearLayout
    private lateinit var controlsScroll: ScrollView
    private lateinit var bottomLabel: TextView
    private lateinit var undoButton: Button
    private var awaitingUndoReply = false
    private var aiThinking = false
    private var gameEpoch = 0L
    @Volatile private var ponderEpoch = 0L
    @Volatile private var ponderThread: Thread? = null
    private val ponderResults = ConcurrentHashMap<Move, Move>()
    private var lanRoleChosen = false
    private var aiDifficulty = 2
    private var selectedTheme = 0
    private val main = Handler(Looper.getMainLooper())
    private var mode = "人机"
    private val themes = listOf(
        ChessTheme("奶油", Color.rgb(250,247,239), Color.rgb(255,255,255), Color.rgb(190,125,65), Color.rgb(119,119,112), Color.rgb(48,51,48), Color.rgb(248,225,184), Color.rgb(224,184,126), Color.rgb(112,75,43), Color.rgb(151,104,62), Color.rgb(255,250,232), Color.rgb(222,192,143), Color.rgb(145,100,58), Color.rgb(53,151,111)),
        ChessTheme("青绿", Color.rgb(235,246,240), Color.rgb(255,255,255), Color.rgb(42,133,103), Color.rgb(104,128,116), Color.rgb(35,57,48), Color.rgb(229,224,177), Color.rgb(193,205,145), Color.rgb(75,103,69), Color.rgb(103,130,79), Color.rgb(255,249,222), Color.rgb(218,207,153), Color.rgb(130,119,76), Color.rgb(42,145,104)),
        ChessTheme("晴空", Color.rgb(237,245,253), Color.rgb(255,255,255), Color.rgb(55,119,185), Color.rgb(108,126,145), Color.rgb(38,55,75), Color.rgb(241,222,181), Color.rgb(214,183,139), Color.rgb(91,91,107), Color.rgb(117,116,135), Color.rgb(255,251,235), Color.rgb(222,203,171), Color.rgb(133,117,92), Color.rgb(47,133,190)),
        ChessTheme("薰衣草", Color.rgb(246,241,251), Color.rgb(255,255,255), Color.rgb(130,98,174), Color.rgb(130,119,143), Color.rgb(57,48,69), Color.rgb(239,220,185), Color.rgb(211,181,157), Color.rgb(104,79,111), Color.rgb(133,103,137), Color.rgb(255,249,238), Color.rgb(222,199,181), Color.rgb(133,105,111), Color.rgb(126,99,177)),
        ChessTheme("暖橙", Color.rgb(252,242,232), Color.rgb(255,255,255), Color.rgb(204,111,57), Color.rgb(145,119,103), Color.rgb(67,48,37), Color.rgb(249,220,175), Color.rgb(225,178,125), Color.rgb(119,73,47), Color.rgb(157,95,57), Color.rgb(255,249,232), Color.rgb(227,194,151), Color.rgb(147,101,64), Color.rgb(196,111,57)),
        ChessTheme("夜色", Color.rgb(24,31,39), Color.rgb(36,47,57), Color.rgb(106,174,190), Color.rgb(164,178,188), Color.rgb(239,244,246), Color.rgb(218,190,145), Color.rgb(177,139,99), Color.rgb(77,61,49), Color.rgb(117,88,64), Color.rgb(248,235,207), Color.rgb(211,177,126), Color.rgb(130,83,43), Color.rgb(73,177,142))
    )
    private val lan = LanManager({ m -> main.post {
        try {
            if (mode != "局域网") {
                Log.w("XiangqiLAN", "discard incoming move outside LAN mode: $m")
                return@post
            }
            if (game.play(m)) {
                board.animateLastMove()
                updateStatus()
            } else {
                Log.e("XiangqiLAN", "rejected incoming move: $m redTurn=${game.redTurn}")
                status.text = "收到不合法棋步，棋局可能不同步，请重新连接"
                board.isEnabled = false
            }
        } catch (e: Exception) {
            Log.e("XiangqiLAN", "failed to apply incoming move: $m", e)
            status.text = "处理对方棋步失败：${e.message ?: "未知错误"}"
            board.isEnabled = false
        }
    } }, { s -> main.post {
        Log.i("XiangqiLAN", "status: $s")
        status.text = s
        when {
            s == "局域网已连接" -> board.isEnabled = true
            s.startsWith("等待对手连接") || s.startsWith("正在连接") -> board.isEnabled = false
            s.contains("失败") || s.contains("断开") || s.contains("异常") || s.contains("格式错误") || s.contains("关闭连接") -> {
                awaitingUndoReply = false
                board.isEnabled = false
                undoButton.isEnabled = true
                if (mode == "局域网") modeInfo.text = "局域网联机  ·  连接已断开"
            }
        }
    } }, {
        main.post { showUndoRequest() }
    }, { accepted -> main.post {
        awaitingUndoReply = false
        if (accepted && game.undoLast()) {
            board.invalidate()
            status.text = "对方同意悔棋"
        } else {
            status.text = if (accepted) "悔棋失败：没有可撤销的步数" else "对方拒绝了悔棋"
        }
        undoButton.isEnabled = true
        board.isEnabled = true
    } }, { room -> main.post { addRoomItem(room) } })

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getStringExtra("launch_mode")?.takeIf {
            it == "人机" || it == "同机双人" || it == "局域网"
        } ?: "人机"
        aiDifficulty = intent.getIntExtra("ai_difficulty", 2).coerceIn(1, 6)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        title = label("中国象棋", 25f, Color.BLACK, true)
        subtitle = label("CHINESE CHESS  ·  STRATEGY", 10f, Color.GRAY, false).apply { letterSpacing = .1f }
        titleBox.addView(title); titleBox.addView(subtitle)
        header.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
        headerMark = label("♟", 27f, Color.BLACK, true)
        header.addView(headerMark)
        root.addView(header)

        statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        modeInfo = label("人机对弈 · 你执红方", 11f, Color.GRAY, true)
        val playerStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, dp(5))
        }
        redPlayer = label("红方  ·  你", 12f, Color.BLACK, true).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        blackPlayer = label("黑方  ·  电脑", 12f, Color.GRAY, false).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        playerStrip.addView(redPlayer, LinearLayout.LayoutParams(0, -2, 1f))
        playerStrip.addView(blackPlayer, LinearLayout.LayoutParams(0, -2, 1f))
        status = label("红方先行", 17f, Color.BLACK, true)
        statusCard.addView(modeInfo)
        statusCard.addView(playerStrip, LinearLayout.LayoutParams(-1, -2))
        statusCard.addView(status)
        root.addView(statusCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        boardFrame = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(dp(5), dp(5), dp(5), dp(5)) }
        board = BoardView(this, game) { move ->
            if (mode == "局域网") lan.send(move)
            board.animateLastMove()
            updateStatus()
            if (mode == "人机" && !game.redTurn && !game.finished) {
                val predictedReply = if (aiDifficulty == 6) ponderResults.remove(move) else null
                stopPondering()
                status.text = "电脑思考中…"
                board.isEnabled = false
                board.setThinking(true)
                aiThinking = true
                undoButton.isEnabled = false
                val searchEpoch = gameEpoch
                val analysisPosition = game.copyForAnalysis()
                val searchLevel = aiDifficulty
                Thread {
                    val ai = predictedReply ?: try {
                        analysisPosition.chooseAiMove(searchLevel)
                    } catch (e: Exception) {
                        Log.e("XiangqiAI", "AI search failed", e)
                        null
                    }
                    main.post {
                        if (searchEpoch != gameEpoch || mode != "人机" || isFinishing || isDestroyed) return@post
                        if (ai != null && !game.finished && !game.redTurn && game.play(ai)) {
                            board.animateLastMove()
                            if (aiDifficulty == 6 && !game.finished) startPondering()
                        }
                        board.setThinking(false)
                        aiThinking = false
                        undoButton.isEnabled = true
                        board.isEnabled = true
                        board.invalidate()
                        updateStatus()
                    }
                }.start()
            }
        }
        boardFrame.addView(board, LinearLayout.LayoutParams(-1, -1))
        root.addView(boardFrame, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(9); bottomMargin = dp(9) })

        controlsStack = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        controlsScroll = ScrollView(this).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            clipToPadding = false
            setPadding(0, dp(2), 0, dp(2))
        }
        controlsScroll.addView(controlsStack)

        modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        listOf("人机", "局域网", "同机双人").forEach { name ->
            modeRow.addView(modeButton(name), LinearLayout.LayoutParams(0, dp(40), 1f))
        }
        controlsStack.addView(modeRow)

        difficultyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(dp(4), dp(3), dp(4), dp(3))
        }
        listOf("简单", "普通", "困难", "专家", "大师", "极限").forEachIndexed { index, name ->
            difficultyRow.addView(difficultyButton(index + 1, name), LinearLayout.LayoutParams(0, dp(32), 1f))
        }
        controlsStack.addView(difficultyRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(3), dp(2), dp(3))
        }
        themeRow.addView(label("主题", 12f, Color.GRAY, true), LinearLayout.LayoutParams(dp(42), dp(32)))
        themes.forEachIndexed { index, theme ->
            themeRow.addView(themeButton(index, theme), LinearLayout.LayoutParams(0, dp(32), 1f).apply { marginStart = dp(2) })
        }
        controlsStack.addView(themeRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })

        lanPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lanHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), dp(3), dp(9), dp(3))
        }
        lanHeader.addView(label("局域网连接", 12f, Color.GRAY, true), LinearLayout.LayoutParams(0, dp(34), 1f))
        lanToggle = label("展开  ▾", 12f, Color.GRAY, true).apply {
            setPadding(dp(12), 0, dp(4), 0)
            setOnClickListener { setLanCollapsed(!lanCollapsed) }
        }
        lanHeader.addView(lanToggle)
        lanPanel.addView(lanHeader)
        lanContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), dp(2), dp(7), dp(7))
        }
        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        searchRow.addView(actionButton("搜索局域网房间", true) {
            roomList.removeAllViews()
            status.text = "正在搜索局域网房间…"
            lan.searchRooms()
        }, LinearLayout.LayoutParams(0, dp(38), 1f))
        lanContent.addView(searchRow)
        roomList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lanContent.addView(roomList, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
        ip = EditText(this).apply {
            hint = "手动输入房主 IP 或 IP:端口"; setSingleLine(true); textSize = 14f
            setPadding(dp(12), 0, dp(12), 0)
        }
        lanContent.addView(ip, LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(4) })
        val netRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        netRow.addView(actionButton("创建房间", false) {
            mode = "局域网"; lanRoleChosen = true; board.localSide = 1; board.isEnabled = false; game.reset(); board.invalidate()
            updateModeUi(); lan.host(); status.text = "等待对方加入 · 你执红方 · 端口 39876"
        }, LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginEnd = dp(5) })
        netRow.addView(actionButton("手动加入", false) {
            mode = "局域网"; lanRoleChosen = true; board.localSide = -1; board.isEnabled = false; game.reset(); board.invalidate()
            updateModeUi(); status.text = "正在连接房间 · 你执黑方…"; lan.connect(ip.text.toString().trim())
        }, LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(5) })
        lanContent.addView(netRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
        lanPanel.addView(lanContent)
        controlsStack.addView(lanPanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
        root.addView(controlsScroll, LinearLayout.LayoutParams(-1, 0, .48f).apply {
            topMargin = dp(2)
        })
        setLanCollapsed(true)

        val bottom = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        bottomLabel = label("中国象棋 · 本地游戏", 11f, Color.GRAY, false)
        bottom.addView(bottomLabel, LinearLayout.LayoutParams(0, dp(38), 1f))
        undoButton = actionButton("悔棋", false) {
            if (aiThinking) return@actionButton
            if (mode == "局域网") {
                if (!awaitingUndoReply) {
                    if (!lan.requestUndo()) { status.text = "尚未连接到对手"; return@actionButton }
                    awaitingUndoReply = true
                    undoButton.isEnabled = false
                    board.isEnabled = false
                    status.text = "已发送悔棋申请，等待对方回应…"
                }
            } else {
                val undoCount = if (mode == "人机" && game.redTurn) 2 else 1
                var changed = false
                repeat(undoCount) { if (game.undoLast()) changed = true }
                if (changed) { board.invalidate(); updateStatus() }
                else status.text = "当前没有可悔棋的步骤"
            }
        }
        bottom.addView(undoButton, LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginEnd = dp(4) })
        bottom.addView(actionButton("重新开始", false) {
            gameEpoch++
            stopPondering()
            if (mode == "局域网") {
                lan.disconnect()
                lanRoleChosen = false
                board.localSide = 1
                board.isEnabled = false
                awaitingUndoReply = false
                game.reset()
                board.invalidate()
                updateModeUi()
                status.text = "联机已结束，已重置棋局"
            } else {
                board.isEnabled = true
                game.reset()
                board.invalidate()
                updateStatus()
                startPondering()
            }
        }, LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(4) })
        root.addView(bottom, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })

        setContentView(root)
        board.localSide = if (mode == "同机双人") 0 else 1
        board.isEnabled = mode != "局域网"
        setLanCollapsed(mode != "局域网")
        applyResponsiveLayout()
        applyTheme()
        updateModeUi()
        updateStatus()
        startPondering()
    }


    private fun stopPondering() {
        ponderEpoch++
        ponderThread?.interrupt()
        ponderThread = null
        ponderResults.clear()
    }

    private fun startPondering() {
        stopPondering()
        if (mode != "人机" || aiDifficulty != 6 || !game.redTurn || game.finished) return
        val token = ponderEpoch
        val snapshot = game.copyForAnalysis()
        val worker = Thread {
            snapshot.ponderResponses(maxCandidates = 3, perCandidateBudgetMs = 350L) { humanMove, reply ->
                if (token == ponderEpoch && !Thread.currentThread().isInterrupted) {
                    ponderResults[humanMove] = reply
                }
            }
        }.apply { name = "Xiangqi-Ponder"; isDaemon = true }
        ponderThread = worker
        worker.start()
    }

    private fun setLanCollapsed(collapsed: Boolean) {
        lanCollapsed = collapsed
        lanContent.visibility = if (collapsed) View.GONE else View.VISIBLE
        lanToggle.text = if (collapsed) "展开  ▾" else "收起  ▴"
    }

    private fun addRoomItem(room: LanRoom) {
        for (i in 0 until roomList.childCount) {
            val existing = roomList.getChildAt(i).tag as? String
            if (existing == "${room.ip}:${room.port}") return
        }
        val t = themes[selectedTheme]
        val item = actionButton("${room.name}   ${room.ip}:${room.port}   ·   点击加入", false) {
            mode = "局域网"
            lanRoleChosen = true
            board.localSide = -1
            board.isEnabled = false
            game.reset()
            board.invalidate()
            updateModeUi()
            status.text = "正在连接 ${room.ip} · 你执黑方…"
            lan.connect(room)
        }
        item.tag = "${room.ip}:${room.port}"
        item.setTextColor(t.text)
        item.background = rounded(t.bg, 9, t.muted)
        roomList.addView(item, LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(3) })
    }

    private fun applyResponsiveLayout() {
        val screenHeightDp = resources.displayMetrics.heightPixels / resources.displayMetrics.density
        if (screenHeightDp >= 740f) return

        root.setPadding(dp(9), dp(4), dp(9), dp(4))
        subtitle.visibility = View.GONE
        title.textSize = 22f
        statusCard.setPadding(dp(8), dp(4), dp(8), dp(4))
        statusCard.layoutParams = (statusCard.layoutParams as LinearLayout.LayoutParams).apply { topMargin = dp(4) }
        boardFrame.setPadding(dp(2), dp(2), dp(2), dp(2))
        boardFrame.layoutParams = (boardFrame.layoutParams as LinearLayout.LayoutParams).apply {
            topMargin = dp(3); bottomMargin = dp(3)
        }
        modeRow.setPadding(dp(2), dp(2), dp(2), dp(2))
        for (i in 0 until modeRow.childCount) {
            modeRow.getChildAt(i).layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f)
        }
        difficultyRow.setPadding(dp(2), dp(1), dp(2), dp(1))
        difficultyRow.layoutParams = (difficultyRow.layoutParams as LinearLayout.LayoutParams).apply { topMargin = dp(2) }
        for (i in 0 until difficultyRow.childCount) {
            difficultyRow.getChildAt(i).layoutParams = LinearLayout.LayoutParams(0, dp(27), 1f)
        }
        themeRow.setPadding(dp(1), dp(1), dp(1), dp(1))
        themeRow.layoutParams = (themeRow.layoutParams as LinearLayout.LayoutParams).apply { topMargin = dp(2) }
        themeRow.getChildAt(0).layoutParams = LinearLayout.LayoutParams(dp(38), dp(27))
        for (i in 1 until themeRow.childCount) {
            themeRow.getChildAt(i).layoutParams = LinearLayout.LayoutParams(0, dp(27), 1f).apply { marginStart = dp(1) }
        }
        val bottomRow = root.getChildAt(root.childCount - 1) as LinearLayout
        for (i in 1 until bottomRow.childCount) {
            val lp = bottomRow.getChildAt(i).layoutParams as LinearLayout.LayoutParams
            lp.height = dp(34)
            bottomRow.getChildAt(i).layoutParams = lp
        }
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun rounded(color: Int, radius: Int, stroke: Int = Color.TRANSPARENT): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat(); if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke) }

    private fun modeButton(name: String): TextView = TextView(this).apply {
        text = name; textSize = 13f; gravity = Gravity.CENTER
        setOnClickListener {
            if (mode == "局域网" && name != "局域网") lan.disconnect()
            gameEpoch++
            stopPondering()
            aiThinking = false
            board.setThinking(false)
            mode = name
            if (name == "局域网") {
                setLanCollapsed(false)
                lanRoleChosen = false
            }
            board.isEnabled = name != "局域网"
            awaitingUndoReply = false
            board.localSide = if (name == "同机双人") 0 else 1
            game.reset(); board.invalidate()
            updateModeUi(); updateStatus()
            startPondering()
        }
    }

    private fun difficultyButton(level: Int, name: String): TextView = TextView(this).apply {
        text = name; textSize = 12f; gravity = Gravity.CENTER
        setOnClickListener {
            aiDifficulty = level
            if (level == 6) startPondering() else stopPondering()
            for (i in 0 until difficultyRow.childCount) {
                val child = difficultyRow.getChildAt(i) as TextView
                val selected = i + 1 == aiDifficulty
                child.setTextColor(if (selected) themes[selectedTheme].accent else themes[selectedTheme].muted)
                child.background = rounded(if (selected) themes[selectedTheme].panel else Color.TRANSPARENT, 9)
            }
        }
    }

    private fun themeButton(index: Int, theme: ChessTheme): TextView = TextView(this).apply {
        text = theme.name; textSize = 10f; gravity = Gravity.CENTER
        setOnClickListener { selectedTheme = index; applyTheme() }
    }

    private fun actionButton(textValue: String, primary: Boolean, action: () -> Unit): Button =
        Button(this).apply {
            text = textValue; textSize = 13f; isAllCaps = false
            setPadding(dp(6), 0, dp(6), 0)
            setOnClickListener { action() }
            tag = if (primary) "primary" else "secondary"
        }

    private fun applyTheme() {
        val t = themes[selectedTheme]
        window.statusBarColor = t.bg
        window.navigationBarColor = t.bg
        window.decorView.systemUiVisibility = if (selectedTheme == 5) 0 else
            (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
        root.setBackgroundColor(t.bg)
        title.setTextColor(t.text); subtitle.setTextColor(t.muted); headerMark.setTextColor(t.accent)
        statusCard.background = rounded(t.panel, 16)
        modeInfo.setTextColor(t.accent); status.setTextColor(t.text)
        refreshPlayerStrip()
        boardFrame.background = rounded(t.panel, 18)
        modeRow.background = rounded(t.panel, 13)
        difficultyRow.background = rounded(t.panel, 11)
        themeRow.background = rounded(t.panel, 10)
        lanPanel.background = rounded(t.panel, 12)
        lanHeader.background = rounded(t.panel, 10)
        lanToggle.setTextColor(t.accent)
        lanContent.setBackgroundColor(Color.TRANSPARENT)
        ip.setTextColor(t.text); ip.setHintTextColor(t.muted); ip.background = rounded(t.bg, 10, t.muted)
        bottomLabel.setTextColor(t.muted)
        for (i in 0 until modeRow.childCount) {
            val child = modeRow.getChildAt(i) as TextView
            val selected = child.text.toString() == mode
            child.setTextColor(if (selected) t.panel else t.muted)
            child.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            child.background = rounded(if (selected) t.accent else Color.TRANSPARENT, 10)
        }
        for (i in 0 until difficultyRow.childCount) {
            val child = difficultyRow.getChildAt(i) as TextView
            val selected = i + 1 == aiDifficulty
            child.setTextColor(if (selected) t.accent else t.muted)
            child.background = rounded(if (selected) t.panel else Color.TRANSPARENT, 9)
        }
        for (i in 0 until themeRow.childCount) {
            val child = themeRow.getChildAt(i) as TextView
            if (i > 0) {
                val selected = i - 1 == selectedTheme
                child.setTextColor(if (selected) t.accent else t.muted)
                child.background = rounded(if (selected) t.bg else Color.TRANSPARENT, 8, if (selected) t.accent else Color.TRANSPARENT)
            } else child.setTextColor(t.muted)
        }
        fun styleLanButtons(parent: LinearLayout) {
            for (i in 0 until parent.childCount) {
                val child = parent.getChildAt(i)
                if (child is Button) {
                    val primary = child.tag == "primary"
                    child.setTextColor(if (primary) t.panel else t.text)
                    child.background = rounded(if (primary) t.accent else t.bg, 10, if (primary) Color.TRANSPARENT else t.muted)
                } else if (child is LinearLayout) styleLanButtons(child)
            }
        }
        styleLanButtons(lanContent)
        for (i in 0 until roomList.childCount) {
            val child = roomList.getChildAt(i) as? Button ?: continue
            child.setTextColor(t.text)
            child.background = rounded(t.bg, 9, t.muted)
        }
        val restart = (root.getChildAt(root.childCount - 1) as LinearLayout).getChildAt(1) as Button
        restart.setTextColor(t.text); restart.background = rounded(t.panel, 10, t.muted)
        undoButton.setTextColor(t.text); undoButton.background = rounded(t.panel, 10, t.muted)
        board.setPalette(t.boardTop, t.boardBottom, t.grid, t.border, t.pieceTop, t.pieceBottom, t.pieceEdge, t.hint, t.accent)
        board.invalidate()
    }

    private fun showUndoRequest() {
        AlertDialog.Builder(this)
            .setTitle("悔棋申请")
            .setMessage("对方请求撤销上一手棋，是否同意？")
            .setPositiveButton("同意") { _, _ ->
                val ok = game.undoLast()
                lan.respondUndo(ok)
                board.isEnabled = true
                if (ok) { board.invalidate(); status.text = "已同意悔棋" }
            }
            .setNegativeButton("拒绝") { _, _ -> lan.respondUndo(false); board.isEnabled = true; status.text = "已拒绝悔棋申请" }
            .setOnCancelListener { lan.respondUndo(false); board.isEnabled = true }
            .show()
    }

    private fun updateModeUi() {
        modeInfo.text = when (mode) {
            "人机" -> "人机对弈  ·  你执红方"
            "局域网" -> if (!lanRoleChosen) "局域网联机  ·  选择创建或加入房间" else
                "局域网联机  ·  你执${if (board.localSide == 1) "红方" else "黑方"}"
            else -> "同设备双人  ·  双方轮流操作"
        }
        refreshPlayerStrip()
        difficultyRow.visibility = if (mode == "人机") View.VISIBLE else View.GONE
        undoButton.isEnabled = !awaitingUndoReply && !aiThinking
        lanPanel.visibility = if (mode == "局域网") View.VISIBLE else View.GONE
        for (i in 0 until modeRow.childCount) {
            val child = modeRow.getChildAt(i) as TextView
            val selected = child.text.toString() == mode
            val t = themes[selectedTheme]
            child.setTextColor(if (selected) t.panel else t.muted)
            child.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            child.background = rounded(if (selected) t.accent else Color.TRANSPARENT, 10)
        }
    }

    private fun refreshPlayerStrip() {
        val t = themes[selectedTheme]
        val redLabel: String
        val blackLabel: String
        when (mode) {
            "人机" -> { redLabel = "红方  ·  你"; blackLabel = "黑方  ·  电脑" }
            "局域网" -> {
                if (!lanRoleChosen) {
                    redLabel = "红方"
                    blackLabel = "黑方"
                } else {
                    redLabel = if (board.localSide == 1) "红方  ·  你" else "红方  ·  对手"
                    blackLabel = if (board.localSide == -1) "黑方  ·  你" else "黑方  ·  对手"
                }
            }
            else -> { redLabel = "红方  ·  玩家一"; blackLabel = "黑方  ·  玩家二" }
        }
        redPlayer.text = redLabel
        blackPlayer.text = blackLabel
        val redActive = game.redTurn && !game.finished
        redPlayer.setTextColor(if (redActive) t.panel else t.muted)
        blackPlayer.setTextColor(if (!redActive && !game.finished) t.panel else t.muted)
        redPlayer.background = rounded(if (redActive) t.accent else t.bg, 9)
        blackPlayer.background = rounded(if (!redActive && !game.finished) t.accent else t.bg, 9)
        redPlayer.alpha = if (redActive || game.finished) 1f else .78f
        blackPlayer.alpha = if (!redActive || game.finished) 1f else .78f
    }

    private fun updateStatus() {
        refreshPlayerStrip()
        status.text = game.message
        status.animate().cancel(); status.alpha = .7f
        status.animate().alpha(1f).setDuration(160).start()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + .5f).toInt()

    override fun onDestroy() {
        gameEpoch++
        stopPondering()
        lan.close()
        super.onDestroy()
    }
}
