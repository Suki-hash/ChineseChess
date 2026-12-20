package com.sukihash.chinesechess

import kotlin.math.abs

data class Move(val fr: Int, val fc: Int, val tr: Int, val tc: Int)
data class Piece(val side: Int, val kind: Char)

class XiangqiGame {
    val board = Array(10) { arrayOfNulls<Piece>(9) }
    var redTurn = true
    var selected: Pair<Int, Int>? = null
    var lastMove: Move? = null
    var lastCaptured: Piece? = null
    var lastMoveGaveCheck: Boolean = false
    var message = "红方先行"
    var finished = false
    private data class PositionSnapshot(
        val board: Array<Array<Piece?>>,
        val redTurn: Boolean,
        val lastMove: Move?,
        val lastCaptured: Piece?,
        val lastMoveGaveCheck: Boolean,
        val message: String,
        val finished: Boolean
    )
    private val history = ArrayDeque<PositionSnapshot>()
    val canUndo: Boolean get() = history.isNotEmpty()

    init { reset() }

    fun reset() {
        for (r in 0..9) for (c in 0..8) board[r][c] = null
        val back = "rheakaehr"
        for (c in 0..8) {
            board[0][c] = Piece(-1, back[c])
            board[9][c] = Piece(1, back[c].uppercaseChar())
            board[3][c] = if (c % 2 == 0) Piece(-1, 'p') else null
            board[6][c] = if (c % 2 == 0) Piece(1, 'P') else null
        }
        board[2][1] = Piece(-1, 'c'); board[2][7] = Piece(-1, 'c')
        board[7][1] = Piece(1, 'C'); board[7][7] = Piece(1, 'C')
        redTurn = true; selected = null; lastMove = null; lastCaptured = null; lastMoveGaveCheck = false; finished = false; message = "红方先行"
        history.clear()
    }

    fun legalMoves(side: Int = if (redTurn) 1 else -1): List<Move> {
        val out = mutableListOf<Move>()
        for (r in 0..9) for (c in 0..8) {
            val p = board[r][c] ?: continue
            if (p.side != side) continue
            for ((tr, tc) in candidateTargets(r, c, p)) {
                val m = Move(r, c, tr, tc)
                if (pseudoLegal(m, p) && !leavesInCheck(m, side)) out.add(m)
            }
        }
        return out
    }

