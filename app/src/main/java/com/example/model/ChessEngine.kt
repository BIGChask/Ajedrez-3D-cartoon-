package com.example.model

import java.util.UUID

object ChessEngine {

    fun createInitialBoard(): Map<Position, ChessPiece> {
        val board = mutableMapOf<Position, ChessPiece>()

        // Helper to generate unique IDs
        fun piece(type: ChessPieceType, color: ChessColor) = ChessPiece(
            id = "${color.name}_${type.name}_${UUID.randomUUID()}",
            type = type,
            color = color
        )

        // Rooks
        board[Position(0, 0)] = piece(ChessPieceType.ROOK, ChessColor.BLACK)
        board[Position(7, 0)] = piece(ChessPieceType.ROOK, ChessColor.BLACK)
        board[Position(0, 7)] = piece(ChessPieceType.ROOK, ChessColor.WHITE)
        board[Position(7, 7)] = piece(ChessPieceType.ROOK, ChessColor.WHITE)

        // Knights
        board[Position(1, 0)] = piece(ChessPieceType.KNIGHT, ChessColor.BLACK)
        board[Position(6, 0)] = piece(ChessPieceType.KNIGHT, ChessColor.BLACK)
        board[Position(1, 7)] = piece(ChessPieceType.KNIGHT, ChessColor.WHITE)
        board[Position(6, 7)] = piece(ChessPieceType.KNIGHT, ChessColor.WHITE)

        // Bishops
        board[Position(2, 0)] = piece(ChessPieceType.BISHOP, ChessColor.BLACK)
        board[Position(5, 0)] = piece(ChessPieceType.BISHOP, ChessColor.BLACK)
        board[Position(2, 7)] = piece(ChessPieceType.BISHOP, ChessColor.WHITE)
        board[Position(5, 7)] = piece(ChessPieceType.BISHOP, ChessColor.WHITE)

        // Queens
        board[Position(3, 0)] = piece(ChessPieceType.QUEEN, ChessColor.BLACK)
        board[Position(3, 7)] = piece(ChessPieceType.QUEEN, ChessColor.WHITE)

        // Kings
        board[Position(4, 0)] = piece(ChessPieceType.KING, ChessColor.BLACK)
        board[Position(4, 7)] = piece(ChessPieceType.KING, ChessColor.WHITE)

        // Pawns
        for (col in 0..7) {
            board[Position(col, 1)] = piece(ChessPieceType.PAWN, ChessColor.BLACK)
            board[Position(col, 6)] = piece(ChessPieceType.PAWN, ChessColor.WHITE)
        }

        return board
    }

    fun getPseudoLegalMoves(board: Map<Position, ChessPiece>, from: Position): List<Position> {
        val piece = board[from] ?: return emptyList()
        val color = piece.color
        val moves = mutableListOf<Position>()

        when (piece.type) {
            ChessPieceType.PAWN -> {
                val dir = if (color == ChessColor.WHITE) -1 else 1
                // 1 step forward
                val f1 = Position(from.col, from.row + dir)
                if (f1.isValid() && !board.containsKey(f1)) {
                    moves.add(f1)
                    // 2 steps forward
                    if ((color == ChessColor.WHITE && from.row == 6) || (color == ChessColor.BLACK && from.row == 1)) {
                        val f2 = Position(from.col, from.row + dir * 2)
                        if (f2.isValid() && !board.containsKey(f2)) {
                            moves.add(f2)
                        }
                    }
                }
                // Captures
                val captures = listOf(
                    Position(from.col - 1, from.row + dir),
                    Position(from.col + 1, from.row + dir)
                )
                for (cap in captures) {
                    if (cap.isValid()) {
                        val target = board[cap]
                        if (target != null && target.color != color) {
                            moves.add(cap)
                        }
                    }
                }
            }

            ChessPieceType.KNIGHT -> {
                val offsets = listOf(
                    Pair(-2, -1), Pair(-2, 1), Pair(-1, -2), Pair(-1, 2),
                    Pair(1, -2), Pair(1, 2), Pair(2, -1), Pair(2, 1)
                )
                for (offset in offsets) {
                    val target = Position(from.col + offset.first, from.row + offset.second)
                    if (target.isValid()) {
                        val occupant = board[target]
                        if (occupant == null || occupant.color != color) {
                            moves.add(target)
                        }
                    }
                }
            }

            ChessPieceType.BISHOP -> {
                addSlidingMoves(board, from, color, listOf(Pair(-1, -1), Pair(-1, 1), Pair(1, -1), Pair(1, 1)), moves)
            }

            ChessPieceType.ROOK -> {
                addSlidingMoves(board, from, color, listOf(Pair(-1, 0), Pair(1, 0), Pair(0, -1), Pair(0, 1)), moves)
            }

            ChessPieceType.QUEEN -> {
                addSlidingMoves(board, from, color, listOf(Pair(-1, -1), Pair(-1, 1), Pair(1, -1), Pair(1, 1), Pair(-1, 0), Pair(1, 0), Pair(0, -1), Pair(0, 1)), moves)
            }

            ChessPieceType.KING -> {
                val offsets = listOf(
                    Pair(-1, -1), Pair(-1, 0), Pair(-1, 1),
                    Pair(0, -1),               Pair(0, 1),
                    Pair(1, -1),  Pair(1, 0),  Pair(1, 1)
                )
                for (offset in offsets) {
                    val target = Position(from.col + offset.first, from.row + offset.second)
                    if (target.isValid()) {
                        val occupant = board[target]
                        if (occupant == null || occupant.color != color) {
                            moves.add(target)
                        }
                    }
                }

                // Castling
                if (!piece.hasMoved) {
                    val rank = if (color == ChessColor.WHITE) 7 else 0
                    // King side castling
                    val rookKState = board[Position(7, rank)]
                    if (rookKState != null && rookKState.type == ChessPieceType.ROOK && !rookKState.hasMoved) {
                        if (board[Position(5, rank)] == null && board[Position(6, rank)] == null) {
                            moves.add(Position(6, rank))
                        }
                    }
                    // Queen side castling
                    val rookQState = board[Position(0, rank)]
                    if (rookQState != null && rookQState.type == ChessPieceType.ROOK && !rookQState.hasMoved) {
                        if (board[Position(1, rank)] == null && board[Position(2, rank)] == null && board[Position(3, rank)] == null) {
                            moves.add(Position(2, rank))
                        }
                    }
                }
            }
        }

        return moves
    }

