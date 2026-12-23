package com.sukihash.chinesechess

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.graphics.drawable.GradientDrawable

/**
 * Bright, warm home and difficulty screens.
 * The actual match remains in MainActivity so the existing board, AI and LAN
 * implementations are reused without changing their game rules.
 */
class HomeActivity : Activity() {
    private val bg = Color.rgb(246, 242, 231)
    private val surface = Color.rgb(255, 252, 243)
    private val surfaceAlt = Color.rgb(232, 237, 223)
    private val ink = Color.rgb(41, 56, 46)
    private val muted = Color.rgb(107, 125, 110)
    private val jade = Color.rgb(51, 110, 87)
    private val jadeDark = Color.rgb(33, 82, 64)
    private val gold = Color.rgb(184, 133, 64)
    private val border = Color.rgb(224, 219, 204)

    private var selectedDifficulty = 2
    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        renderHome()
    }

    private fun renderHome() {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(bg)
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(22))
        }
        scroll.addView(content)
        setContentView(scroll)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(14))
        }
        header.addView(label("中国象棋", 25f, ink, true, Gravity.START))
        header.addView(label("一局棋，静下心。", 12f, muted, false, Gravity.START))
        content.addView(header)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(14), dp(18))
            background = rounded(jadeDark, 18)
        }
        val heroText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heroText.addView(label("CHINESE CHESS  ·  CLASSIC", 10f, Color.rgb(199, 219, 199), true, Gravity.START))
        heroText.addView(label("楚河汉界", 29f, Color.rgb(255, 250, 235), true, Gravity.START).apply {
            setPadding(0, dp(12), 0, dp(7))
        })
        heroText.addView(label("在方寸棋盘间，见招拆招。", 12f, Color.rgb(232, 235, 212), false, Gravity.START))
        hero.addView(heroText, LinearLayout.LayoutParams(0, dp(150), 1f))
        hero.addView(MiniBoardView(), LinearLayout.LayoutParams(dp(100), dp(132)))
        content.addView(hero, LinearLayout.LayoutParams(-1, dp(190)).apply { bottomMargin = dp(26) })

        content.addView(sectionTitle("开始对弈"))
        content.addView(menuCard("棋", "本地对弈", "双人对弈 · 人机挑战") { showLocalModeChooser() },
            LinearLayout.LayoutParams(-1, dp(82)).apply { topMargin = dp(10) })
        content.addView(menuCard("联", "联机对弈", "创建房间 · 加入好友") {
            launchMatch("局域网")
        }, LinearLayout.LayoutParams(-1, dp(82)).apply { topMargin = dp(12) })

        content.addView(sectionTitle("更多功能").apply { setPadding(0, dp(24), 0, dp(10)) })
        val tiles = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tiles.addView(smallTile("⌕", "棋局复盘") {
            Toast.makeText(this@HomeActivity, "棋局复盘入口暂未接入", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, dp(88), 1f).apply { marginEnd = dp(7) })
        tiles.addView(smallTile("⚙", "游戏设置") {
            showSettings()
        }, LinearLayout.LayoutParams(0, dp(88), 1f).apply { marginStart = dp(7) })
        content.addView(tiles)
        content.addView(label("CHINESE CHESS", 10f, muted, true, Gravity.CENTER).apply {
            setPadding(0, dp(28), 0, dp(4))
        })
    }

    private fun renderDifficulty() {
        content.removeAllViews()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(18))
        }
        val back = label("‹  返回", 14f, jade, true, Gravity.START).apply {
            setPadding(0, dp(4), 0, dp(18))
            setOnClickListener { renderHome() }
        }
        header.addView(back)
        header.addView(label("人机对弈", 25f, ink, true, Gravity.START))
        header.addView(label("选择适合自己的挑战强度。", 12f, muted, false, Gravity.START))
        content.addView(header)

        val opponent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = rounded(surface, 14, border)
        }
        opponent.addView(label("智能对手", 15f, ink, true, Gravity.START))
        opponent.addView(label("可随时调整难度与思考强度", 11f, muted, false, Gravity.START).apply {
            setPadding(0, dp(4), 0, 0)
        })
        content.addView(opponent, LinearLayout.LayoutParams(-1, dp(76)).apply { bottomMargin = dp(22) })

        content.addView(sectionTitle("选择难度"))
        val levels = listOf(
            Triple(1, "入门", "适合熟悉规则与基本走法"),
            Triple(2, "初级", "会进行简单的攻防判断"),
            Triple(3, "中级", "开始考虑子力与局面"),
            Triple(4, "高级", "更重视战术与局面评估"),
            Triple(5, "大师", "更强的搜索与分析强度")
        )
        levels.forEach { (level, name, description) ->
            val selected = selectedDifficulty == level
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(8), dp(14), dp(8))
                background = rounded(if (selected) surfaceAlt else surface, 12, if (selected) jade else border)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectedDifficulty = level
                    renderDifficulty()
                }
            }
            val radio = TextView(this).apply {
                text = if (selected) "●" else "○"
                textSize = 20f
                setTextColor(if (selected) jade else muted)
                gravity = Gravity.CENTER
            }
            row.addView(radio, LinearLayout.LayoutParams(dp(34), dp(42)))
            val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            labels.addView(label(name, 14f, ink, true, Gravity.START))
            labels.addView(label(description, 10f, muted, false, Gravity.START).apply {
                setPadding(0, dp(3), 0, 0)
            })
            row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            if (selected) row.addView(label("当前", 10f, jade, true, Gravity.END))
            content.addView(row, LinearLayout.LayoutParams(-1, dp(64)).apply { topMargin = dp(8) })
        }

        content.addView(label("思考强度", 16f, ink, true, Gravity.START).apply {
            setPadding(0, dp(24), 0, dp(10))
        })
        val strength = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(12), dp(15), dp(12))
            background = rounded(surface, 12, border)
        }
        strength.addView(label("标准", 13f, ink, true, Gravity.START))
        strength.addView(label("搜索深度随所选难度自动调整，兼顾响应速度与棋力。", 10f, muted, false, Gravity.START).apply {
            setPadding(0, dp(4), 0, 0)
        })
        content.addView(strength, LinearLayout.LayoutParams(-1, dp(66)).apply { topMargin = dp(2) })

        val start = label("开始对弈", 15f, Color.WHITE, true, Gravity.CENTER).apply {
            background = rounded(jade, 13)
            isClickable = true
            isFocusable = true
            setOnClickListener { launchMatch("人机", selectedDifficulty) }
        }
        content.addView(start, LinearLayout.LayoutParams(-1, dp(50)).apply {
            topMargin = dp(20)
        })
    }

    private fun showLocalModeChooser() {
        AlertDialog.Builder(this)
            .setTitle("选择对弈方式")
            .setItems(arrayOf("人机对弈", "同机双人")) { _, which ->
                if (which == 0) renderDifficulty() else launchMatch("同机双人")
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showSettings() {
        AlertDialog.Builder(this)
            .setTitle("界面主题")
            .setItems(arrayOf("奶油暖白", "青绿", "晴空", "薰衣草", "暖橙", "夜色")) { _, which ->
                Toast.makeText(this, "主题切换可在对局界面中使用", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun launchMatch(mode: String, difficulty: Int = selectedDifficulty) {
        startActivity(Intent(this, MainActivity::class.java).apply {
            putExtra("launch_mode", mode)
            putExtra("ai_difficulty", difficulty)
        })
    }

    private fun menuCard(icon: String, title: String, description: String, action: () -> Unit): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(10), dp(14), dp(10))
            background = rounded(surface, 14, border)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
        val iconBadge = label(icon, 19f, jade, true, Gravity.CENTER).apply {
            background = rounded(surfaceAlt, 50)
        }
        card.addView(iconBadge, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(14) })
        val textBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textBox.addView(label(title, 15f, ink, true, Gravity.START))
        textBox.addView(label(description, 11f, muted, false, Gravity.START).apply {
            setPadding(0, dp(4), 0, 0)
        })
        card.addView(textBox, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(label("›", 24f, jade, false, Gravity.CENTER))
        return card
    }

    private fun smallTile(icon: String, title: String, action: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(10), dp(10), dp(10))
            background = rounded(surfaceAlt, 13)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
            addView(label(icon, 22f, jade, true, Gravity.START))
            addView(label(title, 13f, ink, true, Gravity.START).apply {
                setPadding(0, dp(6), 0, 0)
            })
        }

    private fun sectionTitle(value: String) =
        label(value, 18f, ink, true, Gravity.START).apply { setPadding(0, dp(2), 0, dp(2)) }

    private fun label(value: String, size: Float, color: Int, bold: Boolean, gravity: Int): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            this.gravity = gravity or Gravity.CENTER_VERTICAL
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun rounded(color: Int, radius: Int, stroke: Int = Color.TRANSPARENT) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()

    private class MiniBoardView(context: android.content.Context) : View(context) {
        private val wood = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(240, 209, 161) }
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(110, 79, 48)
            strokeWidth = 1.2f
        }
        private val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(176, 48, 38) }
        private val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(41, 56, 46) }
        private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 250, 235) }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val board = RectF(0f, 0f, w, h)
            canvas.drawRoundRect(board, dp(8).toFloat(), dp(8).toFloat(), wood)
            val left = w * .11f
            val right = w * .89f
            val top = h * .11f
            val bottom = h * .89f
            for (i in 0..4) {
                val y = top + (bottom - top) * i / 4f
                canvas.drawLine(left, y, right, y, line)
                val x = left + (right - left) * i / 4f
                canvas.drawLine(x, top, x, bottom, line)
            }
            drawPiece(canvas, w * .23f, h * .20f, "帥", red)
            drawPiece(canvas, w * .65f, h * .72f, "將", dark)
        }

        private fun drawPiece(canvas: Canvas, x: Float, y: Float, glyph: String, paint: Paint) {
            val radius = dp(11).toFloat()
            canvas.drawCircle(x, y, radius, white)
            canvas.drawCircle(x, y, radius, paint)
            canvas.drawCircle(x, y, radius - dp(2), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.TRANSPARENT
                style = Paint.Style.STROKE
                strokeWidth = dp(1).toFloat()
            })
            text.color = paint.color
            text.textSize = dp(12).toFloat()
            canvas.drawText(glyph, x, y + dp(4).toFloat(), text)
        }

        private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
    }
}
