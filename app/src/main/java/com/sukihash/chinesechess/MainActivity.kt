package com.sukihash.chinesechess

import android.app.Activity
import android.app.AlertDialog
import android.content.res.Configuration
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.CheckBox
import kotlin.random.Random
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.util.Log
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

private data class ChessTheme(
    val name: String, val bg: Int, val panel: Int, val accent: Int, val muted: Int,
    val text: Int, val boardTop: Int, val boardBottom: Int, val grid: Int, val border: Int,
    val pieceTop: Int, val pieceBottom: Int, val pieceEdge: Int, val hint: Int
)

class MainActivity : Activity() {
    private val game = XiangqiGame()
    private lateinit var root: FrameLayout
    private lateinit var wallpaperView: ImageView
    private lateinit var bottomNavigation: LinearLayout
    private lateinit var homePage: ScrollView
    private lateinit var homeContent: LinearLayout
    private lateinit var gamePage: LinearLayout
    private lateinit var settingsPage: LinearLayout
    private lateinit var aboutPage: LinearLayout
    private lateinit var gameBody: LinearLayout
    private lateinit var gameSidePanel: LinearLayout
    private lateinit var boardFrame: LinearLayout
    private lateinit var board: BoardView
    private lateinit var status: TextView
    private lateinit var modeInfo: TextView
    private lateinit var homeStatus: TextView
    private lateinit var homeTitle: TextView
    private lateinit var subtitle: TextView
    private lateinit var headerMark: TextView
    private lateinit var christmasBanner: LinearLayout
    private lateinit var snowToggle: CheckBox
    private lateinit var snowOverlay: ChristmasSnowView
    private lateinit var christmasDecor: ChristmasDecorView
    private lateinit var modeRow: LinearLayout
    private lateinit var difficultyRow: LinearLayout
    private lateinit var themeRow: LinearLayout
    private lateinit var lanPanel: LinearLayout
    private lateinit var lanContent: LinearLayout
    private lateinit var roomList: LinearLayout
    private lateinit var lanToggle: TextView
    private lateinit var ip: EditText
    private lateinit var undoButton: Button
    private lateinit var restartButton: Button
    private lateinit var hintButton: Button
    private lateinit var startButton: Button
    private var lanCollapsed = true
    private var awaitingUndoReply = false
    private var aiThinking = false
    private var gameEpoch = 0L
    @Volatile private var ponderEpoch = 0L
    @Volatile private var hintEpoch = 0L
    @Volatile private var hintThinking = false
    @Volatile private var ponderThread: Thread? = null
    private val ponderResults = ConcurrentHashMap<Move, Move>()
    private var lanRoleChosen = false
    private var aiDifficulty = 2
    private var aiEngine = "builtin"
    private var pikafishEngine: PikafishEngine? = null
    private var selectedTheme = 0
    private var snowEnabled = false
    private var immersiveMode = false
    private var bannerTapCount = 0
    private var mode = "人机"
    private val main = Handler(Looper.getMainLooper())
    private val themes = listOf(
        ChessTheme("奶油", Color.rgb(250,247,239), Color.rgb(255,255,255), Color.rgb(190,125,65), Color.rgb(119,119,112), Color.rgb(48,51,48), Color.rgb(248,225,184), Color.rgb(224,184,126), Color.rgb(112,75,43), Color.rgb(151,104,62), Color.rgb(255,250,232), Color.rgb(222,192,143), Color.rgb(145,100,58), Color.rgb(53,151,111)),
        ChessTheme("青绿", Color.rgb(235,246,240), Color.rgb(255,255,255), Color.rgb(42,133,103), Color.rgb(104,128,116), Color.rgb(35,57,48), Color.rgb(229,224,177), Color.rgb(193,205,145), Color.rgb(75,103,69), Color.rgb(103,130,79), Color.rgb(255,249,222), Color.rgb(218,207,153), Color.rgb(130,119,76), Color.rgb(42,145,104)),
        ChessTheme("晴空", Color.rgb(237,245,253), Color.rgb(255,255,255), Color.rgb(55,119,185), Color.rgb(108,126,145), Color.rgb(38,55,75), Color.rgb(241,222,181), Color.rgb(214,183,139), Color.rgb(91,91,107), Color.rgb(117,116,135), Color.rgb(255,251,235), Color.rgb(222,203,171), Color.rgb(133,117,92), Color.rgb(47,133,190)),
        ChessTheme("薰衣草", Color.rgb(246,241,251), Color.rgb(255,255,255), Color.rgb(130,98,174), Color.rgb(130,119,143), Color.rgb(57,48,69), Color.rgb(239,220,185), Color.rgb(211,181,157), Color.rgb(104,79,111), Color.rgb(133,103,137), Color.rgb(255,249,238), Color.rgb(222,199,181), Color.rgb(133,105,111), Color.rgb(126,99,177)),
        ChessTheme("暖橙", Color.rgb(252,242,232), Color.rgb(255,255,255), Color.rgb(204,111,57), Color.rgb(145,119,103), Color.rgb(67,48,37), Color.rgb(249,220,175), Color.rgb(225,178,125), Color.rgb(119,73,47), Color.rgb(157,95,57), Color.rgb(255,249,232), Color.rgb(227,194,151), Color.rgb(147,101,64), Color.rgb(196,111,57)),
        ChessTheme("夜色", Color.rgb(24,31,39), Color.rgb(36,47,57), Color.rgb(106,174,190), Color.rgb(164,178,188), Color.rgb(239,244,246), Color.rgb(218,190,145), Color.rgb(177,139,99), Color.rgb(77,61,49), Color.rgb(117,88,64), Color.rgb(248,235,207), Color.rgb(211,177,126), Color.rgb(130,83,43), Color.rgb(73,177,142)),
        ChessTheme("圣诞", Color.rgb(234,243,239), Color.rgb(250,253,250), Color.rgb(181,76,66), Color.rgb(102,128,115), Color.rgb(39,70,57), Color.rgb(244,226,195), Color.rgb(218,190,148), Color.rgb(105,88,68), Color.rgb(176,143,99), Color.rgb(255,251,235), Color.rgb(224,199,158), Color.rgb(139,101,64), Color.rgb(53,151,111))
    )

