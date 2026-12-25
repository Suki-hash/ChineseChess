package com.sukihash.chinesechess

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class SettingsActivity : Activity() {
    private val themes = listOf("奶油", "青绿", "晴空", "薰衣草", "暖橙", "夜色", "圣诞")
    private val materials = listOf("云杉木", "浅橡木", "胡桃木")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("appearance", MODE_PRIVATE)
        val bg = Color.rgb(239, 246, 242)
        val ink = Color.rgb(39, 66, 54)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(20), dp(18), dp(20), dp(16))
        }
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = TextView(this).apply {
            text = "‹"
            textSize = 30f
            setTextColor(ink)
            gravity = Gravity.CENTER
            setOnClickListener { finish() }
        }
        header.addView(back, LinearLayout.LayoutParams(dp(42), dp(44)))
        header.addView(TextView(this).apply {
            text = "设置"
            textSize = 25f
            setTextColor(ink)
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(header)
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(18), 0, dp(24))
        }
        content.addView(section("主题与外观"))
        content.addView(description("分别设置应用配色与棋盘材质，两者互不覆盖。"))
        val themeCard = card()
        themeCard.addView(section("应用主题"))
        val selectedTheme = prefs.getInt("selected_theme", 0).coerceIn(0, themes.lastIndex)
        themes.forEachIndexed { index, name ->
            themeCard.addView(option(name, if (index == selectedTheme) "✓ 当前使用" else "应用配色") {
                prefs.edit().putInt("selected_theme", index).apply()
                recreate()
            })
        }
        content.addView(themeCard)
        val materialCard = card()
        materialCard.addView(section("棋盘材质"))
        val selectedMaterial = prefs.getString("board_material", "云杉木") ?: "云杉木"
        materials.forEach { name ->
            materialCard.addView(option(name, if (name == selectedMaterial) "✓ 当前使用" else "木纹与底色") {
                prefs.edit().putString("board_material", name).apply()
                recreate()
            })
        }
        content.addView(materialCard)
        val backgroundCard = card()
        backgroundCard.addView(section("背景壁纸"))
        backgroundCard.addView(option("壁纸与显示效果", "图片选择、模糊、透明度与裁剪") {
            android.app.AlertDialog.Builder(this)
                .setTitle("背景壁纸")
                .setMessage("背景壁纸模块将在下一阶段接入。届时支持内置冬日壁纸和从相册选择图片。")
                .setPositiveButton("知道了", null)
                .show()
        })
        content.addView(backgroundCard)
        val gameCard = card()
        gameCard.addView(section("其他设置"))
        gameCard.addView(option("对局设置", "AI、走棋提示与操作偏好") {
            android.app.AlertDialog.Builder(this).setTitle("对局设置")
                .setMessage("对局设置将在后续独立整理。").setPositiveButton("确定", null).show()
        })
        gameCard.addView(option("权限管理", "通知、存储、Root 与 Shizuku") {
            android.app.AlertDialog.Builder(this).setTitle("权限管理")
                .setMessage("权限管理将在后续接入系统授权状态。").setPositiveButton("确定", null).show()
        })
        content.addView(gameCard)
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun section(value: String) = TextView(this).apply {
        text = value
        textSize = 17f
        setTextColor(Color.rgb(48, 73, 60))
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(4), dp(12), dp(4), dp(8))
    }

    private fun description(value: String) = TextView(this).apply {
        text = value
        textSize = 12f
        setTextColor(Color.rgb(112, 130, 119))
        setPadding(dp(4), 0, dp(4), dp(12))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(4), dp(12), dp(8))
        background = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(16).toFloat()
        }
        val params = LinearLayout.LayoutParams(-1, -2)
        params.bottomMargin = dp(14)
        layoutParams = params
    }

    private fun option(title: String, detail: String, action: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(12), dp(8), dp(12))
        isClickable = true
        isFocusable = true
        addView(TextView(this@SettingsActivity).apply {
            text = title
            textSize = 15f
            setTextColor(Color.rgb(43, 65, 53))
        })
        addView(TextView(this@SettingsActivity).apply {
            text = detail
            textSize = 11f
            setTextColor(Color.rgb(125, 139, 130))
            setPadding(0, dp(3), 0, 0)
        })
        setOnClickListener { action() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
}