    private fun addSlidingMoves(
        board: Map<Position, ChessPiece>,
        from: Position,
        color: ChessColor,
        directions: List<Pair<Int, Int>>,
        outMoves: MutableList<Position>
    ) {
        for (dir in directions) {
            var step = 1
            while (true) {
                val target = Position(from.col + dir.first * step, from.row + dir.second * step)
                if (!target.isValid()) break

                val occupant = board[target]
                if (occupant == null) {
                    outMoves.add(target)
                } else {
                    if (occupant.color != color) {
                        outMoves.add(target)
                    }
                    break // Blocked
                }
                step++
            }
        }
    }

    fun isPositionAttacked(board: Map<Position, ChessPiece>, position: Position, byColor: ChessColor): Boolean {
        for (entry in board) {
            val piece = entry.value
            if (piece.color == byColor) {
                // Check if pseudo-legal moves of this piece can land on 'position'
                val pseudoMoves = getPseudoLegalMoves(board, entry.key)
                if (pseudoMoves.contains(position)) {
                    return true
                }
            }
        }
        return false
    }

    fun findKingPosition(board: Map<Position, ChessPiece>, color: ChessColor): Position? {
        for (entry in board) {
            val piece = entry.value
            if (piece.type == ChessPieceType.KING && piece.color == color) {
                return entry.key
            }
        }
        return null
    }

    fun isInCheck(board: Map<Position, ChessPiece>, color: ChessColor): Boolean {
        val kingPos = findKingPosition(board, color) ?: return false
        val enemyColor = if (color == ChessColor.WHITE) ChessColor.BLACK else ChessColor.WHITE
        return isPositionAttacked(board, kingPos, enemyColor)
    }

    fun getLegalMoves(board: Map<Position, ChessPiece>, from: Position): List<Position> {
        val piece = board[from] ?: return emptyList()
        val pseudoMoves = getPseudoLegalMoves(board, from)
        val legalMoves = mutableListOf<Position>()

        for (to in pseudoMoves) {
            // Simulate move
            val nextBoard = simulateMove(board, from, to)
            if (!isInCheck(nextBoard, piece.color)) {
                // If castling, verify we aren't currently in check and don't pass through an attacked tile
                if (piece.type == ChessPieceType.KING && Math.abs(to.col - from.col) == 2) {
                    val color = piece.color
                    val enemyColor = if (color == ChessColor.WHITE) ChessColor.BLACK else ChessColor.WHITE
                    val rank = if (color == ChessColor.WHITE) 7 else 0
                    if (isInCheck(board, color)) continue // Cannot castle out of check

                    val middleCol = if (to.col == 6) 5 else 3
                    if (isPositionAttacked(board, Position(middleCol, rank), enemyColor)) continue // Cannot pass through check
                }
                legalMoves.add(to)
            }
        }

        return legalMoves
    }

    fun simulateMove(board: Map<Position, ChessPiece>, from: Position, to: Position): Map<Position, ChessPiece> {
        val newBoard = board.toMutableMap()
        val piece = newBoard.remove(from) ?: return board

        // Pawns reach promotion automatically
        val isPawnPromotion = piece.type == ChessPieceType.PAWN && (to.row == 0 || to.row == 7)
        val finalPiece = if (isPawnPromotion) {
            piece.copy(type = ChessPieceType.QUEEN, hasMoved = true)
        } else {
            piece.copy(hasMoved = true)
        }

        newBoard[to] = finalPiece

        // Handle Castling Rook movement
        if (piece.type == ChessPieceType.KING && Math.abs(to.col - from.col) == 2) {
            val rank = to.row
            if (to.col == 6) { // King Side
                val rook = newBoard.remove(Position(7, rank))
                if (rook != null) {
                    newBoard[Position(5, rank)] = rook.copy(hasMoved = true)
                }
            } else if (to.col == 2) { // Queen Side
                val rook = newBoard.remove(Position(0, rank))
                if (rook != null) {
                    newBoard[Position(3, rank)] = rook.copy(hasMoved = true)
                }
            }
        }

        return newBoard
    }

    fun hasLegalMoves(board: Map<Position, ChessPiece>, color: ChessColor): Boolean {
        for (entry in board) {
            if (entry.value.color == color) {
                val legalMoves = getLegalMoves(board, entry.key)
                if (legalMoves.isNotEmpty()) {
                    return true
                }
            }
        }
        return false
    }
}
