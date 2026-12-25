package com.sukihash.chinesechess

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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
    private var animatingMove: Move? = null
    private var movingPiece: Piece? = null
    private var moveProgress = 1f
    private var effectProgress = 0f
    private val moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 230L
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener {
            moveProgress = it.animatedValue as Float
            effectProgress = moveProgress
            invalidate()
        }
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                animatingMove = null
                movingPiece = null
                invalidate()
            }
        })
    }

    fun animateLastMove() {
        val move = game.lastMove ?: return
        val piece = game.board[move.tr][move.tc] ?: return
        moveAnimator.cancel()
        animatingMove = move
        movingPiece = piece
        moveProgress = 0f
        effectProgress = 0f
        moveAnimator.start()
        invalidate()
    }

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
    private var snowySurface = false
    private val snowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(239, 247, 246)
        style = Paint.Style.FILL
    }
    private val snowEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(155, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1.2f
        strokeCap = Paint.Cap.ROUND
    }
    private val snowSpeckPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 248, 253, 252)
        style = Paint.Style.FILL
    }
    private val snowPaths = Array(4) { Path() }

    fun setPalette(top: Int, bottom: Int, grid: Int, border: Int, pTop: Int, pBottom: Int, edge: Int, hint: Int, accent: Int, snowy: Boolean = false) {
        boardTop = top; boardBottom = bottom; gridColor = grid; borderColor = border
        pieceTop = pTop; pieceBottom = pBottom; pieceEdgeColor = edge; hintColor = hint; accentColor = accent
        snowySurface = snowy
        gridPaint.color = gridColor; borderPaint.color = borderColor; textPaint.color = gridColor
        pieceEdge.color = pieceEdgeColor; hintPaint.color = Color.argb(155, Color.red(hintColor), Color.green(hintColor), Color.blue(hintColor))
        val selection = if (snowySurface) Color.rgb(116, 177, 202) else accentColor
        selectedPaint.color = Color.argb(225, Color.red(selection), Color.green(selection), Color.blue(selection))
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
        moveAnimator.cancel()
        animatingMove = null
        movingPiece = null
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
        cell = min(w / 8.68f, h / 9.68f).coerceAtLeast(1f)
        left = (w - cell * 8f) / 2f
        top = (h - cell * 9f) / 2f

        canvas.drawColor(Color.TRANSPARENT)
        val boardRect = RectF(left - cell * .34f, top - cell * .34f, left + cell * 8.34f, top + cell * 9.34f)
        boardPaint.shader = LinearGradient(boardRect.left, boardRect.top, boardRect.right, boardRect.bottom,
            boardTop, boardBottom, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(boardRect, cell * .16f, cell * .16f, boardPaint)
        boardPaint.shader = null
        canvas.drawRoundRect(boardRect, cell * .16f, cell * .16f, borderPaint)

        // Subtle wood grain and a double inset frame add depth without obscuring the grid.
        val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(18, 92, 55, 25); strokeWidth = 1f
        }
        for (i in 1..18) {
            val gx = boardRect.left + boardRect.width() * i / 19f
            canvas.drawLine(gx, boardRect.top + cell * .08f, gx - cell * .08f, boardRect.bottom - cell * .08f, grainPaint)
        }
        val inset = RectF(boardRect).apply { inset(cell * .075f, cell * .075f) }
        canvas.drawRoundRect(inset, cell * .1f, cell * .1f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 255, 248, 222); style = Paint.Style.STROKE; strokeWidth = cell * .018f
        })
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

        if (snowySurface) drawSnowDrifts(canvas, boardRect)

        // Traditional position markers for cannons and soldiers.
        val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = gridColor; strokeWidth = cell * .018f }
        val markerPoints = listOf(1 to 2, 7 to 2, 1 to 7, 7 to 7, 0 to 3, 2 to 3, 4 to 3, 6 to 3, 8 to 3, 0 to 6, 2 to 6, 4 to 6, 6 to 6, 8 to 6)
        markerPoints.forEach { (c, r) ->
            val x = left + c * cell; val y = top + r * cell; val d = cell * .07f; val gap = cell * .12f
            if (c > 0) { canvas.drawLine(x-gap, y-d, x-gap, y+d, markerPaint); canvas.drawLine(x-gap, y-d, x-gap-d, y-d, markerPaint); canvas.drawLine(x-gap, y+d, x-gap-d, y+d, markerPaint) }
            if (c < 8) { canvas.drawLine(x+gap, y-d, x+gap, y+d, markerPaint); canvas.drawLine(x+gap, y-d, x+gap+d, y-d, markerPaint); canvas.drawLine(x+gap, y+d, x+gap+d, y+d, markerPaint) }
        }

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

        // Capture and check effects are deliberately restrained so the board remains readable.
        val activeMove = animatingMove
        if (activeMove != null && game.lastCaptured != null) {
            val x = left + activeMove.tc * cell
            val y = top + activeMove.tr * cell
            val radius = cell * (.18f + effectProgress * .34f)
            val alpha = (190 * (1f - effectProgress)).toInt().coerceIn(0, 190)
            canvas.drawCircle(x, y, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alpha, 220, 105, 42); style = Paint.Style.STROKE; strokeWidth = cell * .045f
            })
        }
        if (game.lastMoveGaveCheck) {
            val checkedSide = if (game.redTurn) 1 else -1
            for (r in 0..9) for (c in 0..8) {
                val p = game.board[r][c] ?: continue
                if (p.side == checkedSide && p.kind.lowercaseChar() == 'k') {
                    val alpha = (90 + pulse * 100).toInt().coerceIn(90, 190)
                    canvas.drawCircle(left + c * cell, top + r * cell, cell * .48f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(alpha, 205, 52, 42); style = Paint.Style.STROKE; strokeWidth = cell * .055f
                    })
                }
            }
        }

        for (r in 0..9) for (c in 0..8) {
            if (activeMove != null && r == activeMove.tr && c == activeMove.tc) continue
            val p = game.board[r][c] ?: continue
            drawPiece(canvas, p, left + c * cell, top + r * cell)
        }
        if (activeMove != null) {
            val p = movingPiece
            if (p != null) {
                val x = left + (activeMove.fc + (activeMove.tc - activeMove.fc) * moveProgress) * cell
                val y = top + (activeMove.fr + (activeMove.tr - activeMove.fr) * moveProgress) * cell
                drawPiece(canvas, p, x, y)
            }
        }
    }


    /**
     * Irregular snow banks overlap selected wood grain and short grid segments.
     * Their centers stay between intersections so pieces and move markers remain readable.
     */
    private fun drawSnowDrifts(canvas: Canvas, boardRect: RectF) {
        val c = cell
        val right = left + 8f * c
        val bottom = top + 9f * c
        val save = canvas.save()
        canvas.clipRoundRect(boardRect, c * .15f, c * .15f)

        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(42, 57, 83, 92)
            style = Paint.Style.FILL
            setShadowLayer(c * .055f, 0f, c * .025f, Color.argb(65, 54, 75, 82))
        }
        val snow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, boardRect.top, 0f, boardRect.top + c * .42f,
                intArrayOf(Color.rgb(250, 253, 251), Color.rgb(220, 235, 236)), null, Shader.TileMode.CLAMP)
            style = Paint.Style.FILL
        }
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = c * .018f
            strokeCap = Paint.Cap.ROUND
        }

        fun drift(cx: Float, cy: Float, rx: Float, ry: Float, seed: Float) {
            val p = Path().apply {
                moveTo(cx - rx, cy + ry * .12f)
                cubicTo(cx - rx * .88f, cy - ry * .42f, cx - rx * .52f, cy - ry * .72f, cx - rx * .22f, cy - ry * .48f)
                cubicTo(cx + rx * .02f, cy - ry * 1.02f, cx + rx * .38f, cy - ry * .62f, cx + rx * .52f, cy - ry * .36f)
                cubicTo(cx + rx * .92f, cy - ry * .48f, cx + rx * 1.08f, cy - ry * .02f, cx + rx * .86f, cy + ry * .22f)
                cubicTo(cx + rx * .48f, cy + ry * .60f, cx - rx * .48f, cy + ry * .58f, cx - rx, cy + ry * .12f)
                close()
            }
            canvas.drawPath(p, shadow)
            canvas.drawPath(p, snow)
            canvas.drawPath(p, rim)
            val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(90, 255, 255, 255)
                strokeWidth = c * .012f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(cx - rx * .48f, cy - ry * .20f, cx - rx * .12f, cy - ry * .36f, glint)
        }

        // Larger banks sit on the wooden frame and corners.
        drift(boardRect.left + c * .52f, boardRect.top + c * .12f, c * .56f, c * .19f, 0f)
        drift(boardRect.right - c * .58f, boardRect.top + c * .13f, c * .62f, c * .20f, 1f)
        drift(boardRect.left + c * .55f, boardRect.bottom - c * .13f, c * .60f, c * .20f, 2f)
        drift(boardRect.right - c * .52f, boardRect.bottom - c * .12f, c * .58f, c * .19f, 3f)

        // Small drifts soften only short grid sections between intersections.
        drift(left + c * 2.48f, top + c * 2f, c * .31f, c * .105f, 4f)
        drift(left + c * 5.58f, top + c * 7f, c * .34f, c * .10f, 5f)
        drift(left + c * 6.48f, top + c * 4.48f, c * .27f, c * .09f, 6f)

        canvas.restoreToCount(save)
    }

    private fun drawPiece(canvas: Canvas, p: Piece, x: Float, y: Float) {
        pieceFill.shader = LinearGradient(x - cell * .3f, y - cell * .35f, x + cell * .3f, y + cell * .35f,
            pieceTop, pieceBottom, Shader.TileMode.CLAMP)
        canvas.drawCircle(x + cell * .025f, y + cell * .045f, cell * .415f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 48, 29, 15)
        })
        canvas.drawCircle(x, y, cell * .39f, pieceFill)
        pieceFill.shader = null
        canvas.drawCircle(x, y, cell * .39f, pieceEdge)
        canvas.drawCircle(x, y, cell * .335f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, 255, 255, 255); style = Paint.Style.STROKE; strokeWidth = cell * .012f
        })
        pieceEdge.strokeWidth = cell * .014f
        canvas.drawCircle(x, y, cell * .33f, pieceEdge)
        val paint = if (p.side == 1) redPaint else blackPaint
        paint.textSize = cell * .54f
        canvas.drawText(chars[p.kind] ?: "?", x, y + cell * .185f, paint)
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
