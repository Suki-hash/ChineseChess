package com.sukihash.chinesechess

import kotlin.math.abs
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class Move(val fr: Int, val fc: Int, val tr: Int, val tc: Int)
data class Piece(val side: Int, val kind: Char)

/**
 * Conservative device profile for native Android CPUs.
 * Runtime.maxMemory is the app heap limit, not total physical RAM, so it is
 * used together with the available processor count rather than alone.
 */
internal data class EnginePerformanceProfile(
    val tier: String,
    val workers: Int,
    val tableSize: Int,
    val level6BudgetMs: Long,
    val level7BudgetMs: Long,
    val level6Depth: Int,
    val level7Depth: Int
) {
    companion object {
        fun detect(): EnginePerformanceProfile {
            val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            val heapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
            return when {
                cores <= 4 || heapMb <= 192L -> EnginePerformanceProfile(
                    "省电", 2, 1 shl 12, 1_600L, 2_500L, 10, 14
                )
                cores <= 6 || heapMb <= 256L -> EnginePerformanceProfile(
                    "均衡", 3, 1 shl 13, 2_200L, 3_500L, 11, 15
                )
                else -> EnginePerformanceProfile(
                    "性能", 4, 1 shl 14, 2_800L, 5_000L, 12, 16
                )
            }
        }
    }
}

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
    private val moveHistory = ArrayList<Move>()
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
        moveHistory.clear()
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
        moveHistory.add(m)
        board[m.tr][m.tc]=board[m.fr][m.fc]; board[m.fr][m.fc]=null
        lastMove=m; lastCaptured=captured; selected=null; redTurn=!redTurn
        val side=if(redTurn)1 else -1
        lastMoveGaveCheck = inCheck(side)
        val moves=legalMoves(side)
        if (moves.isEmpty()) {
            finished = true
            val sideName = if (side == 1) "红方" else "黑方"
            val winnerName = if (side == 1) "黑方" else "红方"
            message = if (inCheck(side)) {
                "${sideName}被将死，${winnerName}胜"
            } else {
                "${sideName}困毙，${winnerName}胜"
            }
        } else {
            message = (if (redTurn) "红方" else "黑方") + if (inCheck(side)) "被将军" else "走棋"
        }
        if(captured?.kind?.lowercaseChar()=='k') { finished=true; message=if(captured.side==1)"黑方胜" else "红方胜" }
        return true
    }
    /** Stable position fingerprint shared by LAN peers; excludes UI/history metadata. */
    fun positionHash(): Long {
        var hash = -3750763034362895579L
        fun mix(value: Int) {
            hash = hash xor value.toLong()
            hash *= 1099511628211L
        }
        for (r in 0..9) for (c in 0..8) {
            val piece = board[r][c]
            mix(if (piece == null) 0 else (piece.side + 2) * 31 + piece.kind.code)
        }
        mix(if (redTurn) 1 else 2)
        return hash and Long.MAX_VALUE
    }

    /** Current legal move line from the standard starting position, suitable for LAN snapshots. */
    fun exportReplayMoves(): List<Move> = moveHistory.toList()

    /** Restore a snapshot by replaying its move line so undo history remains available. */
    fun restoreReplayMoves(moves: List<Move>): Boolean {
        if (moves.size > 4096) return false
        reset()
        for (move in moves) {
            if (!play(move)) {
                reset()
                return false
            }
        }
        return true
    }

    fun undoLast(): Boolean {
        val snapshot = history.removeLastOrNull() ?: return false
        if (moveHistory.isNotEmpty()) moveHistory.removeAt(moveHistory.lastIndex)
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
        copy.moveHistory.addAll(moveHistory)
        return copy
    }

    // AI levels: 1 beginner through 7 grandmaster.
    // Iterative deepening guarantees a usable move even when the time budget expires.
    private class SearchContext(val deadlineNanos: Long, initialHash: Long, tableSize: Int = 1 shl 16) {
        var nodes: Int = 0
        var hash: Long = initialHash
        val table = arrayOfNulls<TTEntry>(tableSize)
    }

    private data class TTEntry(val key: Long, val depth: Int, val score: Int, val flag: Int, val bestMove: Move?)

    private object SearchZobrist {
        private val keys = Array(2) { Array(7) { LongArray(90) } }
        val sideKey: Long
        init {
            var state = 0x6A09E667F3BCC909L
            fun next(): Long {
                state += -7046029254386353131L
                var z = state
                z = (z xor (z ushr 30)) * -4658895280553007687L
                z = (z xor (z ushr 27)) * -7723592293110705685L
                return z xor (z ushr 31)
            }
            for (side in 0..1) for (kind in 0..6) for (sq in 0 until 90) keys[side][kind][sq] = next()
            sideKey = next()
        }
        fun piece(side: Int, kind: Char, square: Int): Long = keys[if (side == 1) 1 else 0][kindIndex(kind)][square]
        private fun kindIndex(kind: Char): Int = when (kind.lowercaseChar()) {
            'k' -> 0; 'a' -> 1; 'e' -> 2; 'h' -> 3; 'r' -> 4; 'c' -> 5; 'p' -> 6; else -> 0
        }
    }

    private object SearchTimeout : RuntimeException()

    /** Export the current board in Pikafish's Xiangqi FEN notation. */
    fun toPikafishFen(): String {
        val rows = (0..9).map { row ->
            val encoded = StringBuilder()
            var empty = 0
            for (col in 0..8) {
                val piece = board[row][col]
                if (piece == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        encoded.append(empty)
                        empty = 0
                    }
                    val kind = when (piece.kind.lowercaseChar()) {
                        'h' -> 'n' // Our internal horse is h; Pikafish uses n.
                        'e' -> 'b' // Our internal elephant is e; Pikafish uses b.
                        else -> piece.kind.lowercaseChar()
                    }
                    encoded.append(if (piece.side == 1) kind.uppercaseChar() else kind)
                }
            }
            if (empty > 0) encoded.append(empty)
            encoded.toString()
        }
        return rows.joinToString("/") + if (redTurn) " w" else " b"
    }

    /** Export the complete move history so Pikafish can apply repetition rules correctly. */
    fun toPikafishPositionCommand(): String {
        if (moveHistory.isEmpty()) return "startpos"
        val moves = moveHistory.joinToString(" ") { move ->
            "${'a' + move.fc}${9 - move.fr}${'a' + move.tc}${9 - move.tr}"
        }
        return "startpos moves $moves"
    }
    /** Convert Pikafish UCI coordinates (a0-i9, red's home rank is 0) to our board indices. */
    fun parsePikafishMove(value: String): Move? {
        val token = value.trim()
        if (token.length < 4 || token == "(none)" || token == "0000") return null
        val fromCol = token[0] - 'a'
        val fromRank = token[1] - '0'
        val toCol = token[2] - 'a'
        val toRank = token[3] - '0'
        if (fromCol !in 0..8 || toCol !in 0..8 || fromRank !in 0..9 || toRank !in 0..9) return null
        return Move(9 - fromRank, fromCol, 9 - toRank, toCol)
    }

    fun chooseAiMove(difficulty: Int = 2, timeBudgetMs: Long? = null, preferredMove: Move? = null, side: Int = -1): Move? {
        val searchSide = if (side >= 0) 1 else -1
        val level = difficulty.coerceIn(1, 7)
        val moves = legalMoves(searchSide)
        if (moves.isEmpty()) return null
        if (level >= 6) {
            val profile = EnginePerformanceProfile.detect()
            val budget = timeBudgetMs ?: if (level == 7) profile.level7BudgetMs else profile.level6BudgetMs
            val depthLimit = if (level == 7) profile.level7Depth else profile.level6Depth
            return chooseParallelAiMove(
                moves, budget, preferredMove, depthLimit, profile.tableSize, profile.workers, searchSide
            )
        }
        if (level == 1) {
            val ranked = orderMoves(moves)
            return (if (inCheck(searchSide)) ranked else ranked.take(10)).random()
        }

        val maxDepth = when (level) { 2 -> 3; 3 -> 4; 4 -> 5; else -> 7 }
        val width = when (level) { 2 -> 10; 3 -> 14; 4 -> 18; else -> 28 }
        val timeLimitMs = when (level) { 2 -> 400L; 3 -> 800L; 4 -> 1400L; else -> 2600L }
        val deadline = System.nanoTime() + (timeBudgetMs ?: timeLimitMs) * 1_000_000L
        val context = SearchContext(deadline, calculateSearchHash(searchSide))
        val rankedMoves = orderMoves(moves)
        // If the AI is in check, every legal move is an evasion. Do not let
        // the root width limit discard a potentially critical defense.
        val ordered = if (inCheck(searchSide)) rankedMoves else rankedMoves.take(width)
        var bestMove: Move = ordered.firstOrNull() ?: moves.first()

        for (depth in 1..maxDepth) {
            var iterationBest: Move? = null
            var iterationBestScore = Int.MIN_VALUE
            var alpha = -1_000_000
            try {
                for (move in ordered) {
                    checkSearchTime(context)
                    val undo = applySearchMove(move, context)
                    val score = try {
                        -search(depth - 1, -searchSide, -1_000_000, -alpha, width, context)
                    } finally {
                        undoSearchMove(move, undo, context)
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


    /**
     * Root-parallel extreme search. Each root move gets an isolated board and
     * transposition table; workers never mutate another worker's position.
     */
    private fun chooseParallelAiMove(
        moves: List<Move>,
        timeBudgetMs: Long,
        preferredMove: Move? = null,
        maxDepth: Int = 12,
        tableSize: Int = 1 shl 13,
        workerCount: Int = 3,
        side: Int = -1
    ): Move? {
        if (moves.isEmpty()) return null
        val deadline = System.nanoTime() + timeBudgetMs.coerceAtLeast(100L) * 1_000_000L
        val rankedMoves = orderMoves(moves)
        val ordered = if (preferredMove != null && preferredMove in rankedMoves) {
            listOf(preferredMove) + rankedMoves.filter { it != preferredMove }
        } else {
            rankedMoves
        }
        var bestMove = ordered.first()
        val contexts = ordered.associateWith {
            SearchContext(deadline, calculateSearchHash(side), tableSize)
        }
        val executor = Executors.newFixedThreadPool(minOf(workerCount.coerceIn(1, 4), ordered.size))
        val completion = ExecutorCompletionService<Pair<Move, Int>>(executor)
        try {
            for (depth in 1..maxDepth) {
                if (System.nanoTime() >= deadline) break
                var submitted = 0
                for (move in ordered) {
                    val context = contexts.getValue(move)
                    completion.submit(Callable {
                        val position = copyForAnalysis()
                        val undo = position.applySearchMove(move, context)
                        val score = try {
                            -position.search(depth - 1, -side, -1_000_000, 1_000_000, Int.MAX_VALUE, context)
                        } finally {
                            position.undoSearchMove(move, undo, context)
                        }
                        move to score
                    })
                    submitted++
                }
                var completed = 0
                var successful = 0
                var iterationBest: Move? = null
                var iterationBestScore = Int.MIN_VALUE
                var timedOut = false
                while (completed < submitted) {
                    val remaining = deadline - System.nanoTime()
                    if (remaining <= 0L) {
                        timedOut = true
                        break
                    }
                    val future = completion.poll(remaining, TimeUnit.NANOSECONDS)
                    if (future == null) {
                        timedOut = true
                        break
                    }
                    try {
                        val (move, score) = future.get()
                        completed++
                        successful++
                        if (score > iterationBestScore) {
                            iterationBestScore = score
                            iterationBest = move
                        }
                    } catch (_: Exception) {
                        completed++
                    }
                }
                if (timedOut || completed != submitted || successful != submitted) break
                if (iterationBest != null) bestMove = iterationBest
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            executor.shutdownNow()
            executor.awaitTermination(100, TimeUnit.MILLISECONDS)
        }
        return bestMove
    }


    /**
     * Searches a small set of likely human moves while the human is thinking.
     * Results are reported incrementally and are safe to reuse only for the
     * exact human move that was predicted.
     */
    fun ponderResponses(
        difficulty: Int = 6,
        maxCandidates: Int = 3,
        perCandidateBudgetMs: Long = 350L,
        onResult: (Move, Move) -> Unit
    ) {
        if (!redTurn || finished) return
        val candidates = legalMoves(1)
            .sortedByDescending { moveOrder(it) }
            .take(maxCandidates.coerceIn(1, 4))
        for (humanMove in candidates) {
            if (Thread.currentThread().isInterrupted) return
            val predicted = copyForAnalysis()
            if (!predicted.play(humanMove) || predicted.finished) continue
            val reply = try {
                predicted.chooseAiMove(difficulty, perCandidateBudgetMs)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            } catch (_: Exception) {
                null
            }
            if (reply != null && !Thread.currentThread().isInterrupted) onResult(humanMove, reply)
        }
    }

    private fun checkSearchTime(context: SearchContext) {
        context.nodes++
        if (Thread.currentThread().isInterrupted ||
            ((context.nodes and 15) == 0 && System.nanoTime() >= context.deadlineNanos)
        ) {
            throw SearchTimeout
        }
    }

    private fun moveOrder(move: Move): Int {
        val target = board[move.tr][move.tc]
        val attacker = board[move.fr][move.fc]
        val tactical = if (attacker != null && moveGivesCheck(move, attacker.side)) 1_400 else 0
        return tactical +
            (target?.let { pieceValue(it.kind) } ?: 0) * 10 -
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
        // A position with no legal move is a loss in Chinese chess, whether
        // the side to move is in check (checkmate) or stalemated (困毙).
        // Detect terminal positions before the horizon evaluation as well.
        if (depth <= 0) {
            // Do not stop at a quiet material evaluation: forcing checks and
            // captures at the horizon are exactly where short forced mates hide.
            return quiescence(alphaStart, betaStart, side, context, 6)
        }

        val alphaOriginal = alphaStart
        var alpha = alphaStart
        var beta = betaStart
        val slot = (context.hash xor (context.hash ushr 32)).toInt() and (context.table.size - 1)
        val cached = context.table[slot]?.takeIf { it.key == context.hash }
        if (cached != null && cached.depth >= depth) {
            when (cached.flag) {
                TT_EXACT -> return cached.score
                TT_LOWER -> alpha = maxOf(alpha, cached.score)
                TT_UPPER -> beta = minOf(beta, cached.score)
            }
            if (alpha >= beta) return cached.score
        }

        val allMoves = orderMoves(legalMoves(side))
        if (allMoves.isEmpty()) return -900_000
        val ttMove = cached?.bestMove
        // Never prune legal evasions: a quiet defensive move may be the only
        // way to escape a forced mate, and must not be removed by width limits.
        val moves = if (inCheck(side)) {
            allMoves
        } else if (ttMove != null) {
            (listOf(ttMove) + allMoves.filter { it != ttMove }).take(width)
        } else {
            allMoves.take(width)
        }
        var best = Int.MIN_VALUE
        var bestMove: Move? = null
        for (move in moves) {
            val undo = applySearchMove(move, context)
            val score = try {
                -search(depth - 1, -side, -beta, -alpha, width, context)
            } finally {
                undoSearchMove(move, undo, context)
            }
            if (score > best) { best = score; bestMove = move }
            if (score > alpha) alpha = score
            if (alpha >= beta) break
        }
        val flag = when {
            best <= alphaOriginal -> TT_UPPER
            best >= betaStart -> TT_LOWER
            else -> TT_EXACT
        }
        val previous = context.table[slot]
        if (previous == null || previous.key != context.hash || depth >= previous.depth) {
            context.table[slot] = TTEntry(context.hash, depth, best, flag, bestMove)
        }
        return best
    }

    /**
     * Tactical continuation at the nominal search horizon.
     * Search every legal evasion while checked, otherwise continue captures
     * and checking moves so the AI cannot evaluate a position immediately
     * before an obvious rook/cannon mating check as if it were quiet.
     */
    private fun quiescence(
        alphaStart: Int,
        betaStart: Int,
        side: Int,
        context: SearchContext,
        remaining: Int
    ): Int {
        checkSearchTime(context)
        val checked = inCheck(side)
        val allMoves = legalMoves(side)
        if (allMoves.isEmpty()) return -900_000

        if (remaining <= 0) {
            if (!checked) return evaluate(side)
            // Even at the safety cap, never stand pat while the king is in check.
            var best = Int.MIN_VALUE
            for (move in allMoves) {
                val undo = applySearchMove(move, context)
                val score = try { -evaluate(-side) } finally {
                    undoSearchMove(move, undo, context)
                }
                if (score > best) best = score
            }
            return best
        }

        var alpha = alphaStart
        val beta = betaStart
        var best = Int.MIN_VALUE
        val candidates: List<Move>
        if (checked) {
            // A checked king has no stand-pat option: every legal evasion matters.
            candidates = allMoves
        } else {
            val standPat = evaluate(side)
            best = standPat
            if (standPat >= beta) return standPat
            if (standPat > alpha) alpha = standPat
            candidates = allMoves.filter { move ->
                board[move.tr][move.tc] != null || moveGivesCheck(move, side)
            }
            if (candidates.isEmpty()) return best
        }

        for (move in candidates) {
            val undo = applySearchMove(move, context)
            val score = try {
                -quiescence(-beta, -alpha, -side, context, remaining - 1)
            } finally {
                undoSearchMove(move, undo, context)
            }
            if (score > best) best = score
            if (score > alpha) alpha = score
            if (alpha >= beta) break
        }
        return best
    }

    private fun moveGivesCheck(move: Move, side: Int): Boolean {
        val moved = board[move.fr][move.fc] ?: return false
        val captured = board[move.tr][move.tc]
        board[move.tr][move.tc] = moved
        board[move.fr][move.fc] = null
        val givesCheck = inCheck(-side)
        board[move.fr][move.fc] = moved
        board[move.tr][move.tc] = captured
        return givesCheck
    }

    private data class SearchUndo(val moved: Piece?, val captured: Piece?, val oldHash: Long)

    private fun calculateSearchHash(side: Int): Long {
        var hash = if (side == 1) SearchZobrist.sideKey else 0L
        for (r in 0..9) for (c in 0..8) {
            val p = board[r][c] ?: continue
            hash = hash xor SearchZobrist.piece(p.side, p.kind, r * 9 + c)
        }
        return hash
    }

    private fun applySearchMove(move: Move, context: SearchContext): SearchUndo {
        val moved = board[move.fr][move.fc]
        val captured = board[move.tr][move.tc]
        val undo = SearchUndo(moved, captured, context.hash)
        if (moved != null) {
            context.hash = context.hash xor SearchZobrist.piece(moved.side, moved.kind, move.fr * 9 + move.fc)
            if (captured != null) context.hash = context.hash xor SearchZobrist.piece(captured.side, captured.kind, move.tr * 9 + move.tc)
            context.hash = context.hash xor SearchZobrist.piece(moved.side, moved.kind, move.tr * 9 + move.tc)
        }
        context.hash = context.hash xor SearchZobrist.sideKey
        board[move.tr][move.tc] = moved
        board[move.fr][move.fc] = null
        return undo
    }

    private fun undoSearchMove(move: Move, undo: SearchUndo, context: SearchContext) {
        board[move.fr][move.fc] = undo.moved
        board[move.tr][move.tc] = undo.captured
        context.hash = undo.oldHash
    }

    private companion object {
        const val TT_EXACT = 0
        const val TT_LOWER = 1
        const val TT_UPPER = 2
    }

    fun copyPosition(): Array<Array<Piece?>> = Array(10) { r -> Array(9) { c -> board[r][c] } }
}
