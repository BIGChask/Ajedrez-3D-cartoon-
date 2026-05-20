package com.example.model

enum class ChessColor {
    WHITE, BLACK
}

enum class ChessPieceType {
    PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING
}

data class Position(val col: Int, val row: Int) {
    fun isValid(): Boolean = col in 0..7 && row in 0..7

    override fun toString(): String {
        val files = "abcdefgh"
        val ranks = "87654321"
        return if (isValid()) "${files[col]}${ranks[row]}" else "??"
    }
}

data class ChessPiece(
    val id: String,
    val type: ChessPieceType,
    val color: ChessColor,
    val hasMoved: Boolean = false
) {
    fun getDisplayName(withColor: Boolean = false): String {
        val name = when (type) {
            ChessPieceType.PAWN -> "Peón"
            ChessPieceType.KNIGHT -> "Caballo"
            ChessPieceType.BISHOP -> "Alfil"
            ChessPieceType.ROOK -> "Torre"
            ChessPieceType.QUEEN -> "Reina"
            ChessPieceType.KING -> "Rey"
        }
        return if (withColor) {
            val colorStr = if (color == ChessColor.WHITE) "Blanco" else "Negro"
            "$name $colorStr"
        } else {
            name
        }
    }
}

object ChessAnimationConfig {
    var isTesting: Boolean = false
}