    // Generate only destinations that can be reached by this piece's movement pattern.
    // pseudoLegal remains the final authority for blockers, palace limits and captures.
    private fun candidateTargets(r: Int, c: Int, p: Piece): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>(24)
        fun add(tr: Int, tc: Int) {
            if (inside(tr, tc)) out.add(tr to tc)
        }
        when (p.kind.lowercaseChar()) {
            'k', 'a' -> {
                for (dr in -1..1) for (dc in -1..1) {
                    if (abs(dr) + abs(dc) == 1 || (p.kind.lowercaseChar() == 'a' && abs(dr) == 1 && abs(dc) == 1)) {
                        add(r + dr, c + dc)
                    }
                }
            }
            'e' -> {
                for (dr in listOf(-2, 2)) for (dc in listOf(-2, 2)) add(r + dr, c + dc)
            }
            'h' -> {
                add(r - 2, c - 1); add(r - 2, c + 1)
                add(r + 2, c - 1); add(r + 2, c + 1)
                add(r - 1, c - 2); add(r - 1, c + 2)
                add(r + 1, c - 2); add(r + 1, c + 2)
            }
            'r', 'c' -> {
                val directions = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
                for ((dr, dc) in directions) {
                    var tr = r + dr
                    var tc = c + dc
                    while (inside(tr, tc)) {
                        add(tr, tc)
                        if (board[tr][tc] != null) {
                            if (p.kind.lowercaseChar() == 'r') break
                        }
                        tr += dr
                        tc += dc
                    }
                }
            }
            'p' -> {
                val forward = if (p.side == 1) -1 else 1
                add(r + forward, c)
                if ((p.side == 1 && r <= 4) || (p.side == -1 && r >= 5)) {
                    add(r, c - 1); add(r, c + 1)
                }
            }
        }
        return out
    }
    private fun inside(r:Int,c:Int) = r in 0..9 && c in 0..8
    private fun palace(r:Int,c:Int,side:Int) = c in 3..5 && if (side == 1) r in 7..9 else r in 0..2
    private fun pseudoLegal(m:Move,p:Piece):Boolean {
        if (!inside(m.tr,m.tc) || (m.fr==m.tr && m.fc==m.tc)) return false
        val target=board[m.tr][m.tc]
        if (target?.side == p.side) return false
        val dr=m.tr-m.fr; val dc=m.tc-m.fc
        return when(p.kind.lowercaseChar()) {
            'k' -> abs(dr)+abs(dc)==1 && palace(m.tr,m.tc,p.side)
            'a' -> abs(dr)==1 && abs(dc)==1 && palace(m.tr,m.tc,p.side)
            'e' -> abs(dr)==2 && abs(dc)==2 && (if(p.side==1) m.tr>=5 else m.tr<=4) && board[m.fr+dr/2][m.fc+dc/2]==null
            'h' -> {
                if (abs(dr)==2 && abs(dc)==1) board[m.fr+dr/2][m.fc]==null
                else if (abs(dr)==1 && abs(dc)==2) board[m.fr][m.fc+dc/2]==null else false
            }
            'r' -> (dr==0 || dc==0) && countBetween(m)==0
            'c' -> if (dr!=0 && dc!=0 || (dr==0 && dc==0)) false else {
                val n=countBetween(m)
                if(target==null) n==0 else n==1
            }
            'p' -> if(p.side==1) {
                (dr==-1 && dc==0) || (m.fr<=4 && dr==0 && abs(dc)==1)
            } else {
                (dr==1 && dc==0) || (m.fr>=5 && dr==0 && abs(dc)==1)
            }
            else -> false
        }
    }
    private fun countBetween(m:Move):Int {
        var n=0
        if(m.fr==m.tr) {
            for(c in minOf(m.fc,m.tc)+1 until maxOf(m.fc,m.tc)) if(board[m.fr][c]!=null) n++
        } else if(m.fc==m.tc) {
            for(r in minOf(m.fr,m.tr)+1 until maxOf(m.fr,m.tr)) if(board[r][m.fc]!=null) n++
        }
        return n
    }
    private fun leavesInCheck(m:Move,side:Int):Boolean {
        val a=board[m.fr][m.fc]; val b=board[m.tr][m.tc]
        board[m.tr][m.tc]=a; board[m.fr][m.fc]=null
        val check=inCheck(side)
        board[m.fr][m.fc]=a; board[m.tr][m.tc]=b
        return check
    }
    fun inCheck(side:Int):Boolean {
        var king:Pair<Int,Int>?=null
        for(r in 0..9) for(c in 0..8) if(board[r][c]?.let { it.side==side && it.kind.lowercaseChar()=='k' }==true) king=r to c
        val k=king ?: return true
        // The two generals may not face each other on an unobstructed file.
        for(r in 0..9) {
            val p=board[r][k.second]
            if(p?.kind?.lowercaseChar()=='k' && p.side!=side) {
                val lo=minOf(r,k.first)+1
                val hi=maxOf(r,k.first)
                if((lo until hi).none { board[it][k.second]!=null }) return true
            }
        }
        for(r in 0..9) for(c in 0..8) {
            val p=board[r][c] ?: continue
            if(p.side!=side && pseudoLegal(Move(r,c,k.first,k.second),p)) return true
        }
        return false
    }
    fun play(m:Move):Boolean {
        if(finished || !legalMoves().contains(m)) return false
        history.addLast(PositionSnapshot(copyPosition(), redTurn, lastMove, lastCaptured, lastMoveGaveCheck, message, finished))
        val captured=board[m.tr][m.tc]
        board[m.tr][m.tc]=board[m.fr][m.fc]; board[m.fr][m.fc]=null
        lastMove=m; lastCaptured=captured; selected=null; redTurn=!redTurn
        val side=if(redTurn)1 else -1
        lastMoveGaveCheck = inCheck(side)
        val moves=legalMoves(side)
        if(moves.isEmpty()) { finished=true; message=if(inCheck(side)) (if(side==1)"红方被将死，黑方胜" else "黑方被将死，红方胜") else "无棋可走，和棋" }
        else message=(if(redTurn)"红方" else "黑方") + if(inCheck(side)) "被将军" else "走棋"
        if(captured?.kind?.lowercaseChar()=='k') { finished=true; message=if(captured.side==1)"黑方胜" else "红方胜" }
        return true
    }
    fun undoLast(): Boolean {
        val snapshot = history.removeLastOrNull() ?: return false
        for (r in 0..9) for (c in 0..8) board[r][c] = snapshot.board[r][c]
        redTurn = snapshot.redTurn
        lastMove = snapshot.lastMove
        lastCaptured = snapshot.lastCaptured
        lastMoveGaveCheck = snapshot.lastMoveGaveCheck
        message = snapshot.message
        finished = snapshot.finished
        selected = null
        return true
    }

    /**
     * Creates an isolated position for background AI analysis.
     * Search mutates its own board while exploring moves, never the board being rendered.
     */
    fun copyForAnalysis(): XiangqiGame {
        val copy = XiangqiGame()
        for (r in 0..9) for (c in 0..8) copy.board[r][c] = board[r][c]
        copy.redTurn = redTurn
        copy.selected = null
        copy.lastMove = lastMove
        copy.lastCaptured = lastCaptured
        copy.lastMoveGaveCheck = lastMoveGaveCheck
        copy.message = message
        copy.finished = finished
        return copy
    }

    // AI levels: 1 beginner, 2 normal, 3 hard, 4 expert, 5 master.
    // Iterative deepening guarantees a usable move even when the time budget expires.
    private class SearchContext(val deadlineNanos: Long) {
        var nodes: Int = 0
    }

    private object SearchTimeout : RuntimeException()

    fun chooseAiMove(difficulty: Int = 2): Move? {
        val level = difficulty.coerceIn(1, 5)
        val moves = legalMoves(-1)
        if (moves.isEmpty()) return null
        if (level == 1) {
            val ranked = moves.sortedByDescending { moveOrder(it) }.take(10)
            return ranked.random()
        }

        val maxDepth = when (level) { 2 -> 3; 3 -> 4; 4 -> 5; else -> 6 }
        val width = when (level) { 2 -> 10; 3 -> 14; 4 -> 18; else -> 24 }
        val timeLimitMs = when (level) { 2 -> 400L; 3 -> 800L; 4 -> 1400L; else -> 2200L }
        val deadline = System.nanoTime() + timeLimitMs * 1_000_000L
        val context = SearchContext(deadline)
        val ordered = orderMoves(moves).take(width)
        var bestMove: Move = ordered.firstOrNull() ?: moves.first()

        for (depth in 1..maxDepth) {
            var iterationBest: Move? = null
            var iterationBestScore = Int.MIN_VALUE
            var alpha = -1_000_000
            try {
                for (move in ordered) {
                    checkSearchTime(context)
                    val undo = applySearchMove(move)
                    val score = try {
                        -search(depth - 1, 1, -1_000_000, -alpha, width, context)
                    } finally {
                        undoSearchMove(move, undo)
                    }
                    if (score > iterationBestScore) {
                        iterationBestScore = score
                        iterationBest = move
                    }
                    if (score > alpha) alpha = score
                }
                if (iterationBest != null) bestMove = iterationBest
            } catch (_: SearchTimeout) {
                break
            }
        }
        return bestMove
    }

    private fun checkSearchTime(context: SearchContext) {
        context.nodes++
        if ((context.nodes and 15) == 0 && System.nanoTime() >= context.deadlineNanos) {
            throw SearchTimeout
        }
    }

    private fun moveOrder(move: Move): Int {
        val target = board[move.tr][move.tc]
        val attacker = board[move.fr][move.fc]
        return (target?.let { pieceValue(it.kind) } ?: 0) * 10 -
            (attacker?.let { pieceValue(it.kind) } ?: 0) +
            (4 - abs(4 - move.tc)) * 2
    }

    private fun orderMoves(moves: List<Move>): List<Move> = moves.sortedByDescending { moveOrder(it) }

    private fun pieceValue(kind: Char): Int = when (kind.lowercaseChar()) {
        'k' -> 20000; 'r' -> 1000; 'c' -> 500; 'h' -> 450; 'e', 'a' -> 220; 'p' -> 100; else -> 0
    }

    private fun evaluate(side: Int): Int {
        var score = 0
        for (r in 0..9) for (c in 0..8) {
            val p = board[r][c] ?: continue
            val sign = if (p.side == side) 1 else -1
            var positional = 0
            when (p.kind.lowercaseChar()) {
                'p' -> positional += if (p.side == 1) (9 - r) * 5 else r * 5
                'h', 'c' -> positional += (4 - abs(4 - c)) * 3
                'r' -> positional += (4 - abs(4 - c)) * 2
            }
            score += sign * (pieceValue(p.kind) + positional)
        }
        return score
    }

    private fun search(
        depth: Int,
        side: Int,
        alphaStart: Int,
        betaStart: Int,
        width: Int,
        context: SearchContext
    ): Int {
        checkSearchTime(context)
        if (depth <= 0) return evaluate(side)
        val moves = orderMoves(legalMoves(side)).take(width)
        if (moves.isEmpty()) return if (inCheck(side)) -900_000 else 0
        var alpha = alphaStart
        val beta = betaStart
        var best = Int.MIN_VALUE
        for (move in moves) {
            val undo = applySearchMove(move)
            val score = try {
                -search(depth - 1, -side, -beta, -alpha, width, context)
            } finally {
                undoSearchMove(move, undo)
            }
            if (score > best) best = score
            if (score > alpha) alpha = score
            if (alpha >= beta) break
        }
        return best
    }

    private data class SearchUndo(val moved: Piece?, val captured: Piece?)

    private fun applySearchMove(move: Move): SearchUndo {
        val undo = SearchUndo(board[move.fr][move.fc], board[move.tr][move.tc])
        board[move.tr][move.tc] = undo.moved
        board[move.fr][move.fc] = null
        return undo
    }

    private fun undoSearchMove(move: Move, undo: SearchUndo) {
        board[move.fr][move.fc] = undo.moved
        board[move.tr][move.tc] = undo.captured
    }

    fun copyPosition(): Array<Array<Piece?>> = Array(10) { r -> Array(9) { c -> board[r][c] } }
}
