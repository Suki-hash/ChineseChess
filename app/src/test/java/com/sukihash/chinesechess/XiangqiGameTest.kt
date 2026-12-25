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
}
