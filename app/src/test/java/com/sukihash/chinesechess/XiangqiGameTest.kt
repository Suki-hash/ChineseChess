package com.sukihash.chinesechess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XiangqiGameTest {

    private fun trappedRedKingPosition(withCheckingRook: Boolean): XiangqiGame {
        val game = XiangqiGame()
        for (row in game.board) {
            for (column in row.indices) row[column] = null
        }

        game.board[9][4] = Piece(1, 'K')
        game.board[0][4] = Piece(-1, 'k')
        game.board[6][3] = Piece(-1, 'h')
        game.board[7][2] = Piece(-1, 'h')
        game.board[7][6] = Piece(-1, 'h')
        game.board[4][4] = Piece(-1, 'p') // Prevent the generals from facing.
        game.board[0][0] = Piece(-1, 'r') // A harmless move to trigger result evaluation.
        if (withCheckingRook) game.board[9][0] = Piece(-1, 'r')

        game.redTurn = false
        return game
    }

    @Test
    fun stalemateIsAWinForTheOpponent() {
        val game = trappedRedKingPosition(withCheckingRook = false)
        assertFalse(game.inCheck(1))
        assertTrue(game.legalMoves(1).isEmpty())

        assertTrue(game.play(Move(0, 0, 0, 1)))

        assertTrue(game.finished)
        assertEquals("红方困毙，黑方胜", game.message)
    }

    @Test
    fun checkmateRemainsALossForTheMatedSide() {
        val game = trappedRedKingPosition(withCheckingRook = true)
        assertTrue(game.inCheck(1))
        assertTrue(game.legalMoves(1).isEmpty())

        assertTrue(game.play(Move(0, 0, 0, 1)))

        assertTrue(game.finished)
        assertEquals("红方被将死，黑方胜", game.message)
    }
    @Test
    fun exportsStartingPositionInPikafishFenNotation() {
        val game = XiangqiGame()
        assertEquals(
            "rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR w",
            game.toPikafishFen()
        )
    }

    @Test
    fun convertsPikafishCoordinatesToBoardIndices() {
        val game = XiangqiGame()
        assertEquals(Move(9, 1, 7, 2), game.parsePikafishMove("b0c2"))
        assertEquals(Move(0, 7, 2, 6), game.parsePikafishMove("h9g7"))
        assertEquals(null, game.parsePikafishMove("(none)"))
    }

    @Test
    fun positionHashIsStableAndUndoRestoresIt() {
        val game = XiangqiGame()
        val initialHash = game.positionHash()
        assertEquals(initialHash, game.copyForAnalysis().positionHash())

        assertTrue(game.play(Move(6, 0, 5, 0)))
        assertFalse(initialHash == game.positionHash())

        assertTrue(game.undoLast())
        assertEquals(initialHash, game.positionHash())
    }

    @Test
    fun replaySnapshotRestoresPositionAndUndoHistory() {
        val original = XiangqiGame()
        assertTrue(original.play(Move(6, 0, 5, 0)))
        assertTrue(original.play(Move(3, 0, 4, 0)))
        assertTrue(original.play(Move(7, 1, 5, 2)))

        val snapshot = original.exportReplayMoves()
        val restored = XiangqiGame()
        assertTrue(restored.restoreReplayMoves(snapshot))
        assertEquals(original.positionHash(), restored.positionHash())
        assertEquals(original.toPikafishPositionCommand(), restored.toPikafishPositionCommand())

        assertTrue(restored.undoLast())
        assertTrue(original.undoLast())
        assertEquals(original.positionHash(), restored.positionHash())
    }

    @Test
    fun pikafishPositionCommandKeepsHistoryAcrossCopiesAndUndo() {
        val game = XiangqiGame()
        assertTrue(game.play(Move(6, 0, 5, 0)))
        assertEquals("startpos moves a3a4", game.toPikafishPositionCommand())

        assertTrue(game.play(Move(3, 0, 4, 0)))
        assertEquals("startpos moves a3a4 a6a5", game.copyForAnalysis().toPikafishPositionCommand())

        assertTrue(game.undoLast())
        assertEquals("startpos moves a3a4", game.toPikafishPositionCommand())
    }

}
