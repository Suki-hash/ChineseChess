package com.sukihash.chinesechess

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import kotlin.math.min

class BoardView(context: Context, private val game: XiangqiGame, private val onMove: (Move) -> Unit) : View(context) {
    var localSide: Int = 1
    private var cell = 0f
    private var left = 0f
    private var top = 0f
    private var pulse = 0.5f
    private var thinking = false

    fun setThinking(value: Boolean) {
        if (thinking == value) return
        thinking = value
        if (value) {
            animator.cancel()
        } else if (isAttachedToWindow && !animator.isStarted) {
            animator.start()
        }
        invalidate()
    }

    private var boardTop = Color.rgb(248,225,184)
    private var boardBottom = Color.rgb(224,184,126)
    private var gridColor = Color.rgb(112,75,43)
    private var borderColor = Color.rgb(151,104,62)
    private var pieceTop = Color.rgb(255,250,232)
    private var pieceBottom = Color.rgb(222,192,143)
    private var pieceEdgeColor = Color.rgb(145,100,58)
    private var hintColor = Color.rgb(53,151,111)
    private var accentColor = Color.rgb(190,125,65)
    fun setPalette(top: Int, bottom: Int, grid: Int, border: Int, pTop: Int, pBottom: Int, edge: Int, hint: Int, accent: Int) {
        boardTop = top; boardBottom = bottom; gridColor = grid; borderColor = border
        pieceTop = pTop; pieceBottom = pBottom; pieceEdgeColor = edge; hintColor = hint; accentColor = accent
        gridPaint.color = gridColor; borderPaint.color = borderColor; textPaint.color = gridColor
        pieceEdge.color = pieceEdgeColor; hintPaint.color = Color.argb(155, Color.red(hintColor), Color.green(hintColor), Color.blue(hintColor))
        selectedPaint.color = Color.argb(230, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        lastPaint.color = Color.argb(190, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        invalidate()
    }

    private val boardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(91, 53, 29); strokeWidth = 1.5f; style = Paint.Style.STROKE
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(112, 65, 34); strokeWidth = 3f; style = Paint.Style.STROKE
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(91, 53, 29); textAlign = Paint.Align.CENTER; typeface = Typeface.create("serif", Typeface.BOLD)
    }
    private val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(174, 42, 35); textAlign = Paint.Align.CENTER; typeface = Typeface.create("serif", Typeface.BOLD)
    }
    private val blackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(39, 45, 42); textAlign = Paint.Align.CENTER; typeface = Typeface.create("serif", Typeface.BOLD)
    }
    private val pieceFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pieceEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(130, 83, 43); style = Paint.Style.STROKE; strokeWidth = 1.4f
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(155, 42, 128, 87) }
    private val lastPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 202, 142, 48); style = Paint.Style.STROKE; strokeWidth = 2.5f
    }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(230, 44, 137, 94); style = Paint.Style.STROKE; strokeWidth = 3f
    }
    private val chars = mapOf(
        'K' to "帅", 'A' to "仕", 'E' to "相", 'H' to "马", 'R' to "车", 'C' to "炮", 'P' to "兵",
        'k' to "将", 'a' to "士", 'e' to "象", 'h' to "马", 'r' to "车", 'c' to "炮", 'p' to "卒"
    )
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1150L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener { pulse = it.animatedValue as Float; invalidate() }
    }

    init {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        animator.start()
        contentDescription = "中国象棋棋盘"
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!thinking && !animator.isStarted) animator.start()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        cell = min(w / 9.15f, h / 10.15f).coerceAtLeast(1f)
        left = (w - cell * 8f) / 2f
        top = (h - cell * 9f) / 2f

        canvas.drawColor(Color.TRANSPARENT)
        val boardRect = RectF(left - cell * .34f, top - cell * .34f, left + cell * 8.34f, top + cell * 9.34f)
        boardPaint.shader = LinearGradient(boardRect.left, boardRect.top, boardRect.right, boardRect.bottom,
            boardTop, boardBottom, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(boardRect, cell * .16f, cell * .16f, boardPaint)
        boardPaint.shader = null
        canvas.drawRoundRect(boardRect, cell * .16f, cell * .16f, borderPaint)

        for (r in 0..9) canvas.drawLine(left, top + r * cell, left + 8 * cell, top + r * cell, gridPaint)
        for (c in 0..8) {
            canvas.drawLine(left + c * cell, top, left + c * cell, top + 4 * cell, gridPaint)
            canvas.drawLine(left + c * cell, top + 5 * cell, left + c * cell, top + 9 * cell, gridPaint)
        }
        canvas.drawLine(left, top + 4 * cell, left, top + 5 * cell, gridPaint)
        canvas.drawLine(left + 8 * cell, top + 4 * cell, left + 8 * cell, top + 5 * cell, gridPaint)
        canvas.drawLine(left + 3 * cell, top, left + 5 * cell, top + 2 * cell, gridPaint)
        canvas.drawLine(left + 5 * cell, top, left + 3 * cell, top + 2 * cell, gridPaint)
        canvas.drawLine(left + 3 * cell, top + 7 * cell, left + 5 * cell, top + 9 * cell, gridPaint)
        canvas.drawLine(left + 5 * cell, top + 7 * cell, left + 3 * cell, top + 9 * cell, gridPaint)

        textPaint.textSize = cell * .32f
        canvas.drawText("楚 河", left + cell * 2f, top + cell * 4.72f, textPaint)
        canvas.drawText("汉 界", left + cell * 6f, top + cell * 4.72f, textPaint)

        game.lastMove?.let { m ->
            lastPaint.strokeWidth = cell * .035f
            canvas.drawCircle(left + m.fc * cell, top + m.fr * cell, cell * (.43f + pulse * .025f), lastPaint)
            canvas.drawCircle(left + m.tc * cell, top + m.tr * cell, cell * (.43f + pulse * .025f), lastPaint)
        }

        game.selected?.let { (r, c) ->
            canvas.drawCircle(left + c * cell, top + r * cell, cell * (.47f + pulse * .025f), selectedPaint)
            game.legalMoves(game.board[r][c]?.side ?: localSide).filter { it.fr == r && it.fc == c }.forEach { move ->
                val x = left + move.tc * cell
                val y = top + move.tr * cell
                if (game.board[move.tr][move.tc] == null) {
                    canvas.drawCircle(x, y, cell * .105f, hintPaint)
                } else {
                    canvas.drawCircle(x, y, cell * .43f, selectedPaint)
                }
            }
        }

        for (r in 0..9) for (c in 0..8) {
            val p = game.board[r][c] ?: continue
            val x = left + c * cell
            val y = top + r * cell
            pieceFill.shader = LinearGradient(x - cell * .3f, y - cell * .35f, x + cell * .3f, y + cell * .35f,
                pieceTop, pieceBottom, Shader.TileMode.CLAMP)
            canvas.drawCircle(x + cell * .025f, y + cell * .045f, cell * .405f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(65, 48, 29, 15)
            })
            canvas.drawCircle(x, y, cell * .39f, pieceFill)
            pieceFill.shader = null
            canvas.drawCircle(x, y, cell * .39f, pieceEdge)
            canvas.drawCircle(x, y, cell * .33f, pieceEdge.apply { strokeWidth = 0.8f })
            val paint = if (p.side == 1) redPaint else blackPaint
            paint.textSize = cell * .54f
            canvas.drawText(chars[p.kind] ?: "?", x, y + cell * .185f, paint)
        }
    }

    private fun canSelect(piece: Piece?): Boolean {
        if (piece == null) return false
        val turnSide = if (game.redTurn) 1 else -1
        return piece.side == turnSide && (localSide == 0 || localSide == piece.side)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return true
        if (event.action != MotionEvent.ACTION_UP || cell <= 0f) return true
        val c = ((event.x - left) / cell + .5f).toInt()
        val r = ((event.y - top) / cell + .5f).toInt()
        if (r !in 0..9 || c !in 0..8) return true
        val chosen = game.selected
        if (chosen == null) {
            val p = game.board[r][c]
            if (canSelect(p)) game.selected = r to c
        } else {
            val move = Move(chosen.first, chosen.second, r, c)
            if (game.play(move)) onMove(move) else {
                val p = game.board[r][c]
                game.selected = if (canSelect(p)) r to c else null
            }
        }
        performClick()
        invalidate()
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
