package com.sukihash.chinesechess

import android.graphics.Color

/**
 * Shared visual tokens for the native View UI.
 *
 * Keep screen-specific layout out of this object. Match-screen themes can
 * extend these semantic colors without changing the game or board logic.
 */
internal object ChessUiTokens {
    val background: Int = Color.rgb(246, 242, 231)
    val surface: Int = Color.rgb(255, 252, 243)
    val surfaceAlt: Int = Color.rgb(232, 237, 223)
    val text: Int = Color.rgb(41, 56, 46)
    val muted: Int = Color.rgb(107, 125, 110)
    val primary: Int = Color.rgb(51, 110, 87)
    val primaryDark: Int = Color.rgb(33, 82, 64)
    val gold: Int = Color.rgb(184, 133, 64)
    val border: Int = Color.rgb(224, 219, 204)

    val heroText: Int = Color.rgb(255, 250, 235)
    val heroMuted: Int = Color.rgb(232, 235, 212)
    val heroAccent: Int = Color.rgb(199, 219, 199)
}
