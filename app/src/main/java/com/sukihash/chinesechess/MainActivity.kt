package com.sukihash.chinesechess

import android.app.Activity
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
import android.widget.TextView

class MainActivity : Activity() {
    private val game = XiangqiGame()
    private lateinit var status: TextView
    private lateinit var board: BoardView
    private lateinit var ip: EditText
    private lateinit var modeInfo: TextView
    private lateinit var modeRow: LinearLayout
    private lateinit var difficultyRow: LinearLayout
    private var aiDifficulty = 2
    private val main = Handler(Looper.getMainLooper())
    private var mode = "双人"
    private val lan = LanManager({ m -> main.post {
        if (game.play(m)) { board.invalidate(); updateStatus() }
    } }, { s -> main.post { status.text = s } })

    private val bg = Color.rgb(17, 27, 25)
    private val panel = Color.rgb(29, 43, 39)
    private val accent = Color.rgb(207, 163, 91)
    private val muted = Color.rgb(163, 177, 166)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = 0

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
            setBackgroundColor(bg)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleBox.addView(label("中国象棋", 25f, Color.rgb(245, 239, 222), true))
        titleBox.addView(label("CHINESE CHESS  ·  STRATEGY", 10f, muted, false).apply { letterSpacing = .12f })
        header.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(label("♟", 27f, accent, true))
        root.addView(header, LinearLayout.LayoutParams(-1, -2))

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(panel, 16)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        modeInfo = label("双人对弈", 11f, accent, true)
        status = label("红方先行", 17f, Color.rgb(247, 241, 224), true)
        statusCard.addView(modeInfo)
        statusCard.addView(status)
        val statusParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
        root.addView(statusCard, statusParams)

        val boardFrame = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(45, 58, 49), 20)
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        board = BoardView(this, game) { move ->
            if (mode == "局域网") lan.send(move)
            updateStatus()
            if (mode == "人机" && !game.redTurn && !game.finished) {
                status.text = "电脑思考中…"
                board.isEnabled = false
                main.postDelayed({
                    Thread {
                        val ai = game.chooseAiMove(aiDifficulty)
                        main.post {
                            if (ai != null && !game.finished && !game.redTurn) game.play(ai)
                            board.isEnabled = true
                            board.invalidate()
                            updateStatus()
                        }
                    }.start()
                }, 280)
            }
        }
        boardFrame.addView(board, LinearLayout.LayoutParams(-1, -1))
        root.addView(boardFrame, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(12); bottomMargin = dp(12)
        })

        modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(panel, 14)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        listOf("双人", "人机", "局域网").forEach { name ->
            modeRow.addView(modeButton(name), LinearLayout.LayoutParams(0, dp(42), 1f))
        }
        root.addView(modeRow)

        difficultyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(panel, 12)
            setPadding(dp(4), dp(3), dp(4), dp(3))
        }
        listOf("简单", "普通", "困难", "专家").forEachIndexed { index, name ->
            difficultyRow.addView(difficultyButton(index + 1, name), LinearLayout.LayoutParams(0, dp(34), 1f))
        }
        root.addView(difficultyRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })

        ip = EditText(this).apply {
            hint = "输入房主的局域网 IP 地址"
            setSingleLine(true)
            textSize = 14f
            setTextColor(Color.rgb(242, 239, 225))
            setHintTextColor(muted)
            setPadding(dp(14), 0, dp(14), 0)
            background = rounded(panel, 12)
        }
        root.addView(ip, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(9) })

        val netRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        netRow.addView(actionButton("创建房间", true) {
            mode = "局域网"; board.localSide = 1; game.reset(); board.invalidate()
            lan.host(); updateModeUi(); status.text = "等待对方加入 · 端口 39876"
        }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(6) })
        netRow.addView(actionButton("加入房间", false) {
            mode = "局域网"; board.localSide = -1; game.reset(); board.invalidate()
            updateModeUi(); status.text = "正在连接房间…"; lan.connect(ip.text.toString().trim())
        }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(6) })
        root.addView(netRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val bottom = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
        }
        bottom.addView(label("本地对弈 · 无广告", 11f, muted, false), LinearLayout.LayoutParams(0, dp(42), 1f))
        bottom.addView(actionButton("重新开始", false) {
            game.reset(); board.invalidate(); updateStatus()
        }, LinearLayout.LayoutParams(dp(112), dp(40)))
        root.addView(bottom, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })

        setContentView(root)
        updateModeUi()
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value; textSize = size; setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun modeButton(name: String): TextView = TextView(this).apply {
        text = name; textSize = 14f; gravity = Gravity.CENTER
        setTextColor(if (mode == name) bg else muted)
        typeface = if (mode == name) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        background = rounded(if (mode == name) accent else Color.TRANSPARENT, 11)
        setOnClickListener {
            mode = name
            board.localSide = 1
            game.reset()
            board.invalidate()
            updateModeUi()
            updateStatus()
        }
    }

    private fun difficultyButton(level: Int, name: String): TextView = TextView(this).apply {
        text = name
        textSize = 12f
        gravity = Gravity.CENTER
        setTextColor(if (aiDifficulty == level) bg else muted)
        typeface = if (aiDifficulty == level) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        background = rounded(if (aiDifficulty == level) accent else Color.TRANSPARENT, 9)
        setOnClickListener {
            aiDifficulty = level
            for (i in 0 until difficultyRow.childCount) {
                val child = difficultyRow.getChildAt(i) as TextView
                val selected = i + 1 == aiDifficulty
                child.setTextColor(if (selected) bg else muted)
                child.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                child.background = rounded(if (selected) accent else Color.TRANSPARENT, 9)
            }
        }
    }

    private fun actionButton(textValue: String, primary: Boolean, action: () -> Unit): Button =
        Button(this).apply {
            text = textValue
            textSize = 13f
            isAllCaps = false
            setTextColor(if (primary) bg else Color.rgb(241, 235, 218))
            background = rounded(if (primary) accent else Color.rgb(54, 70, 62), 12)
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { action() }
        }

    private fun updateModeUi() {
        modeInfo.text = when (mode) {
            "人机" -> "人机对弈  ·  你执红方"
            "局域网" -> "局域网联机  ·  TCP"
            else -> "本地双人对弈"
        }
        difficultyRow.visibility = if (mode == "人机") View.VISIBLE else View.GONE
        for (i in 0 until modeRow.childCount) {
            val child = modeRow.getChildAt(i) as TextView
            val selected = child.text.toString() == mode
            child.setTextColor(if (selected) bg else muted)
            child.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            child.background = rounded(if (selected) accent else Color.TRANSPARENT, 11)
        }
    }

    private fun updateStatus() {
        status.text = game.message
        status.animate().cancel()
        status.alpha = .65f
        status.animate().alpha(1f).setDuration(180).start()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + .5f).toInt()

    override fun onDestroy() {
        lan.close()
        super.onDestroy()
    }
}