    private val lan: LanManager by lazy { LanManager({ m, sequence, expectedHash ->
        val latch = CountDownLatch(1)
        var accepted = false
        main.post {
            try {
                if (mode != "局域网") {
                    Log.w("XiangqiLAN", "discard incoming move outside LAN mode: $m")
                } else if (game.play(m)) {
                    val actualHash = game.positionHash()
                    if (actualHash == expectedHash) {
                        board.animateLastMove()
                        updateStatus()
                        accepted = true
                    } else {
                        Log.e("XiangqiLAN", "position hash mismatch at move $sequence expected=$expectedHash actual=$actualHash")
                        board.isEnabled = false
                        lan.failSynchronization("局面校验失败（第 $sequence 步），已停止对局，请重新连接")
                    }
                } else {
                    Log.e("XiangqiLAN", "rejected incoming move: $m redTurn=${game.redTurn}")
                    status.text = "收到不合法棋步，棋局可能不同步，请重新连接"
                    board.isEnabled = false
                    lan.failSynchronization("收到不合法棋步，已停止对局，请重新连接")
                }
            } catch (e: Exception) {
                Log.e("XiangqiLAN", "failed to apply incoming move: $m", e)
                status.text = "处理对方棋步失败：${e.message ?: "未知错误"}"
                board.isEnabled = false
                lan.failSynchronization("处理对方棋步失败，已停止对局，请重新连接")
            } finally {
                latch.countDown()
            }
        }
        if (!latch.await(30, TimeUnit.SECONDS)) {
            Log.e("XiangqiLAN", "timed out applying incoming move: sequence=$sequence move=$m")
            false
        } else accepted
    }, { s -> main.post {
        Log.i("XiangqiLAN", "status: $s")
        status.text = s
        if (s == "局域网已连接" || s.startsWith("等待对手连接") || s.startsWith("正在连接")) {
            LanKeepAliveService.update(this@MainActivity, s)
        }
        when {
            s == "局域网已连接" -> {
                board.isEnabled = true
                homeStatus.text = "局域网已连接，可以开始对局"
            }
            s.startsWith("等待对手连接") || s.startsWith("正在连接") -> board.isEnabled = false
            s.contains("失败") || s.contains("断开") || s.contains("异常") || s.contains("格式错误") || s.contains("关闭连接") || s.startsWith("心跳超时") -> {
                LanKeepAliveService.stop(this@MainActivity)
                awaitingUndoReply = false
                board.isEnabled = false
                undoButton.isEnabled = true
                if (mode == "局域网") modeInfo.text = "局域网联机 · 连接已断开"
                homeStatus.text = s
            }
        }
    } }, {
        main.post { showUndoRequest() }
    }, { accepted -> main.post {
        awaitingUndoReply = false
        if (accepted) {
            if (game.undoLast()) {
                board.invalidate()
                status.text = "对方同意悔棋"
                board.isEnabled = true
            } else {
                board.isEnabled = false
                lan.failSynchronization("悔棋状态不一致，已停止对局，请重新连接")
            }
        } else {
            status.text = "对方拒绝了悔棋"
            board.isEnabled = lan.isConnected()
        }
        undoButton.isEnabled = true
    } }, { room -> main.post { addRoomItem(room) } }, {
        val latch = CountDownLatch(1)
        var snapshot: Pair<List<Move>, Long>? = null
        main.post {
            try { snapshot = game.exportReplayMoves() to game.positionHash() }
            finally { latch.countDown() }
        }
        if (!latch.await(5, TimeUnit.SECONDS)) throw IllegalStateException("读取棋局超时")
        snapshot ?: throw IllegalStateException("无法读取棋局")
    }, { moves, expectedHash ->
        val latch = CountDownLatch(1)
        var restored = false
        main.post {
            try {
                restored = game.restoreReplayMoves(moves) && game.positionHash() == expectedHash
                if (restored) {
                    board.invalidate()
                    updateStatus()
                }
            } finally { latch.countDown() }
        }
        latch.await(5, TimeUnit.SECONDS) && restored
    }) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appearancePrefs = getSharedPreferences("appearance", MODE_PRIVATE)
        selectedTheme = appearancePrefs.getInt("selected_theme", 0).coerceIn(0, themes.lastIndex)
        snowEnabled = appearancePrefs.getBoolean("christmas_snow", true)
        immersiveMode = appearancePrefs.getBoolean("immersive_mode", false)
        aiEngine = getSharedPreferences("engine", MODE_PRIVATE).getString("selected_engine", "builtin") ?: "builtin"
        if (aiEngine == "pikafish" && !isPikafishAvailable()) aiEngine = "builtin"
        buildHomePage()
        buildGamePage()
        // Establish a single visible page before the first frame is drawn.
        homePage.visibility = View.VISIBLE
        gamePage.visibility = View.GONE
        root = FrameLayout(this).apply {
            setBackgroundColor(themes[selectedTheme].bg)
            christmasDecor = ChristmasDecorView(this@MainActivity).apply {
                visibility = View.GONE
                isClickable = false
                isFocusable = false
            }
            wallpaperView = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                isClickable = false
                isFocusable = false
            }
            addView(wallpaperView, FrameLayout.LayoutParams(-1, -1))
            addView(christmasDecor, FrameLayout.LayoutParams(-1, -1))
            snowOverlay = ChristmasSnowView(this@MainActivity).apply {
                visibility = View.GONE
                isClickable = false
                isFocusable = false
            }
            // Snow sits between the background artwork and page content so it never covers controls.
            addView(snowOverlay, FrameLayout.LayoutParams(-1, -1))
            addView(homePage, FrameLayout.LayoutParams(-1, -1))
            addView(gamePage, FrameLayout.LayoutParams(-1, -1))
            settingsPage = buildSettingsPage().apply { visibility = View.GONE }
            addView(settingsPage, FrameLayout.LayoutParams(-1, -1))
            aboutPage = buildAboutPage().apply { visibility = View.GONE }
            addView(aboutPage, FrameLayout.LayoutParams(-1, -1))
            bottomNavigation = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                val floating = getSharedPreferences("appearance", MODE_PRIVATE).getBoolean("floating_bottom_bar", true)
                setPadding(dp(10), dp(3), dp(10), dp(4))
                background = GradientDrawable().apply {
                    setColor(Color.argb(248, 250, 252, 249))
                    cornerRadius = dp(if (floating) 30 else 0).toFloat()
                    if (floating) setStroke(dp(1), Color.rgb(214, 226, 218))
                }
                elevation = if (floating) dp(9).toFloat() else 0f
                addView(navItem("首页", "⌂", true) { showHomePage() }, LinearLayout.LayoutParams(0, dp(46), 1f))
                addView(navItem("设置", "⚙", false) { showSettingsPage() }, LinearLayout.LayoutParams(0, dp(46), 1f))
            }
            val floatingNav = getSharedPreferences("appearance", MODE_PRIVATE).getBoolean("floating_bottom_bar", true)
            val navParams = FrameLayout.LayoutParams(-1, dp(54), Gravity.BOTTOM).apply {
                if (floatingNav) {
                    leftMargin = dp(34)
                    rightMargin = dp(34)
                    bottomMargin = dp(10)
                }
            }
            addView(bottomNavigation, navParams)
        }
        setContentView(root)
        showHomePage()
        applyAdaptiveLayout()
        applyTheme()
        applyWallpaper()
        updateModeUi()
        updateDifficultyUi()
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (::aboutPage.isInitialized && aboutPage.visibility == View.VISIBLE) {
            showSettingsPage()
        } else if (::gamePage.isInitialized && gamePage.visibility == View.VISIBLE) {
            confirmExitGame()
        } else {
            super.onBackPressed()
        }
    }

    private fun buildHomePage() {
        homeContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        homePage = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(0, 0, 0, dp(76))
            clipToPadding = false
            addView(homeContent, FrameLayout.LayoutParams(-1, -2))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        homeTitle = label("中国象棋", 30f, Color.BLACK, true).apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL }
        subtitle = label("CHINESE CHESS  ·  STRATEGY", 10f, Color.GRAY, false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            letterSpacing = .12f
        }
        titleBox.addView(homeTitle)
        titleBox.addView(subtitle)
        header.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
        headerMark = label("♟", 34f, Color.BLACK, true)
        header.addView(headerMark)
        homeContent.addView(header)
        headerMark.apply {
            background = rounded(Color.rgb(250, 253, 250), 12, Color.rgb(220, 231, 223))
            setPadding(dp(10), dp(7), dp(10), dp(7))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                animate().cancel()
                scaleX = 1f; scaleY = 1f; rotation = 0f
                animate().scaleX(1.18f).scaleY(1.18f).rotationBy(18f)
                    .setDuration(170).withEndAction {
                        animate().scaleX(1f).scaleY(1f).rotation(0f).setDuration(220).start()
                    }.start()
                bannerTapCount++
                if (bannerTapCount >= 5) {
                    bannerTapCount = 0
                    snowEnabled = true
                    snowToggle.isChecked = true
                    Toast.makeText(this@MainActivity, "叮！发现冬日隐藏彩蛋 ❄", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@MainActivity, "✦", Toast.LENGTH_SHORT).show()
                }
            }
        }

        christmasBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(17), dp(10), dp(10), dp(10))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(39, 91, 68), Color.rgb(20, 58, 47))
            ).apply { cornerRadius = dp(18).toFloat() }
        }
        val bannerText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bannerText.addView(label("WINTER  ·  2026", 10f, Color.rgb(226, 199, 137), true).apply {
            letterSpacing = .16f
        })
        bannerText.addView(label("冬日棋局", 25f, Color.rgb(255, 246, 222), true).apply {
            setPadding(0, dp(3), 0, 0)
        })
        bannerText.addView(label("愿每一局都有好棋，也有好心情", 11f, Color.rgb(225, 237, 222), false).apply {
            setPadding(0, dp(4), 0, 0)
        })
        christmasBanner.addView(bannerText, LinearLayout.LayoutParams(0, -2, 1f))
        val treeIllustration = ImageView(this).apply {
            setImageResource(R.drawable.christmas_tree)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "圣诞树插画"
        }
        christmasBanner.addView(treeIllustration, LinearLayout.LayoutParams(dp(104), dp(116)))
        homeContent.addView(christmasBanner, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })

        snowToggle = CheckBox(this).apply {
            text = "开启飘雪效果"
            textSize = 13f
            setTextColor(Color.rgb(247, 241, 222))
            buttonTintList = android.content.res.ColorStateList.valueOf(Color.rgb(190, 70, 60))
            isChecked = snowEnabled
            setOnCheckedChangeListener { _, checked ->
                snowEnabled = checked
                getSharedPreferences("appearance", MODE_PRIVATE).edit()
                    .putBoolean("christmas_snow", checked).apply()
                snowOverlay.visibility = if (checked && selectedTheme == 6) View.VISIBLE else View.GONE
                if (checked && selectedTheme == 6) snowOverlay.startSnow() else snowOverlay.stopSnow()
            }
        }
        homeContent.addView(snowToggle, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(4)
            leftMargin = dp(4)
        })

        homeContent.addView(sectionLabel("对局模式"), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(28)
            bottomMargin = dp(8)
        })
        modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        listOf("人机", "局域网", "同机双人").forEach { name ->
            modeRow.addView(modeButton(name), LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            })
        }
        homeContent.addView(modeRow, LinearLayout.LayoutParams(-1, -2))

        homeContent.addView(sectionLabel("AI 难度"), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(22)
            bottomMargin = dp(8)
        })
        difficultyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        listOf("简单", "普通", "困难", "专家", "大师", "极限", "宗师").forEachIndexed { index, name ->
            difficultyRow.addView(difficultyButton(index + 1, name), LinearLayout.LayoutParams(0, dp(38), 1f))
        }
        homeContent.addView(difficultyRow, LinearLayout.LayoutParams(-1, -2))

        homeContent.addView(sectionLabel("棋盘主题"), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(22)
            bottomMargin = dp(8)
        })
        themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(4), dp(3), dp(4))
        }
        themes.forEachIndexed { index, theme ->
            themeRow.addView(themeButton(index, theme), LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            })
        }
        homeContent.addView(themeRow, LinearLayout.LayoutParams(-1, -2))
        homeContent.getChildAt(homeContent.childCount - 2).visibility = View.GONE
        themeRow.visibility = View.GONE

        lanPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(10))
        }
        val lanHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        lanHeader.addView(label("局域网连接", 14f, Color.GRAY, true), LinearLayout.LayoutParams(0, dp(38), 1f))
        lanToggle = label("展开  ▾", 12f, Color.GRAY, true).apply {
            setOnClickListener { setLanCollapsed(!lanCollapsed) }
            setPadding(dp(10), 0, dp(4), 0)
        }
        lanHeader.addView(lanToggle)
        lanPanel.addView(lanHeader)
        lanContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(4), dp(2), dp(2))
        }
        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        searchRow.addView(actionButton("搜索局域网房间", true) {
            roomList.removeAllViews()
            homeStatus.text = "正在搜索局域网房间…"
            lan.searchRooms()
        }, LinearLayout.LayoutParams(-1, dp(42)))
        lanContent.addView(searchRow)
        roomList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lanContent.addView(roomList, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        ip = EditText(this).apply {
            hint = "输入 6 位房间码，或房主 IP:端口"
            setSingleLine(true)
            textSize = 14f
            setPadding(dp(12), 0, dp(12), 0)
        }
        lanContent.addView(ip, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(6) })
        val netRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        netRow.addView(actionButton("创建房间", false) {
            mode = "局域网"
            lanRoleChosen = true
            board.localSide = 1
            board.isEnabled = false
            game.reset()
            board.invalidate()
            updateModeUi()
            status.text = "正在创建房间… · 你执红方"
            LanKeepAliveService.start(this@MainActivity)
            lan.host()
            showGamePage()
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(5) })
        netRow.addView(actionButton("手动加入", false) {
            mode = "局域网"
            lanRoleChosen = true
            board.localSide = -1
            board.isEnabled = false
            game.reset()
            board.invalidate()
            updateModeUi()
            status.text = "正在连接房间 · 你执黑方…"
            LanKeepAliveService.start(this@MainActivity)
            lan.connect(ip.text.toString().trim())
            showGamePage()
        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(5) })
        lanContent.addView(netRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        lanPanel.addView(lanContent)
        homeContent.addView(lanPanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        setLanCollapsed(true)

        homeStatus = label("选择模式和难度，然后开始对局", 12f, Color.GRAY, false).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(4))
        }
        homeContent.addView(homeStatus, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        startButton = actionButton("开始对局", true) {
            if (mode == "局域网") {
                if (!lanRoleChosen) {
                    homeStatus.text = "请先创建房间或加入已有房间"
                    setLanCollapsed(false)
                    return@actionButton
                }
            } else {
                gameEpoch++
                cancelHint()
                stopPondering()
                game.reset()
                board.localSide = if (mode == "同机双人") 0 else 1
                board.isEnabled = true
                board.invalidate()
                updateStatus()
            }
            showGamePage()
            startPondering()
        }
        homeContent.addView(startButton, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(12) })
    }

    private fun buildGamePage() {
        gamePage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(6))
        }
        val backButton = actionButton("‹", false) { confirmExitGame() }.apply {
            textSize = 28f
            setPadding(0, 0, 0, dp(3))
        }
        header.addView(backButton, LinearLayout.LayoutParams(dp(46), dp(42)))
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(4), 0)
        }
        modeInfo = label("人机对弈 · 你执红方", 11f, Color.GRAY, true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }
        status = label("红方先行", 17f, Color.BLACK, true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }
        info.addView(modeInfo)
        info.addView(status)
        header.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        gamePage.addView(header, LinearLayout.LayoutParams(-1, -2))

        gameBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        boardFrame = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        board = BoardView(this, game) { move ->
            cancelHint()
            if (mode == "局域网" && !lan.send(move, game.positionHash())) {
                val rolledBack = game.undoLast()
                board.invalidate()
                board.isEnabled = false
                val failureMessage = if (rolledBack) {
                    "棋步发送失败，已撤销本地走棋。连接已中断，请重新连接"
                } else {
                    "棋步发送失败，棋局状态无法确认，请重新连接"
                }
                status.text = failureMessage
                modeInfo.text = "局域网联机 · 连接已断开"
                homeStatus.text = failureMessage
                Log.e("XiangqiLAN", "failed to send local move; rollback=$rolledBack move=$move")
                return@BoardView
            }
            board.animateLastMove()
            updateStatus()
            if (mode == "人机" && !game.redTurn && !game.finished) {
                val predictedReply = if (aiDifficulty >= 6) ponderResults.remove(move) else null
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
                    val ai = try {
                        if (aiEngine == "pikafish") {
                            val engine = pikafishEngine ?: PikafishEngine(applicationContext).also { pikafishEngine = it }
                            engine.chooseMove(analysisPosition, searchLevel) { message ->
                                main.post {
                                    if (searchEpoch == gameEpoch && aiThinking) status.text = message
                                }
                            }
                        } else {
                            analysisPosition.chooseAiMove(searchLevel, preferredMove = predictedReply)
                        }
                    } catch (e: Exception) {
                        Log.e("XiangqiAI", "AI search failed; falling back to built-in engine", e)
                        if (aiEngine == "pikafish") {
                            main.post {
                                if (searchEpoch == gameEpoch) Toast.makeText(this@MainActivity, "Pikafish 暂不可用，已改用自研引擎", Toast.LENGTH_LONG).show()
                            }
                            analysisPosition.chooseAiMove(searchLevel)
                        } else null
                    }
                    main.post {
                        if (searchEpoch != gameEpoch || mode != "人机" || isFinishing || isDestroyed) return@post
                        if (ai != null && !game.finished && !game.redTurn && game.play(ai)) {
                            board.animateLastMove()
                            if (aiDifficulty >= 6 && !game.finished) startPondering()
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
        gameBody.addView(boardFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        gameSidePanel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(4), dp(2), dp(2))
        }
        hintButton = actionButton("提示", true) { requestHint() }
        undoButton = actionButton("悔棋", false) {
            cancelHint()
            if (aiThinking) return@actionButton
            if (mode == "局域网") {
                if (!awaitingUndoReply) {
                    if (!lan.requestUndo()) {
                        status.text = "尚未连接到对手"
                        return@actionButton
                    }
                    awaitingUndoReply = true
                    undoButton.isEnabled = false
                    board.isEnabled = false
                    status.text = "已发送悔棋申请，等待对方回应…"
                }
            } else {
                val undoCount = if (mode == "人机" && game.redTurn) 2 else 1
                var changed = false
                repeat(undoCount) { if (game.undoLast()) changed = true }
                if (changed) {
                    board.invalidate()
                    updateStatus()
                    startPondering()
                } else status.text = "当前没有可悔棋的步骤"
            }
        }
        restartButton = actionButton("重新开始", false) {
            AlertDialog.Builder(this)
                .setTitle("重新开始对局？")
                .setMessage(if (mode == "局域网") "重新开始会断开当前联机房间，并重置棋局。" else "当前棋局进度将被清除，确定重新开始吗？")
                .setNegativeButton("取消", null)
                .setPositiveButton("重新开始") { _, _ -> restartGame() }
                .show()
        }
        gameSidePanel.addView(hintButton, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
            marginStart = dp(3); marginEnd = dp(3)
        })
        gameSidePanel.addView(undoButton, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
            marginStart = dp(3); marginEnd = dp(3)
        })
        gameSidePanel.addView(restartButton, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
            marginStart = dp(3); marginEnd = dp(3)
        })
        gameBody.addView(gameSidePanel, LinearLayout.LayoutParams(-1, dp(52)))
        gamePage.addView(gameBody, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun cancelHint() {
        hintEpoch++
        hintThinking = false
        if (::hintButton.isInitialized) hintButton.isEnabled = true
        if (::board.isInitialized) board.setHintMove(null)
    }

    private fun requestHint() {
        val sideToMove = if (game.redTurn) 1 else -1
        val hintEnabled = mode == "人机" ||
            (mode == "局域网" && BuildConfig.FLAVOR == "hintLan")
        val isLocalTurn = mode == "人机" && sideToMove == 1 ||
            mode == "局域网" && lan.isConnected() && sideToMove == board.localSide
        if (!hintEnabled || !isLocalTurn || game.finished || aiThinking || hintThinking) return
        cancelHint()
        hintThinking = true
        hintButton.isEnabled = false
        board.isEnabled = false
        status.text = "正在用最高强度计算本地提示…"
        val requestEpoch = hintEpoch
        val position = game.copyForAnalysis()
        val positionHash = position.positionHash()
        Thread {
            var result: Move? = null
            try {
                if (aiEngine == "pikafish") {
                    val engine = pikafishEngine ?: PikafishEngine(applicationContext).also { pikafishEngine = it }
                    result = engine.chooseMove(position, 7) { message ->
                        main.post {
                            if (requestEpoch == hintEpoch && hintThinking) status.text = message
                        }
                    }
                } else {
                    result = position.chooseAiMove(7, side = sideToMove)
                }
            } catch (e: Exception) {
                Log.e("XiangqiHint", "Hint search failed", e)
                if (aiEngine == "pikafish") {
                    result = try { position.chooseAiMove(7, side = sideToMove) } catch (fallback: Exception) {
                        Log.e("XiangqiHint", "Built-in hint fallback failed", fallback)
                        null
                    }
                }
            }
            main.post {
                if (requestEpoch != hintEpoch || !hintThinking || isFinishing || isDestroyed) return@post
                hintThinking = false
                hintButton.isEnabled = true
                val stillLocalTurn = if (mode == "局域网") {
                    lan.isConnected() && (if (game.redTurn) 1 else -1) == board.localSide
                } else mode == "人机" && game.redTurn
                board.isEnabled = if (mode == "局域网") stillLocalTurn && lan.isConnected() else true
                if (result != null && stillLocalTurn && !game.finished && game.positionHash() == positionHash) {
                    // Hint markers are rendered only by this device's BoardView.
                    // They are never sent through LanManager or included in snapshots.
                    board.setHintMove(result)
                    val from = "${'a' + result.fc}${9 - result.fr}"
                    val to = "${'a' + result.tc}${9 - result.tr}"
                    status.text = "本地提示：$from → $to（对方不可见）"
                } else {
                    status.text = "当前局面没有可用提示"
                }
            }
        }.apply { name = "Xiangqi-Hint-Search"; isDaemon = true }.start()
    }

    private fun restartGame() {
            gameEpoch++
            cancelHint()
            stopPondering()
            if (mode == "局域网") {
                lan.disconnect()
                LanKeepAliveService.stop(this@MainActivity)
                lanRoleChosen = false
                board.localSide = 1
                board.isEnabled = false
                awaitingUndoReply = false
                game.reset()
                board.invalidate()
                updateModeUi()
                showHomePage()
                homeStatus.text = "联机已结束，已重置棋局"
            } else {
                board.isEnabled = true
                game.reset()
                board.invalidate()
                updateStatus()
                startPondering()
            }
    }

    private fun confirmExitGame() {
        AlertDialog.Builder(this)
            .setTitle("退出当前对局？")
            .setMessage(if (mode == "局域网") "退出将断开当前联机连接。" else "返回主页不会删除已保存的设置。")
            .setNegativeButton("继续对局", null)
            .setPositiveButton("退出对局") { _, _ ->
                if (mode == "局域网") {
                    lan.disconnect()
                    lanRoleChosen = false
                    board.localSide = 1
                    board.isEnabled = false
                    awaitingUndoReply = false
                    homeStatus.text = "联机已结束"
                    updateModeUi()
                }
                gameEpoch++
                stopPondering()
                showHomePage()
            }
            .show()
    }

    private var activePage: View? = null

    /**
     * Cross-fades pages with a small directional slide. The navigation bar is
     * deliberately kept outside this transition so it remains visually stable.
     */
    private fun transitionToPage(target: View, pages: List<View>, direction: Float = 1f) {
        val current = activePage ?: pages.firstOrNull { it.visibility == View.VISIBLE }
        if (current === target && target.visibility == View.VISIBLE) return

        pages.forEach { page ->
            page.animate().cancel()
            if (page !== target) {
                page.visibility = View.GONE
                page.alpha = 1f
                page.translationX = 0f
            }
        }

        target.visibility = View.VISIBLE
        target.alpha = 0f
        target.translationX = dp(18) * direction
        target.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(230L)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
        activePage = target
    }

    private fun showHomePage() {
        transitionToPage(homePage, listOf(homePage, gamePage, settingsPage, aboutPage), -1f)
        if (::bottomNavigation.isInitialized) {
            bottomNavigation.visibility = View.VISIBLE
            updateBottomNavigation(false)
        }
        if (::christmasDecor.isInitialized) christmasDecor.visibility = if (selectedTheme == 6) View.VISIBLE else View.GONE
        applyTheme()
    }

    private fun showSettingsPage() {
        transitionToPage(settingsPage, listOf(homePage, gamePage, settingsPage, aboutPage))
        bottomNavigation.visibility = View.VISIBLE
        updateBottomNavigation(true)
    }

    private fun showAboutPage() {
        aboutPage.removeAllViews()
        aboutPage.addView(buildAboutPage(), FrameLayout.LayoutParams(-1, -1))
        transitionToPage(aboutPage, listOf(homePage, gamePage, settingsPage, aboutPage))
        bottomNavigation.visibility = View.VISIBLE
        updateBottomNavigation(true)
    }

    private fun selectAppIcon(icon: String) {
        val selectedAlias = if (icon == "miku") "MainActivityMiku" else "MainActivityClassic"
        val otherAlias = if (icon == "miku") "MainActivityClassic" else "MainActivityMiku"
        val flags = android.content.pm.PackageManager.DONT_KILL_APP
        packageManager.setComponentEnabledSetting(
            android.content.ComponentName(this, "$packageName.$selectedAlias"),
            android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            flags
        )
        packageManager.setComponentEnabledSetting(
            android.content.ComponentName(this, "$packageName.$otherAlias"),
            android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            flags
        )
        getSharedPreferences("appearance", MODE_PRIVATE).edit().putString("app_icon", icon).apply()
        Toast.makeText(this, "应用图标已切换，桌面可能需要片刻刷新", Toast.LENGTH_SHORT).show()
        if (::settingsPage.isInitialized) {
            settingsPage.removeAllViews()
            settingsPage.addView(buildSettingsPage(), FrameLayout.LayoutParams(-1, -1))
        }
    }

    private fun buildSettingsPage(): LinearLayout {
        val prefs = getSharedPreferences("appearance", MODE_PRIVATE)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
        }
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(8))
            addView(TextView(this@MainActivity).apply {
                text = "设置"
                textSize = 25f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(themes[selectedTheme].text)
            })
        }
        page.addView(header)
        val scroll = ScrollView(this).apply { clipToPadding = false }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(92))
        }
        fun section(title: String) {
            content.addView(TextView(this).apply {
                text = title
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(themes[selectedTheme].text)
                setPadding(dp(4), dp(14), dp(4), dp(8))
            })
        }
        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(5), dp(12), dp(8))
            background = rounded(themes[selectedTheme].panel, 18)
            val p = LinearLayout.LayoutParams(-1, -2)
            p.bottomMargin = dp(12)
            layoutParams = p
        }
        fun option(parent: LinearLayout, title: String, detail: String, action: () -> Unit) {
            parent.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(8), dp(11), dp(8), dp(11))
                isClickable = true
                isFocusable = true
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 14f
                    setTextColor(themes[selectedTheme].text)
                })
                addView(TextView(this@MainActivity).apply {
                    text = detail
                    textSize = 11f
                    setTextColor(themes[selectedTheme].muted)
                    setPadding(0, dp(3), 0, 0)
                })
                setOnClickListener { action() }
            })
        }

        section("AI 引擎")
        val engineCard = card()
        val pikafishAvailable = isPikafishAvailable()
        option(engineCard, "Pikafish 专业引擎", when {
            aiEngine == "pikafish" -> "✓ 当前使用 · 约 50 MB 棋力网络已内置，可离线运行"
            pikafishAvailable -> "ARM64 原生引擎 · 棋力网络已随 APK 内置"
            else -> if (Build.VERSION.SDK_INT < 29) "Pikafish 需要 Android 10 或更高版本" else "当前安装包未包含 ARM64 引擎，请使用 GitHub Actions 构建版本"
        }) {
            if (pikafishAvailable) selectAiEngine("pikafish")
            else AlertDialog.Builder(this)
                .setTitle("Pikafish 尚未打包")
                .setMessage("当前 APK 没有包含 ARM64 原生引擎。请安装仓库 GitHub Actions 构建出的版本。")
                .setPositiveButton("确定", null).show()
        }
        option(engineCard, "ChineseChess 自研引擎", if (aiEngine == "builtin") "✓ 当前使用 · Kotlin 搜索引擎" else "切换回应用内置引擎") {
            selectAiEngine("builtin")
        }
        option(engineCard, "第三方引擎许可", "查看 Pikafish 与 NNUE 网络的来源和使用限制") {
            AlertDialog.Builder(this).setTitle("Pikafish 开源许可")
                .setMessage("Pikafish 引擎代码采用 GNU GPL v3。集成分发时须提供对应源码、许可证及修改内容。\n\n官方 NNUE 网络另有独立许可：仅限合法用途，未经许可不得用于商业用途。\n\n源码：https://github.com/official-pikafish/Pikafish\n网络：https://github.com/official-pikafish/Networks")
                .setPositiveButton("确定", null).show()
        }
        content.addView(engineCard)

        section("主题与外观")
        val themeCard = card()
        themes.forEachIndexed { index, theme ->
            option(themeCard, theme.name, if (selectedTheme == index) "✓ 当前使用" else "应用配色") {
                prefs.edit().putInt("selected_theme", index).apply()
                selectedTheme = index
                applyTheme()
                applyWallpaper()
                applyBoardImage()
                settingsPage.removeAllViews()
                settingsPage.addView(buildSettingsPage(), FrameLayout.LayoutParams(-1, -1))
            }
        }
        content.addView(themeCard)

        section("应用图标")
        val iconCard = card()
        val selectedAppIcon = prefs.getString("app_icon", "classic") ?: "classic"
        option(iconCard, "经典象棋", if (selectedAppIcon == "classic") "✓ 当前使用 · 深绿棋盘与红色帅棋" else "传统中式棋盘风格") {
            selectAppIcon("classic")
        }
        option(iconCard, "初音未来", if (selectedAppIcon == "miku") "✓ 当前使用 · 青绿色 Miku 主题" else "青绿色双马尾主题图标") {
            selectAppIcon("miku")
        }
        content.addView(iconCard)

        section("棋盘材质")
        val materialCard = card()
        listOf("云杉木", "浅橡木", "胡桃木").forEach { material ->
            option(materialCard, material, if ((prefs.getString("board_material", "云杉木") ?: "云杉木") == material) "✓ 当前使用" else "木纹与底色") {
                prefs.edit().putString("board_material", material).apply()
                AlertDialog.Builder(this).setTitle("棋盘材质").setMessage("材质选项已保存，材质渲染将在下一步接入。").setPositiveButton("确定", null).show()
            }
        }
        content.addView(materialCard)

        section("背景壁纸")
        val wallpaperCard = card()
        option(wallpaperCard, "从相册选择图片", "图片会铺在整个应用背景下方") {
            val intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(android.content.Intent.CATEGORY_OPENABLE)
                type = "image/*"
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(intent, 4102)
        }
        option(wallpaperCard, "恢复默认背景", "移除自定义图片") {
            prefs.edit().remove("wallpaper_uri").apply()
            applyWallpaper()
        }
        wallpaperCard.addView(TextView(this).apply {
            text = "壁纸显示强度"
            textSize = 12f
            setTextColor(themes[selectedTheme].muted)
            setPadding(dp(8), dp(8), dp(8), 0)
        })
        wallpaperCard.addView(android.widget.SeekBar(this).apply {
            max = 85
            progress = (prefs.getInt("wallpaper_opacity", 100) - 15).coerceIn(0, 85)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        prefs.edit().putInt("wallpaper_opacity", progress + 15).apply()
                        applyWallpaper()
                    }
                }
                override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
            })
        })
        content.addView(wallpaperCard)

        section("棋盘外观")
        val boardImageCard = card()
        option(boardImageCard, "从相册选择棋盘图片", "自动从图片中央裁剪为 1:1，再铺到棋盘底板") {
            val intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(android.content.Intent.CATEGORY_OPENABLE)
                type = "image/*"
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(intent, 4103)
        }
        option(boardImageCard, "恢复主题默认棋盘", "移除自定义图片；圣诞主题会恢复圣诞棋盘") {
            prefs.edit().remove("board_image_uri").remove("board_image_path").apply()
            java.io.File(filesDir, "board-image").delete()
            applyBoardImage()
        }
        boardImageCard.addView(CheckBox(this).apply {
            text = "显示棋盘格线"
            textSize = 14f
            setTextColor(themes[selectedTheme].text)
            isChecked = prefs.getBoolean("board_grid_visible", true)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("board_grid_visible", checked).apply()
                board.setGridVisible(checked)
            }
        })
        content.addView(boardImageCard)

        section("导航栏")
        val navCard = card()
        navCard.addView(CheckBox(this).apply {
            text = "使用悬浮式底栏"
            textSize = 14f
            setTextColor(themes[selectedTheme].text)
            isChecked = prefs.getBoolean("floating_bottom_bar", true)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("floating_bottom_bar", checked).apply()
                recreate()
            }
        })
        content.addView(navCard)

        section("显示与沉浸")
        val displayCard = card()
        displayCard.addView(CheckBox(this).apply {
            text = "隐藏系统状态栏和导航栏"
            textSize = 14f
            setTextColor(themes[selectedTheme].text)
            isChecked = immersiveMode
            setOnCheckedChangeListener { _, checked ->
                immersiveMode = checked
                prefs.edit().putBoolean("immersive_mode", checked).apply()
                applySystemBars()
            }
        })
        displayCard.addView(TextView(this).apply {
            text = "开启后使用沉浸式全屏；从屏幕边缘滑动可临时呼出系统栏。"
            textSize = 11f
            setTextColor(themes[selectedTheme].muted)
            setPadding(dp(8), dp(2), dp(8), dp(7))
        })
        content.addView(displayCard)

        section("关于")
        val aboutCard = card()
        option(aboutCard, "关于中国象棋", "项目介绍、版本信息与 GitHub 地址") {
            showAboutPage()
        }
        content.addView(aboutCard)
        scroll.addView(content)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return page
    }


    private fun buildAboutPage(): LinearLayout {
        val t = themes[selectedTheme]
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(22), dp(12))
        }
        val back = TextView(this).apply {
            text = "‹"
            textSize = 32f
            gravity = Gravity.CENTER
            setTextColor(t.text)
            isClickable = true
            isFocusable = true
            setPadding(dp(8), 0, dp(14), 0)
            setOnClickListener { showSettingsPage() }
        }
        header.addView(back, LinearLayout.LayoutParams(dp(42), dp(44)))
        header.addView(TextView(this).apply {
            text = "关于"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(t.text)
        })
        page.addView(header)

        val scroll = ScrollView(this).apply {
            clipToPadding = false
            setPadding(dp(20), dp(8), dp(20), dp(92))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val appCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(28), dp(20), dp(24))
            background = rounded(t.panel, 20)
        }
        appCard.addView(TextView(this).apply {
            text = "♟"
            textSize = 48f
            setTextColor(t.accent)
            gravity = Gravity.CENTER
        })
        appCard.addView(TextView(this).apply {
            text = "中国象棋"
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(t.text)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(4))
        })
        appCard.addView(TextView(this).apply {
            text = "CHINESE CHESS · STRATEGY"
            textSize = 10f
            letterSpacing = .12f
            setTextColor(t.muted)
            gravity = Gravity.CENTER
        })
        appCard.addView(TextView(this).apply {
            text = "版本 ${BuildConfig.VERSION_NAME}  ·  build ${BuildConfig.VERSION_CODE}"
            textSize = 12f
            setTextColor(t.muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        })
        content.addView(appCard)

        val projectCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(6))
            background = rounded(t.panel, 18)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
        }
        val projectRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(13), dp(4), dp(13))
            isClickable = true
            isFocusable = true
            addView(TextView(this@MainActivity).apply {
                text = "GitHub 项目地址"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(t.text)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(this@MainActivity).apply {
                text = "↗"
                textSize = 20f
                setTextColor(t.muted)
            })
            setOnClickListener { openProjectPage() }
        }
        projectCard.addView(projectRow)
        val divider = View(this).apply { setBackgroundColor(t.muted and 0x33FFFFFF) }
        projectCard.addView(divider, LinearLayout.LayoutParams(-1, dp(1)))
        projectCard.addView(TextView(this).apply {
            text = "Suki-hash / ChineseChess"
            textSize = 13f
            setTextColor(t.accent)
            setPadding(dp(4), dp(12), dp(4), dp(12))
            isClickable = true
            setOnClickListener { openProjectPage() }
        })
        content.addView(projectCard)

        val supportCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(17))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(t.accent, t.accent and 0xDDFFFFFF.toInt())
            ).apply { cornerRadius = dp(18).toFloat() }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
            isClickable = true
            isFocusable = true
            setOnClickListener { openProjectPage() }
        }
        supportCard.addView(TextView(this).apply {
            text = "PROJECT SUPPORT"
            textSize = 10f
            letterSpacing = .14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        supportCard.addView(TextView(this).apply {
            text = "喜欢这个项目？"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, dp(4))
        })
        supportCard.addView(TextView(this).apply {
            text = "欢迎访问 GitHub，查看源码、提交建议或参与改进。"
            textSize = 12f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(10))
        })
        supportCard.addView(TextView(this).apply {
            text = "访问项目主页  ↗"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        content.addView(supportCard)
        content.addView(TextView(this).apply {
            text = "Made with Kotlin"
            textSize = 11f
            setTextColor(t.muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(12))
        })
        scroll.addView(content)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return page
    }

    private fun openProjectPage() {
        try {
            startActivity(android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("https://github.com/Suki-hash/ChineseChess")
            ))
        } catch (e: Exception) {
            Toast.makeText(this, "无法打开 GitHub 链接", Toast.LENGTH_SHORT).show()
            Log.w("About", "Unable to open project page", e)
        }
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            when (requestCode) {
                4102 -> {
                    // Persistable access is provider-dependent; keep the immediate preview usable even if it is refused.
                    try {
                        contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } catch (permissionError: SecurityException) {
                        Log.w("Wallpaper", "Provider did not grant persistent access", permissionError)
                    }
                    getSharedPreferences("appearance", MODE_PRIVATE).edit().putString("wallpaper_uri", uri.toString()).apply()
                    applyWallpaper()
                }
                4103 -> {
                    // Copy the selected image into app-private storage. Some document providers
                    // do not support persistable URI grants, so relying on the picker URI breaks imports.
                    val temp = java.io.File(filesDir, "board-image.tmp")
                    val target = java.io.File(filesDir, "board-image")
                    val backup = java.io.File(filesDir, "board-image.bak")
                    val mime = contentResolver.getType(uri) ?: "unknown"
                    if (temp.exists() && !temp.delete()) throw IllegalStateException("无法清理上次导入的临时文件")
                    contentResolver.openInputStream(uri)?.use { input ->
                        java.io.FileOutputStream(temp).use { output ->
                            input.copyTo(output)
                            output.fd.sync()
                        }
                    } ?: throw IllegalArgumentException("相册没有提供可读取的图片数据")
                    if (!temp.isFile || temp.length() <= 0L) throw IllegalArgumentException("读取到的图片文件为空")
                    Log.i("BoardImage", "Picker URI=$uri mime=$mime bytes=${temp.length()}")
                    // Decode before replacing the current file; keep a backup for rollback.
                    board.validateBoardImageFile(temp)
                    if (backup.exists()) backup.delete()
                    if (target.exists() && !target.renameTo(backup)) {
                        throw IllegalStateException("无法备份当前棋盘图片")
                    }
                    try {
                        if (!temp.renameTo(target)) {
                            temp.copyTo(target, overwrite = true)
                            if (!temp.delete()) Log.w("BoardImage", "Could not remove temporary image")
                        }
                        board.setBoardImageFile(target)
                    } catch (replaceError: Exception) {
                        if (target.exists()) target.delete()
                        if (backup.exists()) backup.renameTo(target)
                        if (target.exists()) board.setBoardImageFile(target)
                        throw replaceError
                    }
                    backup.delete()
                    getSharedPreferences("appearance", MODE_PRIVATE).edit()
                        .remove("board_image_uri")
                        .putString("board_image_path", target.absolutePath)
                        .apply()
                    Log.i("BoardImage", "Imported board image: ${target.absolutePath}, ${target.length()} bytes")
                }
                else -> return
            }
        } catch (e: Exception) {
            Log.e("BoardImage", "Board image import failed", e)
            AlertDialog.Builder(this).setTitle("无法导入棋盘图片")
                .setMessage("原因：${e.message ?: e.javaClass.simpleName}\n\n请尝试 PNG、JPG 或 WebP 图片；原有棋盘会保留。")
                .setPositiveButton("确定", null).show()
        }
    }

    private fun showGamePage() {
        transitionToPage(gamePage, listOf(homePage, gamePage, settingsPage, aboutPage))
        if (::bottomNavigation.isInitialized) bottomNavigation.visibility = View.GONE
        if (::christmasDecor.isInitialized) christmasDecor.visibility = View.GONE
        if (::snowOverlay.isInitialized) {
            snowOverlay.visibility = View.GONE
            snowOverlay.stopSnow()
        }
        applyAdaptiveLayout()
        applyTheme()
        board.invalidate()
    }

    private fun stopPondering() {
        ponderEpoch++
        ponderThread?.interrupt()
        ponderThread = null
        ponderResults.clear()
    }

    private fun startPondering() {
        stopPondering()
        if (mode != "人机" || aiEngine != "builtin" || aiDifficulty < 6 || !game.redTurn || game.finished) return
        val token = ponderEpoch
        val snapshot = game.copyForAnalysis()
        val profile = EnginePerformanceProfile.detect()
        val candidateCount = when (profile.tier) {
            "省电" -> 1
            "均衡" -> 2
            else -> 2
        }
        val ponderBudget = when (profile.tier) {
            "省电" -> 220L
            "均衡" -> 300L
            else -> 400L
        }
        Log.i("XiangqiAI", "ponder profile=${profile.tier}, cores=${Runtime.getRuntime().availableProcessors()}, candidates=$candidateCount")
        val worker = Thread {
            snapshot.ponderResponses(difficulty = aiDifficulty, maxCandidates = candidateCount,
                perCandidateBudgetMs = ponderBudget) { humanMove, reply ->
                if (token == ponderEpoch && !Thread.currentThread().isInterrupted) {
                    ponderResults[humanMove] = reply
                }
            }
        }.apply { name = "Xiangqi-Ponder"; isDaemon = true }
        ponderThread = worker
        worker.start()
    }

    private fun isPikafishAvailable(): Boolean {
        val executable = File(applicationInfo.nativeLibraryDir, "libpikafish.so")
        return Build.VERSION.SDK_INT >= 29 && executable.isFile && executable.canExecute()
    }

    private fun selectAiEngine(engine: String) {
        if (engine == "pikafish" && !isPikafishAvailable()) return
        aiEngine = engine
        if (engine == "builtin") {
            pikafishEngine?.shutdown()
            pikafishEngine = null
        }
        getSharedPreferences("engine", MODE_PRIVATE).edit().putString("selected_engine", engine).apply()
        stopPondering()
        if (::settingsPage.isInitialized) {
            settingsPage.removeAllViews()
            settingsPage.addView(buildSettingsPage(), FrameLayout.LayoutParams(-1, -1))
        }
        if (::homeStatus.isInitialized) {
            homeStatus.text = if (engine == "pikafish") "已切换到 Pikafish 专业引擎" else "已切换到 ChineseChess 自研引擎"
        }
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
        val item = actionButton("${room.name}   ${if (room.code.isNotBlank()) "房间码 ${room.code}" else "${room.ip}:${room.port}"}   ·   点击加入", false) {
            mode = "局域网"
            lanRoleChosen = true
            board.localSide = -1
            board.isEnabled = false
            game.reset()
            board.invalidate()
            updateModeUi()
            status.text = "正在连接 ${room.ip} · 你执黑方…"
            LanKeepAliveService.start(this@MainActivity)
            lan.connect(room)
            showGamePage()
        }
        item.tag = "${room.ip}:${room.port}"
        item.setTextColor(t.text)
        item.background = rounded(t.bg, 9, t.muted)
        roomList.addView(item, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(4) })
    }

    private fun applyAdaptiveLayout() {
        if (!::gameBody.isInitialized || !::boardFrame.isInitialized || !::gameSidePanel.isInitialized) return
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (landscape) {
            gameBody.orientation = LinearLayout.HORIZONTAL
            boardFrame.layoutParams = LinearLayout.LayoutParams(0, -1, 1f).apply {
                marginEnd = dp(8)
            }
            gameSidePanel.orientation = LinearLayout.VERTICAL
            gameSidePanel.layoutParams = LinearLayout.LayoutParams(dp(116), -1)
            for (i in 0 until gameSidePanel.childCount) {
                gameSidePanel.getChildAt(i).layoutParams = LinearLayout.LayoutParams(-1, 0, 1f).apply {
                    topMargin = dp(4); bottomMargin = dp(4)
                }
            }
        } else {
            gameBody.orientation = LinearLayout.VERTICAL
            boardFrame.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            gameSidePanel.orientation = LinearLayout.HORIZONTAL
            gameSidePanel.layoutParams = LinearLayout.LayoutParams(-1, dp(52))
            for (i in 0 until gameSidePanel.childCount) {
                gameSidePanel.getChildAt(i).layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                    marginStart = dp(3); marginEnd = dp(3)
                }
            }
        }
    }

    private fun sectionLabel(value: String): TextView = label(value, 14f, Color.GRAY, true).apply {
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun rounded(color: Int, radius: Int, stroke: Int = Color.TRANSPARENT): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
        }

    private fun modeButton(name: String): TextView = TextView(this).apply {
        text = name
        textSize = 13f
        gravity = Gravity.CENTER
        setOnClickListener {
            if (mode == "局域网" && name != "局域网") lan.disconnect()
            gameEpoch++
            stopPondering()
            aiThinking = false
            board.setThinking(false)
            mode = name
            lanRoleChosen = false
            if (name == "局域网") setLanCollapsed(false)
            board.isEnabled = name != "局域网"
            awaitingUndoReply = false
            board.localSide = if (name == "同机双人") 0 else 1
            game.reset()
            board.invalidate()
            updateModeUi()
            updateStatus()
            homeStatus.text = if (name == "局域网") "创建房间或加入已有房间后即可开始" else "已选择${name}模式"
        }
    }

    private fun difficultyButton(level: Int, name: String): TextView = TextView(this).apply {
        text = name
        textSize = 11f
        gravity = Gravity.CENTER
        setOnClickListener {
            aiDifficulty = level
            if (level >= 6) startPondering() else stopPondering()
            updateDifficultyUi()
            homeStatus.text = "AI 难度：$name"
        }
    }

    private fun updateDifficultyUi() {
        if (!::difficultyRow.isInitialized) return
        val t = themes[selectedTheme]
        for (i in 0 until difficultyRow.childCount) {
            val child = difficultyRow.getChildAt(i) as TextView
            val selected = i + 1 == aiDifficulty
            child.setTextColor(if (selected) t.accent else t.muted)
            child.background = rounded(if (selected) t.panel else Color.TRANSPARENT, 9)
            child.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun themeButton(index: Int, theme: ChessTheme): TextView = TextView(this).apply {
        text = theme.name
        textSize = 10f
        gravity = Gravity.CENTER
        setOnClickListener {
            selectedTheme = index
            getSharedPreferences("appearance", MODE_PRIVATE).edit().putInt("selected_theme", index).apply()
            applyTheme()
            homeStatus.text = "棋盘主题：${theme.name}"
        }
    }

    private fun navItem(title: String, glyph: String, selected: Boolean, action: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            addView(label(glyph, 19f, if (selected) Color.rgb(55, 125, 94) else Color.rgb(112, 125, 118), true))
            addView(label(title, 10f, if (selected) Color.rgb(55, 125, 94) else Color.rgb(112, 125, 118), selected))
            tag = if (title == "首页") "home" else "settings"
            setOnClickListener { action() }
        }

    private fun updateBottomNavigation(settingsSelected: Boolean) {
        if (!::bottomNavigation.isInitialized) return
        val active = Color.rgb(55, 125, 94)
        val inactive = Color.rgb(112, 125, 118)
        for (index in 0 until bottomNavigation.childCount) {
            val item = bottomNavigation.getChildAt(index) as? LinearLayout ?: continue
            val selected = (item.tag == "settings") == settingsSelected
            for (childIndex in 0 until item.childCount) {
                val text = item.getChildAt(childIndex) as? TextView ?: continue
                text.setTextColor(if (selected) active else inactive)
                if (childIndex == 1) text.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::root.isInitialized) {
            selectedTheme = getSharedPreferences("appearance", MODE_PRIVATE).getInt("selected_theme", selectedTheme).coerceIn(0, themes.lastIndex)
            applyTheme()
            applyWallpaper()
            applyBoardImage()
        }
    }

    private fun actionButton(textValue: String, primary: Boolean, action: () -> Unit): Button =
        Button(this).apply {
            text = textValue
            textSize = 13f
            isAllCaps = false
            setPadding(dp(6), 0, dp(6), 0)
            setOnClickListener { action() }
            tag = if (primary) "primary" else "secondary"
        }

    private fun applyTheme() {
        if (!::root.isInitialized) return
        val t = themes[selectedTheme]
        applySystemBars()
        root.setBackgroundColor(t.bg)
        homeContent.setBackgroundColor(Color.TRANSPARENT)
        gamePage.setBackgroundColor(Color.TRANSPARENT)
        homeTitle.setTextColor(t.text)
        christmasBanner.visibility = if (selectedTheme == 6) View.VISIBLE else View.GONE
        christmasDecor.visibility = if (selectedTheme == 6 && homePage.visibility == View.VISIBLE) View.VISIBLE else View.GONE
        snowToggle.visibility = if (selectedTheme == 6) View.VISIBLE else View.GONE
        snowToggle.setTextColor(t.text)
        snowOverlay.visibility = if (selectedTheme == 6 && snowEnabled && homePage.visibility == View.VISIBLE) View.VISIBLE else View.GONE
        if (selectedTheme == 6 && snowEnabled && homePage.visibility == View.VISIBLE) snowOverlay.startSnow() else snowOverlay.stopSnow()
        snowToggle.isChecked = snowEnabled
        subtitle.text = if (selectedTheme == 6) "MERRY CHRISTMAS  ·  CHINESE CHESS" else "CHINESE CHESS  ·  STRATEGY"
        subtitle.setTextColor(t.muted)
        headerMark.text = if (selectedTheme == 6) "✦" else "♟"
        headerMark.setTextColor(t.accent)
        modeRow.background = rounded(t.panel, 13)
        difficultyRow.background = rounded(t.panel, 11)
        themeRow.background = rounded(t.panel, 11)
        lanPanel.background = rounded(t.panel, 12)
        lanToggle.setTextColor(t.accent)
        homeStatus.setTextColor(t.muted)
        modeInfo.setTextColor(t.accent)
        status.setTextColor(t.text)
        boardFrame.background = rounded(Color.TRANSPARENT, 18)
        ip.setTextColor(t.text)
        ip.setHintTextColor(t.muted)
        ip.background = rounded(t.bg, 10, t.muted)
        for (i in 0 until modeRow.childCount) {
            val child = modeRow.getChildAt(i) as TextView
            val selected = child.text.toString() == mode
            child.setTextColor(if (selected) t.panel else t.muted)
            child.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            child.background = rounded(if (selected) t.accent else Color.TRANSPARENT, 10)
        }
        updateDifficultyUi()
        for (i in 0 until themeRow.childCount) {
            val child = themeRow.getChildAt(i) as TextView
            val selected = i == selectedTheme
            child.setTextColor(if (selected) t.accent else t.muted)
            child.background = rounded(if (selected) t.bg else Color.TRANSPARENT, 8,
                if (selected) t.accent else Color.TRANSPARENT)
        }
        fun styleButtons(parent: LinearLayout) {
            for (i in 0 until parent.childCount) {
                val child = parent.getChildAt(i)
                if (child is Button) {
                    val primary = child.tag == "primary"
                    child.setTextColor(if (primary) t.panel else t.text)
                    child.background = rounded(if (primary) t.accent else t.bg, 10,
                        if (primary) Color.TRANSPARENT else t.muted)
                } else if (child is LinearLayout) {
                    styleButtons(child)
                }
            }
        }
        styleButtons(lanContent)
        for (i in 0 until roomList.childCount) {
            val child = roomList.getChildAt(i) as? Button ?: continue
            child.setTextColor(t.text)
            child.background = rounded(t.bg, 9, t.muted)
        }
        startButton.setTextColor(t.panel)
        startButton.background = rounded(t.accent, 14)
        undoButton.setTextColor(t.text)
        undoButton.background = rounded(t.panel, 10, t.muted)
        restartButton.setTextColor(t.text)
        restartButton.background = rounded(t.panel, 10, t.muted)
        for (i in 0 until gameSidePanel.childCount) {
            val child = gameSidePanel.getChildAt(i)
            if (child is Button && child !== undoButton && child !== restartButton) {
                child.setTextColor(t.text)
                child.background = rounded(t.panel, 10, t.muted)
            }
        }
        board.setPalette(t.boardTop, t.boardBottom, t.grid, t.border, t.pieceTop, t.pieceBottom,
            t.pieceEdge, t.hint, t.accent, false)
        board.invalidate()
    }

    private fun applySystemBars() {
        if (!::root.isInitialized) return
        val t = themes[selectedTheme]
        window.statusBarColor = t.bg
        window.navigationBarColor = t.bg
        var flags = if (selectedTheme == 5) 0 else
            (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
        if (immersiveMode) {
            flags = flags or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
        window.decorView.systemUiVisibility = flags
    }

    private fun applyBoardImage() {
        if (!::board.isInitialized) return
        val prefs = getSharedPreferences("appearance", MODE_PRIVATE)
        val path = prefs.getString("board_image_path", null)
        val legacyUri = prefs.getString("board_image_uri", null)
        val uri = path?.let { android.net.Uri.fromFile(java.io.File(it)) }
            ?: legacyUri?.let { android.net.Uri.parse(it) }
        try {
            when {
                path != null -> board.setBoardImageFile(java.io.File(path))
                uri != null -> board.setBoardImage(uri)
                selectedTheme == 6 -> board.setBoardImageResource(R.drawable.christmas_board)
                else -> board.setBoardImage(null)
            }
            board.setGridVisible(prefs.getBoolean("board_grid_visible", true))
        } catch (e: Exception) {
            Log.e("BoardImage", "Unable to restore board image", e)
            prefs.edit().remove("board_image_uri").remove("board_image_path").apply()
            java.io.File(filesDir, "board-image").delete()
            if (selectedTheme == 6) {
                runCatching { board.setBoardImageResource(R.drawable.christmas_board) }
                    .onFailure { board.setBoardImage(null) }
            } else {
                board.setBoardImage(null)
            }
        }
    }

    private fun applyWallpaper() {
        if (!::wallpaperView.isInitialized) return
        val prefs = getSharedPreferences("appearance", MODE_PRIVATE)
        val uri = prefs.getString("wallpaper_uri", null)
        wallpaperView.alpha = (prefs.getInt("wallpaper_opacity", 100) / 100f).coerceIn(.15f, 1f)
        if (!uri.isNullOrBlank()) {
            try {
                wallpaperView.setImageURI(android.net.Uri.parse(uri))
                wallpaperView.visibility = if (wallpaperView.drawable != null) View.VISIBLE else View.GONE
                return
            } catch (e: Exception) {
                Log.w("Wallpaper", "Unable to load selected wallpaper; falling back to theme default", e)
            }
        }
        if (selectedTheme == 6) {
            wallpaperView.setImageResource(R.drawable.christmas_wallpaper)
            wallpaperView.visibility = View.VISIBLE
        } else {
            wallpaperView.setImageDrawable(null)
            wallpaperView.visibility = View.GONE
        }
    }

    private fun updateModeUi() {
        modeInfo.text = when (mode) {
            "人机" -> "人机对弈 · 你执红方"
            "局域网" -> if (!lanRoleChosen) "局域网联机 · 选择创建或加入房间" else
                "局域网联机 · 你执${if (board.localSide == 1) "红方" else "黑方"}"
            else -> "同设备双人 · 双方轮流操作"
        }
        difficultyRow.visibility = if (mode == "人机") View.VISIBLE else View.GONE
        hintButton.visibility = if (mode == "人机" || (mode == "局域网" && BuildConfig.FLAVOR == "hintLan")) View.VISIBLE else View.GONE
        lanPanel.visibility = if (mode == "局域网") View.VISIBLE else View.GONE
        undoButton.isEnabled = !awaitingUndoReply && !aiThinking
        val t = themes[selectedTheme]
        for (i in 0 until modeRow.childCount) {
            val child = modeRow.getChildAt(i) as TextView
            val selected = child.text.toString() == mode
            child.setTextColor(if (selected) t.panel else t.muted)
            child.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            child.background = rounded(if (selected) t.accent else Color.TRANSPARENT, 10)
        }
    }

    private fun updateStatus() {
        status.text = game.message
        status.animate().cancel()
        status.alpha = .75f
        status.animate().alpha(1f).setDuration(160).start()
    }

    private fun showUndoRequest() {
        board.isEnabled = false
        AlertDialog.Builder(this)
            .setTitle("悔棋申请")
            .setMessage("对方请求撤销上一手棋，是否同意？")
            .setPositiveButton("同意") { _, _ ->
                if (!game.canUndo) {
                    lan.respondUndo(false)
                    status.text = "当前没有可撤销的步骤"
                    board.isEnabled = lan.isConnected()
                } else if (lan.respondUndo(true)) {
                    if (game.undoLast()) {
                        board.invalidate()
                        status.text = "已同意悔棋"
                        board.isEnabled = true
                    } else {
                        board.isEnabled = false
                        lan.failSynchronization("悔棋执行失败，已停止对局，请重新连接")
                    }
                } else {
                    board.isEnabled = false
                    lan.failSynchronization("悔棋回应发送失败，已停止对局，请重新连接")
                }
            }
            .setNegativeButton("拒绝") { _, _ ->
                lan.respondUndo(false)
                board.isEnabled = lan.isConnected()
                status.text = "已拒绝悔棋申请"
            }
            .setOnCancelListener {
                lan.respondUndo(false)
                board.isEnabled = lan.isConnected()
            }
            .show()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyAdaptiveLayout()
        board.invalidate()
    }

    private class ChristmasDecorView(context: android.content.Context) : View(context) {
        private val treePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(8, 34, 27)
            alpha = 34
            style = Paint.Style.FILL
        }
        private val trunkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(105, 65, 39)
            alpha = 42
            style = Paint.Style.FILL
        }
        private val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 224, 165)
            alpha = 70
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        }
        private val bulbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val bulbColors = intArrayOf(
            Color.rgb(220, 75, 65), Color.rgb(255, 213, 115),
            Color.rgb(100, 184, 132), Color.rgb(230, 232, 210)
        )

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width == 0 || height == 0) return
            val d = resources.displayMetrics.density
            fun tree(cx: Float, base: Float, scale: Float) {
                val path = android.graphics.Path()
                val levels = arrayOf(floatArrayOf(54f, 34f), floatArrayOf(39f, 27f), floatArrayOf(24f, 19f))
                levels.forEach { level ->
                    val y = level[0] * scale * d
                    val half = level[1] * scale * d
                    path.reset()
                    path.moveTo(cx, base - y - 24f * scale * d)
                    path.lineTo(cx - half, base - y + 15f * scale * d)
                    path.lineTo(cx + half, base - y + 15f * scale * d)
                    path.close()
                    canvas.drawPath(path, treePaint)
                }
                canvas.drawRect(cx - 4f * scale * d, base - 13f * scale * d,
                    cx + 4f * scale * d, base + 2f * scale * d, trunkPaint)
                val star = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(230, 190, 105)
                    alpha = 65
                    textSize = 13f * scale * d
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("✦", cx, base - 76f * scale * d, star)
            }
            tree(30f * d, height - 12f * d, 1f)
            tree(width - 28f * d, height - 8f * d, 1.18f)

            val garland = android.graphics.Path().apply {
                moveTo(0f, 14f * d)
                cubicTo(width * .28f, 42f * d, width * .68f, -8f * d, width.toFloat(), 24f * d)
            }
            canvas.drawPath(garland, wirePaint)
            val points = floatArrayOf(.08f, .19f, .31f, .43f, .56f, .68f, .81f, .93f)
            points.forEachIndexed { index, fraction ->
                val x = width * fraction
                val y = (18f + 10f * kotlin.math.sin(fraction * Math.PI * 2)).toFloat() * d
                bulbPaint.color = bulbColors[index % bulbColors.size]
                bulbPaint.alpha = 95
                canvas.drawCircle(x, y, 2.7f * d, bulbPaint)
            }
        }
    }

    private class ChristmasSnowView(context: android.content.Context) : View(context) {
        private data class Flake(
            var x: Float,
            var y: Float,
            val size: Float,
            val speed: Float,
            val sway: Float,
            val phase: Float,
            var angle: Float,
            val rotationSpeed: Float,
            val alpha: Int,
            val large: Boolean
        )

        private val density = resources.displayMetrics.density
        private val flakes = buildList {
            repeat(148) {
                add(Flake(
                    Random.nextFloat(), Random.nextFloat(),
                    1.0f + Random.nextFloat() * 1.8f,
                    24f + Random.nextFloat() * 40f,
                    6f + Random.nextFloat() * 16f,
                    Random.nextFloat() * 6.28f,
                    Random.nextFloat() * 360f,
                    (Random.nextFloat() - .5f) * 24f,
                    68 + Random.nextInt(66), false
                ))
            }
            repeat(14) {
                add(Flake(
                    Random.nextFloat(), Random.nextFloat(),
                    5.5f + Random.nextFloat() * 8f,
                    16f + Random.nextFloat() * 22f,
                    10f + Random.nextFloat() * 20f,
                    Random.nextFloat() * 6.28f,
                    Random.nextFloat() * 360f,
                    (Random.nextFloat() - .5f) * 17f,
                    118 + Random.nextInt(58), true
                ))
            }
        }

        private val flakePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(215, 237, 242)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 241, 245)
            style = Paint.Style.FILL
        }
        private var running = false
        private var lastFrameNanos = 0L
        private var elapsedSeconds = 0f

        fun startSnow() {
            if (running || visibility != VISIBLE) return
            running = true
            lastFrameNanos = 0L
            postInvalidateOnAnimation()
        }

        fun stopSnow() {
            running = false
            lastFrameNanos = 0L
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (!running || width == 0 || height == 0) return

            val now = System.nanoTime()
            val dt = if (lastFrameNanos == 0L) 1f / 60f
                else ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, .05f)
            lastFrameNanos = now
            elapsedSeconds += dt

            val w = width.toFloat()
            val h = height.toFloat()
            flakes.forEach { flake ->
                val wind = kotlin.math.sin(elapsedSeconds * .22f) * 8f
                val swayOffset = kotlin.math.sin(elapsedSeconds * 1.15f + flake.phase) * flake.sway
                val x = flake.x * w + (swayOffset + wind) * density
                val y = flake.y * h
                drawFlake(canvas, flake, x, y)

                flake.y += flake.speed * dt / h
                flake.angle = (flake.angle + flake.rotationSpeed * dt) % 360f
                if (flake.y > 1.04f) {
                    flake.y = -.04f
                    flake.x = Random.nextFloat()
                }
            }
            postInvalidateOnAnimation()
        }

        private fun drawFlake(canvas: Canvas, flake: Flake, x: Float, y: Float) {
            val radius = flake.size * density
            val save = canvas.save()
            canvas.translate(x, y)
            canvas.rotate(flake.angle)
            flakePaint.alpha = flake.alpha
            flakePaint.strokeWidth = (if (flake.large) 1.05f else .62f) * density

            if (flake.large) {
                glowPaint.alpha = 20
                canvas.drawCircle(0f, 0f, radius * 1.65f, glowPaint)
            }

            // Draw six arms directly in local coordinates; avoid per-arm canvas save/rotate calls.
            for (arm in 0 until 6) {
                val radians = Math.toRadians(arm * 60.0)
                val dx = kotlin.math.sin(radians).toFloat()
                val dy = -kotlin.math.cos(radians).toFloat()
                canvas.drawLine(0f, 0f, dx * radius, dy * radius, flakePaint)
                if (flake.large) {
                    val branchStart = radius * .48f
                    val branchEnd = radius * .76f
                    val branchLength = radius * .24f
                    val sx = dx * branchStart
                    val sy = dy * branchStart
                    val ex = dx * branchEnd
                    val ey = dy * branchEnd
                    val px = -dy * branchLength
                    val py = dx * branchLength
                    canvas.drawLine(sx, sy, ex + px, ey + py, flakePaint)
                    canvas.drawLine(sx, sy, ex - px, ey - py, flakePaint)
                }
            }
            if (flake.large) {
                flakePaint.style = Paint.Style.FILL
                flakePaint.alpha = (flake.alpha * .75f).toInt()
                canvas.drawCircle(0f, 0f, radius * .11f, flakePaint)
                flakePaint.style = Paint.Style.STROKE
            } else {
                flakePaint.style = Paint.Style.FILL
                canvas.drawCircle(0f, 0f, radius * .16f, flakePaint)
                flakePaint.style = Paint.Style.STROKE
            }
            canvas.restoreToCount(save)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + .5f).toInt()

    override fun onDestroy() {
        gameEpoch++
        stopPondering()
        lan.close()
        LanKeepAliveService.stop(this)
        pikafishEngine?.shutdown()
        pikafishEngine = null
        super.onDestroy()
    }
}
