package com.sukihash.chinesechess

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.CheckBox
import android.widget.ScrollView
import android.widget.SeekBar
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
        backgroundCard.addView(description(
            if (prefs.getString("wallpaper_uri", null).isNullOrBlank()) "当前使用主题纯色背景。" else "已选择自定义壁纸，棋盘与操作界面会显示在壁纸上方。"
        ))
        backgroundCard.addView(option("从相册选择图片", "支持常见 JPG、PNG 与 WebP 图片") {
            val intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(android.content.Intent.CATEGORY_OPENABLE)
                type = "image/*"
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(intent, 4102)
        })
        backgroundCard.addView(option("恢复默认背景", "移除自定义图片，恢复当前主题背景") {
            prefs.edit().remove("wallpaper_uri").apply()
            recreate()
        })
        val opacityLabel = description("壁纸显示强度")
        backgroundCard.addView(opacityLabel)
        val opacitySlider = SeekBar(this).apply {
            max = 85
            progress = (prefs.getInt("wallpaper_opacity", 100) - 15).coerceIn(0, 85)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        prefs.edit().putInt("wallpaper_opacity", progress + 15).apply()
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        backgroundCard.addView(opacitySlider, LinearLayout.LayoutParams(-1, dp(42)))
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

        val navigationCard = card()
        navigationCard.addView(section("导航栏"))
        val floatingEnabled = prefs.getBoolean("floating_bottom_bar", true)
        val floatingToggle = CheckBox(this).apply {
            text = "使用悬浮式底栏"
            textSize = 14f
            setTextColor(ink)
            isChecked = floatingEnabled
            buttonTintList = android.content.res.ColorStateList.valueOf(Color.rgb(75, 139, 108))
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("floating_bottom_bar", checked).apply()
                recreate()
            }
        }
        navigationCard.addView(floatingToggle)
        navigationCard.addView(description("开启后，底栏以圆角悬浮胶囊显示；关闭后使用普通全宽底栏。"))
        content.addView(navigationCard)

        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val navHost = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(if (floatingEnabled) dp(28) else 0, dp(4), if (floatingEnabled) dp(28) else 0, dp(8))
        }
        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(if (floatingEnabled) 30 else 0).toFloat()
                if (floatingEnabled) setStroke(dp(1), Color.rgb(214, 226, 218))
            }
            elevation = if (floatingEnabled) dp(9).toFloat() else 0f
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        navBar.addView(navItem("首页", "⌂", false) { finish() }, LinearLayout.LayoutParams(0, dp(48), 1f))
        navBar.addView(navItem("设置", "⚙", true) { }, LinearLayout.LayoutParams(0, dp(48), 1f))
        navHost.addView(navBar, LinearLayout.LayoutParams(-1, dp(58)))
        root.addView(navHost, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 4102 || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            getSharedPreferences("appearance", MODE_PRIVATE).edit()
                .putString("wallpaper_uri", uri.toString()).apply()
            recreate()
        } catch (e: Exception) {
            android.app.AlertDialog.Builder(this)
                .setTitle("无法使用这张图片")
                .setMessage("系统未能授予持续读取权限，请重新选择图片。")
                .setPositiveButton("确定", null)
                .show()
        }
    }

    private fun navItem(title: String, glyph: String, selected: Boolean, action: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            addView(TextView(this@SettingsActivity).apply {
                text = glyph
                textSize = 19f
                gravity = Gravity.CENTER
                setTextColor(if (selected) Color.rgb(55, 125, 94) else Color.rgb(112, 125, 118))
            })
            addView(TextView(this@SettingsActivity).apply {
                text = title
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(if (selected) Color.rgb(55, 125, 94) else Color.rgb(112, 125, 118))
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            })
            setOnClickListener { action() }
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