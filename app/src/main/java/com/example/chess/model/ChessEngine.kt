package com.example.chess.model

import java.util.Locale

enum class PieceType(val symbol: Char, val notation: String) {
    PAWN('p', ""),
    KNIGHT('n', "N"),
    BISHOP('b', "B"),
    ROOK('r', "R"),
    QUEEN('q', "Q"),
    KING('k', "K")
}

enum class PieceColor {
    WHITE, BLACK;

    fun opponent() = if (this == WHITE) BLACK else WHITE
}

data class ChessPiece(
    val type: PieceType,
    val color: PieceColor
) {
    fun getSymbolChar(): Char {
        return if (color == PieceColor.WHITE) {
            type.symbol.uppercaseChar()
        } else {
            type.symbol
        }
    }

    companion object {
        fun fromChar(char: Char): ChessPiece? {
            val color = if (char.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK
            val type = when (char.lowercaseChar()) {
                'p' -> PieceType.PAWN
                'n' -> PieceType.KNIGHT
                'b' -> PieceType.BISHOP
                'r' -> PieceType.ROOK
                'q' -> PieceType.QUEEN
                'k' -> PieceType.KING
                else -> return null
            }
            return ChessPiece(type, color)
        }
    }
}

data class ChessMove(
    val fromRow: Int,
    val fromCol: Int,
    val toRow: Int,
    val toCol: Int,
    val promotion: PieceType? = null,
    val isCastlingKing: Boolean = false,
    val isCastlingQueen: Boolean = false,
    val isEnPassant: Boolean = false
) {
    fun toUci(): String {
        val fromSquare = "${('a' + fromCol)}${8 - fromRow}"
        val toSquare = "${('a' + toCol)}${8 - toRow}"
        val promoStr = promotion?.symbol?.toString() ?: ""
        return "$fromSquare$toSquare$promoStr"
    }

    companion object {
        fun fromUci(uci: String): ChessMove? {
            val clean = uci.trim()
            if (clean.length < 4) return null
            val fromCol = clean[0] - 'a'
            val fromRow = 8 - (clean[1] - '0')
            val toCol = clean[2] - 'a'
            val toRow = 8 - (clean[3] - '0')
            if (fromCol !in 0..7 || fromRow !in 0..7 || toCol !in 0..7 || toRow !in 0..7) return null
            val promo = if (clean.length >= 5) {
                when (clean[4].lowercaseChar()) {
                    'q' -> PieceType.QUEEN
                    'r' -> PieceType.ROOK
                    'b' -> PieceType.BISHOP
                    'n' -> PieceType.KNIGHT
                    else -> null
                }
            } else null
            return ChessMove(fromRow, fromCol, toRow, toCol, promo)
        }
    }
}

class ChessGameState(
    val board: Array<Array<ChessPiece?>> = Array(8) { Array(8) { null } },
    val activeColor: PieceColor = PieceColor.WHITE,
    val castlingRights: String = "KQkq",
    val enPassantTarget: String = "-",
    val halfmoveClock: Int = 0,
    val fullmoveNumber: Int = 1,
    val moveHistory: List<ChessMove> = emptyList(),
    val moveHistoryAlgebraic: List<String> = emptyList(),
    val fenHistory: List<String> = emptyList()
) {
    init {
        // Validation/Copy safety
    }

    fun copy(
        board: Array<Array<ChessPiece?>> = this.board.map { it.copyOf() }.toTypedArray(),
        activeColor: PieceColor = this.activeColor,
        castlingRights: String = this.castlingRights,
        enPassantTarget: String = this.enPassantTarget,
        halfmoveClock: Int = this.halfmoveClock,
        fullmoveNumber: Int = this.fullmoveNumber,
        moveHistory: List<ChessMove> = this.moveHistory,
        moveHistoryAlgebraic: List<String> = this.moveHistoryAlgebraic,
        fenHistory: List<String> = this.fenHistory
    ): ChessGameState {
        return ChessGameState(
            board, activeColor, castlingRights, enPassantTarget,
            halfmoveClock, fullmoveNumber, moveHistory, moveHistoryAlgebraic, fenHistory
        )
    }

    fun toFen(): String {
        val sb = StringBuilder()
        // 1. Piece placement
        for (r in 0..7) {
            var emptyCount = 0
            for (c in 0..7) {
                val piece = board[r][c]
                if (piece == null) {
                    emptyCount++
                } else {
                    if (emptyCount > 0) {
                        sb.append(emptyCount)
                        emptyCount = 0
                    }
                    sb.append(piece.getSymbolChar())
                }
            }
            if (emptyCount > 0) {
                sb.append(emptyCount)
            }
            if (r < 7) {
                sb.append('/')
            }
        }
        // 2. Active color
        sb.append(" ").append(if (activeColor == PieceColor.WHITE) "w" else "b")
        // 3. Castling rights
        sb.append(" ").append(if (castlingRights.isEmpty()) "-" else castlingRights)
        // 4. En passant target
        sb.append(" ").append(enPassantTarget)
        // 5. Halfmove clock
        sb.append(" ").append(halfmoveClock)
        // 6. Fullmove number
        sb.append(" ").append(fullmoveNumber)

        return sb.toString()
    }

    companion object {
        fun createDefault(): ChessGameState {
            return fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
        }

        fun fromFen(fen: String): ChessGameState {
            val parts = fen.trim().split("\\s+".toRegex())
            val board = Array(8) { Array<ChessPiece?>(8) { null } }
            if (parts.isEmpty()) return ChessGameState()

            // Parse placement
            val rows = parts[0].split('/')
            for (r in 0 until minOf(8, rows.size)) {
                val rowStr = rows[r]
                var c = 0
                for (char in rowStr) {
                    if (c >= 8) break
                    if (char.isDigit()) {
                        c += char - '0'
                    } else {
                        board[r][c] = ChessPiece.fromChar(char)
                        c++
                    }
                }
            }

            val activeColor = if (parts.size > 1 && parts[1] == "b") PieceColor.BLACK else PieceColor.WHITE
            val castlingRights = if (parts.size > 2) parts[2] else "KQkq"
            val enPassantTarget = if (parts.size > 3) parts[3] else "-"
            val halfmoveClock = if (parts.size > 4) parts[4].toIntOrNull() ?: 0 else 0
            val fullmoveNumber = if (parts.size > 5) parts[5].toIntOrNull() ?: 1 else 1

            return ChessGameState(
                board = board,
                activeColor = activeColor,
                castlingRights = castlingRights,
                enPassantTarget = enPassantTarget,
                halfmoveClock = halfmoveClock,
                fullmoveNumber = fullmoveNumber,
                fenHistory = listOf(fen)
            )
        }
    }
}

class ChessEngine {

    // Generate pseudo-legal moves for a square
    fun getPseudoLegalMoves(state: ChessGameState, r: Int, c: Int): List<ChessMove> {
        val piece = state.board[r][c] ?: return emptyList()
        val moves = mutableListOf<ChessMove>()
        val color = piece.color

        when (piece.type) {
            PieceType.PAWN -> {
                val dir = if (color == PieceColor.WHITE) -1 else 1
                val startRow = if (color == PieceColor.WHITE) 6 else 1
                val promoRow = if (color == PieceColor.WHITE) 0 else 7

                // 1. Single step forward
                val nextRow = r + dir
                if (nextRow in 0..7 && state.board[nextRow][c] == null) {
                    if (nextRow == promoRow) {
                        // Promotion moves
                        listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT).forEach { type ->
                            moves.add(ChessMove(r, c, nextRow, c, type))
                        }
                    } else {
                        moves.add(ChessMove(r, c, nextRow, c))
                    }

                    // 2. Double step forward
                    val doubleRow = r + 2 * dir
                    if (r == startRow && state.board[doubleRow][c] == null) {
                        moves.add(ChessMove(r, c, doubleRow, c))
                    }
                }

                // 3. Normal diagonal captures
                for (dc in listOf(-1, 1)) {
                    val tc = c + dc
                    if (tc in 0..7 && nextRow in 0..7) {
                        val targetPiece = state.board[nextRow][tc]
                        if (targetPiece != null && targetPiece.color != color) {
                            if (nextRow == promoRow) {
                                listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT).forEach { type ->
                                    moves.add(ChessMove(r, c, nextRow, tc, type))
                                }
                            } else {
                                moves.add(ChessMove(r, c, nextRow, tc))
                            }
                        }

                        // En passant capture
                        val targetSqName = "${('a' + tc)}${8 - nextRow}"
                        if (targetSqName == state.enPassantTarget) {
                            moves.add(ChessMove(r, c, nextRow, tc, isEnPassant = true))
                        }
                    }
                }
            }

            PieceType.KNIGHT -> {
                val offsets = listOf(
                    Pair(-2, -1), Pair(-2, 1), Pair(-1, -2), Pair(-1, 2),
                    Pair(1, -2), Pair(1, 2), Pair(2, -1), Pair(2, 1)
                )
                for ((dr, dc) in offsets) {
                    val tr = r + dr
                    val tc = c + dc
                    if (tr in 0..7 && tc in 0..7) {
                        val targetPiece = state.board[tr][tc]
                        if (targetPiece == null || targetPiece.color != color) {
                            moves.add(ChessMove(r, c, tr, tc))
                        }
                    }
                }
            }

            PieceType.BISHOP -> {
                addSlidingMoves(state, r, c, color, listOf(Pair(-1, -1), Pair(-1, 1), Pair(1, -1), Pair(1, 1)), moves)
            }

            PieceType.ROOK -> {
                addSlidingMoves(state, r, c, color, listOf(Pair(-1, 0), Pair(1, 0), Pair(0, -1), Pair(0, 1)), moves)
            }

            PieceType.QUEEN -> {
                addSlidingMoves(
                    state, r, c, color,
                    listOf(
                        Pair(-1, -1), Pair(-1, 1), Pair(1, -1), Pair(1, 1),
                        Pair(-1, 0), Pair(1, 0), Pair(0, -1), Pair(0, 1)
                    ),
                    moves
                )
            }

            PieceType.KING -> {
                val dirs = listOf(
                    Pair(-1, -1), Pair(-1, 0), Pair(-1, 1),
                    Pair(0, -1),               Pair(0, 1),
                    Pair(1, -1),  Pair(1, 0),  Pair(1, 1)
                )
                for ((dr, dc) in dirs) {
                    val tr = r + dr
                    val tc = c + dc
                    if (tr in 0..7 && tc in 0..7) {
                        val targetPiece = state.board[tr][tc]
                        if (targetPiece == null || targetPiece.color != color) {
                            moves.add(ChessMove(r, c, tr, tc))
                        }
                    }
                }

                // Castling moves (Pseudo-legal, checked for check later)
                if (color == PieceColor.WHITE) {
                    // White King at (7, 4)
                    if (r == 7 && c == 4) {
                        if (state.castlingRights.contains('K')) {
                            if (state.board[7][5] == null && state.board[7][6] == null) {
                                moves.add(ChessMove(7, 4, 7, 6, isCastlingKing = true))
                            }
                        }
                        if (state.castlingRights.contains('Q')) {
                            if (state.board[7][3] == null && state.board[7][2] == null && state.board[7][1] == null) {
                                moves.add(ChessMove(7, 4, 7, 2, isCastlingQueen = true))
                            }
                        }
                    }
                } else {
                    // Black King at (0, 4)
                    if (r == 0 && c == 4) {
                        if (state.castlingRights.contains('k')) {
                            if (state.board[0][5] == null && state.board[0][6] == null) {
                                moves.add(ChessMove(0, 4, 0, 6, isCastlingKing = true))
                            }
                        }
                        if (state.castlingRights.contains('q')) {
                            if (state.board[0][3] == null && state.board[0][2] == null && state.board[0][1] == null) {
                                moves.add(ChessMove(0, 4, 0, 2, isCastlingQueen = true))
                            }
                        }
                    }
                }
            }
        }
        return moves
    }

    private fun addSlidingMoves(
        state: ChessGameState,
        r: Int,
        c: Int,
        color: PieceColor,
        directions: List<Pair<Int, Int>>,
        moves: MutableList<ChessMove>
    ) {
        for ((dr, dc) in directions) {
            var tr = r + dr
            var tc = c + dc
            while (tr in 0..7 && tc in 0..7) {
                val piece = state.board[tr][tc]
                if (piece == null) {
                    moves.add(ChessMove(r, c, tr, tc))
                } else {
                    if (piece.color != color) {
                        moves.add(ChessMove(r, c, tr, tc))
                    }
                    break // Blocked
                }
                tr += dr
                tc += dc
            }
        }
    }

    // Is a square under attack by opponent?
    fun isSquareUnderAttack(state: ChessGameState, row: Int, col: Int, attackerColor: PieceColor): Boolean {
        // Iterate over all squares to find attackerColor pieces
        for (r in 0..7) {
            for (c in 0..7) {
                val piece = state.board[r][c] ?: continue
                if (piece.color == attackerColor) {
                    // For pawns, check attacks explicitly
                    if (piece.type == PieceType.PAWN) {
                        val dir = if (attackerColor == PieceColor.WHITE) -1 else 1
                        if (row == r + dir && (col == c - 1 || col == c + 1)) {
                            return true
                        }
                    } else if (piece.type == PieceType.KING) {
                        // King attacks adjacent
                        if (Math.abs(row - r) <= 1 && Math.abs(col - c) <= 1) {
                            return true
                        }
                    } else {
                        // Other pieces: check if target is in pseudo-legal moves
                        val pseudoMoves = getPseudoLegalMoves(state, r, c)
                        if (pseudoMoves.any { it.toRow == row && it.toCol == col }) {
                            return true
                        }
                    }
                }
            }
        }
        return false
    }

    fun isKingInCheck(state: ChessGameState, color: PieceColor): Boolean {
        // Find king
        var kingRow = -1
        var kingCol = -1
        for (r in 0..7) {
            for (c in 0..7) {
                val p = state.board[r][c]
                if (p != null && p.type == PieceType.KING && p.color == color) {
                    kingRow = r
                    kingCol = c
                    break
                }
            }
            if (kingRow != -1) break
        }

        if (kingRow == -1) return false // King captured or missing (invalid state, but safety check)
        return isSquareUnderAttack(state, kingRow, kingCol, color.opponent())
    }

    // Get strictly legal moves for active color
    fun getLegalMoves(state: ChessGameState): List<ChessMove> {
        val activeColor = state.activeColor
        val legalMoves = mutableListOf<ChessMove>()

        for (r in 0..7) {
            for (c in 0..7) {
                val piece = state.board[r][c] ?: continue
                if (piece.color == activeColor) {
                    val pseudoMoves = getPseudoLegalMoves(state, r, c)
                    for (move in pseudoMoves) {
                        // Check castling rules specifically
                        if (move.isCastlingKing || move.isCastlingQueen) {
                            // Can't castle if in check
                            if (isKingInCheck(state, activeColor)) continue

                            // Can't pass through or land on a square under attack
                            val passingCol = if (move.isCastlingKing) 5 else 3
                            val landingCol = if (move.isCastlingKing) 6 else 2
                            if (isSquareUnderAttack(state, r, passingCol, activeColor.opponent())) continue
                            if (isSquareUnderAttack(state, r, landingCol, activeColor.opponent())) continue
                        }

                        // Check if move leaves own king in check
                        val tempState = executeMoveInternal(state, move)
                        if (!isKingInCheck(tempState, activeColor)) {
                            legalMoves.add(move)
                        }
                    }
                }
            }
        }
        return legalMoves
    }

    // Internal execution of a move without legal check verification
    private fun executeMoveInternal(state: ChessGameState, move: ChessMove): ChessGameState {
        val nextBoard = state.board.map { it.copyOf() }.toTypedArray()
        val piece = nextBoard[move.fromRow][move.fromCol] ?: return state

        // Move piece
        nextBoard[move.fromRow][move.fromCol] = null
        if (move.promotion != null) {
            nextBoard[move.toRow][move.toCol] = ChessPiece(move.promotion, piece.color)
        } else {
            nextBoard[move.toRow][move.toCol] = piece
        }

        // Handle Castling
        if (move.isCastlingKing) {
            val rook = nextBoard[move.fromRow][7]
            nextBoard[move.fromRow][7] = null
            nextBoard[move.fromRow][5] = rook
        } else if (move.isCastlingQueen) {
            val rook = nextBoard[move.fromRow][0]
            nextBoard[move.fromRow][0] = null
            nextBoard[move.fromRow][3] = rook
        }

        // Handle En Passant
        if (move.isEnPassant) {
            // Remove the captured pawn which is on adjacent column
            nextBoard[move.fromRow][move.toCol] = null
        }

        return state.copy(board = nextBoard)
    }

    // Main API to play a move. Generates and returns next GameState.
    // Handles algebraic notation log.
    fun makeMove(state: ChessGameState, move: ChessMove): ChessGameState {
        val activeColor = state.activeColor
        val originalPiece = state.board[move.fromRow][move.fromCol] ?: return state

        // Compile algebraic notation before board state changes
        val algebraic = computeAlgebraicNotation(state, move)

        // Generate next board
        val nextBoard = state.board.map { it.copyOf() }.toTypedArray()
        val movingPiece = nextBoard[move.fromRow][move.fromCol] ?: return state

        nextBoard[move.fromRow][move.fromCol] = null
        if (move.promotion != null) {
            nextBoard[move.toRow][move.toCol] = ChessPiece(move.promotion, movingPiece.color)
        } else {
            nextBoard[move.toRow][move.toCol] = movingPiece
        }

        // Handle special moves
        if (move.isCastlingKing) {
            val rook = nextBoard[move.fromRow][7]
            nextBoard[move.fromRow][7] = null
            nextBoard[move.fromRow][5] = rook
        } else if (move.isCastlingQueen) {
            val rook = nextBoard[move.fromRow][0]
            nextBoard[move.fromRow][0] = null
            nextBoard[move.fromRow][3] = rook
        } else if (move.isEnPassant) {
            nextBoard[move.fromRow][move.toCol] = null
        }

        // Update castling rights
        var nextCastling = state.castlingRights
        if (movingPiece.type == PieceType.KING) {
            if (activeColor == PieceColor.WHITE) {
                nextCastling = nextCastling.replace("K", "").replace("Q", "")
            } else {
                nextCastling = nextCastling.replace("k", "").replace("q", "")
            }
        } else if (movingPiece.type == PieceType.ROOK) {
            if (activeColor == PieceColor.WHITE) {
                if (move.fromRow == 7 && move.fromCol == 7) nextCastling = nextCastling.replace("K", "")
                if (move.fromRow == 7 && move.fromCol == 0) nextCastling = nextCastling.replace("Q", "")
            } else {
                if (move.fromRow == 0 && move.fromCol == 7) nextCastling = nextCastling.replace("k", "")
                if (move.fromRow == 0 && move.fromCol == 0) nextCastling = nextCastling.replace("q", "")
            }
        }
        // Also if a rook is captured, remove its castling rights
        if (move.toRow == 7 && move.toCol == 7) nextCastling = nextCastling.replace("K", "")
        if (move.toRow == 7 && move.toCol == 0) nextCastling = nextCastling.replace("Q", "")
        if (move.toRow == 0 && move.toCol == 7) nextCastling = nextCastling.replace("k", "")
        if (move.toRow == 0 && move.toCol == 0) nextCastling = nextCastling.replace("q", "")

        if (nextCastling.isEmpty()) nextCastling = "-"

        // Update En Passant target
        var nextEp = "-"
        if (movingPiece.type == PieceType.PAWN && Math.abs(move.toRow - move.fromRow) == 2) {
            val epRow = (move.fromRow + move.toRow) / 2
            nextEp = "${('a' + move.fromCol)}${8 - epRow}"
        }

        // Halfmove clock: reset on pawn move or capture, otherwise increment
        val isCapture = state.board[move.toRow][move.toCol] != null || move.isEnPassant
        val nextHalfmove = if (movingPiece.type == PieceType.PAWN || isCapture) 0 else state.halfmoveClock + 1

        // Fullmove number: increment after Black's move
        val nextFullmove = if (activeColor == PieceColor.BLACK) state.fullmoveNumber + 1 else state.fullmoveNumber

        val nextState = ChessGameState(
            board = nextBoard,
            activeColor = activeColor.opponent(),
            castlingRights = nextCastling,
            enPassantTarget = nextEp,
            halfmoveClock = nextHalfmove,
            fullmoveNumber = nextFullmove,
            moveHistory = state.moveHistory + move,
            moveHistoryAlgebraic = state.moveHistoryAlgebraic + algebraic
        )

        // Append to FEN history
        return nextState.copy(fenHistory = state.fenHistory + nextState.toFen())
    }

    // Check if the game is over in the current state
    fun checkGameStatus(state: ChessGameState): GameStatus {
        val legalMoves = getLegalMoves(state)
        val inCheck = isKingInCheck(state, state.activeColor)

        if (legalMoves.isEmpty()) {
            return if (inCheck) {
                if (state.activeColor == PieceColor.WHITE) GameStatus.BLACK_WIN_CHECKMATE else GameStatus.WHITE_WIN_CHECKMATE
            } else {
                GameStatus.DRAW_STALEMATE
            }
        }

        // Draw by 50-move rule
        if (state.halfmoveClock >= 100) {
            return GameStatus.DRAW_50_MOVES
        }

        // Draw by Threefold Repetition
        val currentFenCore = state.toFen().split(" ").take(4).joinToString(" ")
        var repetitions = 0
        for (histFen in state.fenHistory) {
            val histFenCore = histFen.split(" ").take(4).joinToString(" ")
            if (histFenCore == currentFenCore) {
                repetitions++
            }
        }
        if (repetitions >= 3) {
            return GameStatus.DRAW_REPETITION
        }

        // Draw by Insufficient Material
        if (isInsufficientMaterial(state)) {
            return GameStatus.DRAW_MATERIAL
        }

        return GameStatus.ONGOING
    }

    private fun isInsufficientMaterial(state: ChessGameState): Boolean {
        val pieces = mutableListOf<ChessPiece>()
        for (r in 0..7) {
            for (c in 0..7) {
                val p = state.board[r][c] ?: continue
                pieces.add(p)
            }
        }

        // KV, KB vs K, etc.
        if (pieces.size <= 1) return true // shouldn't happen but safe
        if (pieces.size == 2) {
            // King vs King
            return true
        }
        if (pieces.size == 3) {
            // King + Knight vs King OR King + Bishop vs King
            val hasKnightOrBishop = pieces.any { it.type == PieceType.KNIGHT || it.type == PieceType.BISHOP }
            if (hasKnightOrBishop) return true
        }
        return false
    }

    // Helper to compute algebraic notation for moves
    private fun computeAlgebraicNotation(state: ChessGameState, move: ChessMove): String {
        val piece = state.board[move.fromRow][move.fromCol] ?: return ""
        if (move.isCastlingKing) return "O-O"
        if (move.isCastlingQueen) return "O-O-O"

        val sb = StringBuilder()

        if (piece.type != PieceType.PAWN) {
            sb.append(piece.type.notation)

            // Ambiguity check
            // Are there other pieces of the same type and color that can move to the same destination?
            var sameTypeCount = 0
            var sameColCount = 0
            var sameRowCount = 0
            for (r in 0..7) {
                for (c in 0..7) {
                    if (r == move.fromRow && c == move.fromCol) continue
                    val other = state.board[r][c] ?: continue
                    if (other.type == piece.type && other.color == piece.color) {
                        // Check if it has a legal move to the same square
                        val pseudo = getPseudoLegalMoves(state, r, c)
                        val canMove = pseudo.any { it.toRow == move.toRow && it.toCol == move.toCol }
                        if (canMove) {
                            // Check legality
                            val temp = executeMoveInternal(state, ChessMove(r, c, move.toRow, move.toCol))
                            if (!isKingInCheck(temp, piece.color)) {
                                sameTypeCount++
                                if (c == move.fromCol) sameColCount++
                                if (r == move.fromRow) sameRowCount++
                            }
                        }
                    }
                }
            }

            if (sameTypeCount > 0) {
                if (sameColCount == 0) {
                    // Unique column
                    sb.append(('a' + move.fromCol))
                } else if (sameRowCount == 0) {
                    // Unique row
                    sb.append(8 - move.fromRow)
                } else {
                    // Specify both
                    sb.append(('a' + move.fromCol)).append(8 - move.fromRow)
                }
            }
        } else {
            // For pawn, if capturing, prepend departure column
            val isCapture = state.board[move.toRow][move.toCol] != null || move.isEnPassant
            if (isCapture) {
                sb.append(('a' + move.fromCol))
            }
        }

        // Capture marker
        val isCapture = state.board[move.toRow][move.toCol] != null || move.isEnPassant
        if (isCapture) {
            sb.append('x')
        }

        // Destination square
        sb.append(('a' + move.toCol)).append(8 - move.toRow)

        // En passant suffix (optional, friendly marker)
        if (move.isEnPassant) {
            sb.append(" e.p.")
        }

        // Promotion
        if (move.promotion != null) {
            sb.append("=").append(move.promotion.notation)
        }

        // Check or Checkmate
        val opponent = piece.color.opponent()
        val tempState = executeMoveInternal(state, move).copy(activeColor = opponent)
        if (isKingInCheck(tempState, opponent)) {
            val opponentLegal = getLegalMoves(tempState)
            if (opponentLegal.isEmpty()) {
                sb.append('#')
            } else {
                sb.append('+')
            }
        }

        return sb.toString()
    }

    // --- OFFLINE SMART LOCAL CHESS ENGINE (Minimax with Alpha-Beta Pruning) ---

    fun evaluateBoard(state: ChessGameState): Double {
        var score = 0.0
        for (r in 0..7) {
            for (c in 0..7) {
                val piece = state.board[r][c] ?: continue
                val sign = if (piece.color == PieceColor.WHITE) 1 else -1
                val pieceVal = when (piece.type) {
                    PieceType.PAWN -> 100.0
                    PieceType.KNIGHT -> 320.0
                    PieceType.BISHOP -> 330.0
                    PieceType.ROOK -> 500.0
                    PieceType.QUEEN -> 900.0
                    PieceType.KING -> 20000.0
                }
                
                // Lightweight Positional Adjustments
                val positionalBonus = when (piece.type) {
                    PieceType.PAWN -> {
                        val advance = if (piece.color == PieceColor.WHITE) 7 - r else r
                        advance * 10.0
                    }
                    PieceType.KNIGHT -> {
                        val distRow = Math.abs(r - 3.5)
                        val distCol = Math.abs(c - 3.5)
                        (3.0 - (distRow + distCol)) * 15.0
                    }
                    PieceType.BISHOP -> {
                        val distRow = Math.abs(r - 3.5)
                        val distCol = Math.abs(c - 3.5)
                        (3.0 - (distRow + distCol)) * 10.0
                    }
                    PieceType.QUEEN -> {
                        val distRow = Math.abs(r - 3.5)
                        val distCol = Math.abs(c - 3.5)
                        (3.0 - (distRow + distCol)) * 5.0
                    }
                    else -> 0.0
                }
                
                score += sign * (pieceVal + positionalBonus)
            }
        }
        return score / 100.0 // Convert to standard pawn units
    }

    fun minimax(
        state: ChessGameState,
        depth: Int,
        alpha: Double,
        beta: Double,
        isMaximizing: Boolean
    ): Pair<Double, ChessMove?> {
        val status = checkGameStatus(state)
        if (status.isOver) {
            return when (status) {
                GameStatus.WHITE_WIN_CHECKMATE -> Pair(10000.0 + depth, null)
                GameStatus.BLACK_WIN_CHECKMATE -> Pair(-10000.0 - depth, null)
                else -> Pair(0.0, null) // Stalemate/Draws
            }
        }
        if (depth <= 0) {
            return Pair(evaluateBoard(state), null)
        }

        val moves = getLegalMoves(state)
        if (moves.isEmpty()) {
            return Pair(evaluateBoard(state), null)
        }

        // Sort moves to maximize alpha-beta pruning speed (heuristics: captures & promotions first)
        val sortedMoves = moves.sortedByDescending { move ->
            var moveScore = 0
            val target = state.board[move.toRow][move.toCol]
            val movingPiece = state.board[move.fromRow][move.fromCol]
            if (target != null && movingPiece != null) {
                moveScore += 10 + (target.type.ordinal - movingPiece.type.ordinal)
            }
            if (move.promotion != null) {
                moveScore += 50
            }
            moveScore
        }

        var bestMove: ChessMove? = null
        if (isMaximizing) {
            var maxEval = Double.NEGATIVE_INFINITY
            var currentAlpha = alpha
            for (move in sortedMoves) {
                val nextState = makeMove(state, move)
                val evaluation = minimax(nextState, depth - 1, currentAlpha, beta, false).first
                if (evaluation > maxEval) {
                    maxEval = evaluation
                    bestMove = move
                }
                currentAlpha = Math.max(currentAlpha, evaluation)
                if (beta <= currentAlpha) {
                    break
                }
            }
            return Pair(maxEval, bestMove)
        } else {
            var minEval = Double.POSITIVE_INFINITY
            var currentBeta = beta
            for (move in sortedMoves) {
                val nextState = makeMove(state, move)
                val evaluation = minimax(nextState, depth - 1, alpha, currentBeta, true).first
                if (evaluation < minEval) {
                    minEval = evaluation
                    bestMove = move
                }
                currentBeta = Math.min(currentBeta, evaluation)
                if (currentBeta <= alpha) {
                    break
                }
            }
            return Pair(minEval, bestMove)
        }
    }

    fun getBestLocalMove(state: ChessGameState, difficulty: String): Pair<Double, ChessMove?> {
        val legalMoves = getLegalMoves(state)
        if (legalMoves.isEmpty()) return Pair(0.0, null)

        val isWhite = state.activeColor == PieceColor.WHITE

        // Determine depth & error rate based on selected difficulty
        val (depth, randomRate) = when (difficulty) {
            "Easy" -> Pair(1, 0.40)
            "Medium" -> Pair(2, 0.15)
            "Hard" -> Pair(3, 0.00)
            "Grandmaster" -> Pair(4, 0.00)
            else -> Pair(2, 0.15)
        }

        // Random blunder/misstep simulation for easy/medium modes
        if (randomRate > 0.0 && Math.random() < randomRate) {
            val randomMove = legalMoves.random()
            val nextState = makeMove(state, randomMove)
            return Pair(evaluateBoard(nextState), randomMove)
        }

        // Run Minimax search
        return minimax(state, depth, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, isWhite)
    }
}

enum class GameStatus(val description: String, val isOver: Boolean) {
    ONGOING("Game ongoing", false),
    WHITE_WIN_CHECKMATE("White wins by Checkmate!", true),
    BLACK_WIN_CHECKMATE("Black wins by Checkmate!", true),
    WHITE_WIN_RESIGN("White wins by Resignation!", true),
    BLACK_WIN_RESIGN("Black wins by Resignation!", true),
    DRAW_STALEMATE("Draw by Stalemate", true),
    DRAW_50_MOVES("Draw by 50-move rule", true),
    DRAW_REPETITION("Draw by Threefold Repetition", true),
    DRAW_MATERIAL("Draw by Insufficient Material", true),
    DRAW_AGREEMENT("Draw by Agreement", true)
}
