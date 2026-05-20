package com.example.model

import kotlin.random.Random

object ChessAI {

    fun getBestMove(
        board: Map<Position, ChessPiece>,
        aiColor: ChessColor,
        level: String // "Fácil", "Medio", "Difícil"
    ): Pair<Position, Position>? {
        val legalMoves = mutableListOf<Pair<Position, Position>>()

        // Gather all legal moves for AI
        for (entry in board) {
            val piece = entry.value
            if (piece.color == aiColor) {
                val moves = ChessEngine.getLegalMoves(board, entry.key)
                for (dest in moves) {
                    legalMoves.add(Pair(entry.key, dest))
                }
            }
        }

        if (legalMoves.isEmpty()) return null

        return when (level) {
            "Fácil" -> {
                // Mostly random, but 40% chance to take a capture if available
                val captures = legalMoves.filter { board.containsKey(it.second) }
                if (captures.isNotEmpty() && Random.nextFloat() < 0.40f) {
                    captures.random()
                } else {
                    legalMoves.random()
                }
            }
            "Medio" -> {
                // Scans for immediate single-step rewards
                val movesWithScores = legalMoves.map { (from, to) ->
                    var score = 0
                    val targetPiece = board[to]

                    // Reward captures
                    if (targetPiece != null) {
                        score += getPieceValue(targetPiece.type) * 10
                    }

                    // Penalize moving to an attacked cell (hanging the piece)
                    val simulatedBoard = ChessEngine.simulateMove(board, from, to)
                    val enemyColor = if (aiColor == ChessColor.WHITE) ChessColor.BLACK else ChessColor.WHITE
                    if (ChessEngine.isPositionAttacked(simulatedBoard, to, enemyColor)) {
                        val pieceType = board[from]?.type ?: ChessPieceType.PAWN
                        score -= getPieceValue(pieceType) * 8
                    }

                    // Center control bonus
                    val distToCenter = Math.abs(to.col - 3.5) + Math.abs(to.row - 3.5)
                    score += ((8 - distToCenter) * 2).toInt()

                    Pair(Pair(from, to), score)
                }

                // Add a bit of noise (randomness) so it's not entirely mechanical
                val sorted = movesWithScores.shuffled().sortedByDescending { it.second }
                sorted.first().first
            }
            else -> { // "Difícil" (Uses depth 2 evaluation - Minimax style)
                var bestMove: Pair<Position, Position>? = null
                var bestScore = Int.MIN_VALUE

                val opponentColor = if (aiColor == ChessColor.WHITE) ChessColor.BLACK else ChessColor.WHITE

                // Shuffle moves first to make game variations
                val shuffledMoves = legalMoves.shuffled()

                for ((from, to) in shuffledMoves) {
                    val simBoard = ChessEngine.simulateMove(board, from, to)

                    // Check for immediate mate
                    if (ChessEngine.isInCheck(simBoard, opponentColor) && !ChessEngine.hasLegalMoves(simBoard, opponentColor)) {
                        return Pair(from, to) // Instantly play checkmate!
                    }

                    // Opponent replies (looks for their best move)
                    var opponentBestScore = Int.MAX_VALUE
                    val opponentMoves = mutableListOf<Pair<Position, Position>>()
                    for (entry in simBoard) {
                        if (entry.value.color == opponentColor) {
                            val dests = ChessEngine.getLegalMoves(simBoard, entry.key)
                            for (dest in dests) {
                                opponentMoves.add(Pair(entry.key, dest))
                            }
                        }
                    }

                    if (opponentMoves.isEmpty()) {
                        // Stalemate or similar
                        opponentBestScore = 0
                    } else {
                        // Find opponent's max score (which is bad for AI, so we look at the minimax outcome)
                        for ((oFrom, oTo) in opponentMoves.take(25)) { // Limit calculations for performance
                            val responseBoard = ChessEngine.simulateMove(simBoard, oFrom, oTo)
                            val score = evaluateBoard(responseBoard, aiColor)
                            if (score < opponentBestScore) {
                                opponentBestScore = score
                            }
                        }
                    }

                    if (opponentBestScore > bestScore) {
                        bestScore = opponentBestScore
                        bestMove = Pair(from, to)
                    }
                }

                bestMove ?: legalMoves.random()
            }
        }
    }

    private fun getPieceValue(type: ChessPieceType): Int {
        return when (type) {
            ChessPieceType.PAWN -> 10
            ChessPieceType.KNIGHT -> 30
            ChessPieceType.BISHOP -> 30
            ChessPieceType.ROOK -> 50
            ChessPieceType.QUEEN -> 90
            ChessPieceType.KING -> 1000
        }
    }

    private fun evaluateBoard(board: Map<Position, ChessPiece>, aiColor: ChessColor): Int {
        var score = 0
        val enemyColor = if (aiColor == ChessColor.WHITE) ChessColor.BLACK else ChessColor.WHITE

        for (entry in board) {
            val piece = entry.value
            val value = getPieceValue(piece.type)
            if (piece.color == aiColor) {
                score += value * 10

                // Positional bonuses (advanced pawns, centers)
                if (piece.type == ChessPieceType.PAWN) {
                    val promotionDist = if (aiColor == ChessColor.WHITE) entry.key.row else 7 - entry.key.row
                    score += (7 - promotionDist) * 3 // Reward advancing pawns
                }
                // Center control
                if (entry.key.col in 2..5 && entry.key.row in 2..5) {
                    score += 5
                }
            } else {
                score -= value * 10

                if (piece.type == ChessPieceType.PAWN) {
                    val promotionDist = if (enemyColor == ChessColor.WHITE) entry.key.row else 7 - entry.key.row
                    score -= (7 - promotionDist) * 3
                }
                if (entry.key.col in 2..5 && entry.key.row in 2..5) {
                    score -= 5
                }
            }
        }

        // Add check bonuses
        if (ChessEngine.isInCheck(board, enemyColor)) {
            score += 15
        }
        if (ChessEngine.isInCheck(board, aiColor)) {
            score -= 15
        }

        return score
    }
}
