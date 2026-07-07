package com.example.chess.ui

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.chess.data.db.AppDatabase
import com.example.chess.data.db.ChessGameEntity
import com.example.chess.data.db.ChessGameRepository
import com.example.chess.model.ChessEngine
import com.example.chess.model.ChessGameState
import com.example.chess.model.ChessMove
import com.example.chess.model.ChessPiece
import com.example.chess.model.GameStatus
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

class ChessViewModel(application: Application) : AndroidViewModel(application) {

    private val chessEngine = ChessEngine()
    private val repository: ChessGameRepository

    // Exposed lists from Room
    val allGames: StateFlow<List<ChessGameEntity>>
    val activeGames: StateFlow<List<ChessGameEntity>>

    init {
        val database = AppDatabase.getDatabase(application)
        repository = ChessGameRepository(database.chessGameDao())
        allGames = repository.allGames.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
        activeGames = repository.activeGames.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    }

    // UI States
    var currentGameState by mutableStateOf(ChessGameState.createDefault())
        private set

    var difficulty by mutableStateOf("Medium") // Easy, Medium, Hard, Grandmaster
        private set

    var playerColor by mutableStateOf(PieceColor.WHITE)
        private set

    var gameStatus by mutableStateOf(GameStatus.ONGOING)
        private set

    var selectedSquare by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    var validDestinations by mutableStateOf<List<Pair<Int, Int>>>(emptyList())
        private set

    var isLoadingBestMove by mutableStateOf(false)
        private set

    var evaluation by mutableStateOf<Double?>(0.0)
        private set

    var isFlipped by mutableStateOf(false)

    var errorMessage by mutableStateOf<String?>(null)
        private set

    var isPromotionDialogVisible by mutableStateOf(false)
        private set

    var pendingPromotionMove by mutableStateOf<ChessMove?>(null)
        private set

    var activeGameId by mutableStateOf<Int?>(null)
        private set

    fun getDepthForDifficulty(diff: String): Int {
        return when (diff) {
            "Easy" -> 3
            "Medium" -> 6
            "Hard" -> 10
            "Grandmaster" -> 15
            else -> 6
        }
    }

    fun startNewGame(color: PieceColor, diff: String) {
        viewModelScope.launch {
            playerColor = color
            difficulty = diff
            currentGameState = ChessGameState.createDefault()
            gameStatus = GameStatus.ONGOING
            selectedSquare = null
            validDestinations = emptyList()
            evaluation = 0.0
            errorMessage = null
            isPromotionDialogVisible = false
            pendingPromotionMove = null
            activeGameId = null
            
            // Flip board automatically if player is Black
            isFlipped = (color == PieceColor.BLACK)

            // If player is Black, AI moves first!
            if (playerColor == PieceColor.BLACK) {
                triggerStockfishMove()
            } else {
                fetchEvaluation() // Start evaluation for starting board
            }
        }
    }

    fun selectSquare(row: Int, col: Int) {
        if (gameStatus.isOver || isLoadingBestMove) return

        val piece = currentGameState.board[row][col]
        val selected = selectedSquare

        if (selected == null) {
            // First tap: Select piece of own color
            if (piece != null && piece.color == playerColor && currentGameState.activeColor == playerColor) {
                selectedSquare = Pair(row, col)
                validDestinations = chessEngine.getLegalMoves(currentGameState)
                    .filter { it.fromRow == row && it.fromCol == col }
                    .map { Pair(it.toRow, it.toCol) }
            }
        } else {
            // Second tap: Clicked destination or re-selected piece
            val (sRow, sCol) = selected
            if (row == sRow && col == sCol) {
                // De-select
                selectedSquare = null
                validDestinations = emptyList()
            } else if (piece != null && piece.color == playerColor) {
                // Re-select another friendly piece
                selectedSquare = Pair(row, col)
                validDestinations = chessEngine.getLegalMoves(currentGameState)
                    .filter { it.fromRow == row && it.fromCol == col }
                    .map { Pair(it.toRow, it.toCol) }
            } else {
                // Try executing move
                val matchingMove = chessEngine.getLegalMoves(currentGameState).firstOrNull {
                    it.fromRow == sRow && it.fromCol == sCol && it.toRow == row && it.toCol == col
                }

                if (matchingMove != null) {
                    if (matchingMove.promotion != null || isPawnPromotionPotential(matchingMove)) {
                        // Needs promotion selection
                        pendingPromotionMove = matchingMove
                        isPromotionDialogVisible = true
                    } else {
                        executePlayerMove(matchingMove)
                    }
                } else {
                    // Invalid destination, clear selection
                    selectedSquare = null
                    validDestinations = emptyList()
                }
            }
        }
    }

    private fun isPawnPromotionPotential(move: ChessMove): Boolean {
        val piece = currentGameState.board[move.fromRow][move.fromCol]
        return piece?.type == PieceType.PAWN && (move.toRow == 0 || move.toRow == 7)
    }

    fun promotePawn(pieceType: PieceType) {
        val pending = pendingPromotionMove ?: return
        isPromotionDialogVisible = false
        pendingPromotionMove = null
        
        val promotionMove = ChessMove(
            fromRow = pending.fromRow,
            fromCol = pending.fromCol,
            toRow = pending.toRow,
            toCol = pending.toCol,
            promotion = pieceType,
            isCastlingKing = pending.isCastlingKing,
            isCastlingQueen = pending.isCastlingQueen,
            isEnPassant = pending.isEnPassant
        )
        executePlayerMove(promotionMove)
    }

    private fun executePlayerMove(move: ChessMove) {
        selectedSquare = null
        validDestinations = emptyList()

        // Play move
        currentGameState = chessEngine.makeMove(currentGameState, move)
        checkGameStatus()

        if (gameStatus == GameStatus.ONGOING) {
            triggerStockfishMove()
        } else {
            saveGameToDatabase()
        }
    }

    private fun triggerStockfishMove() {
        viewModelScope.launch {
            isLoadingBestMove = true
            errorMessage = null

            try {
                // Wait briefly to make the "AI thinking..." indicator visible and realistic
                delay(600)

                // Calculate the best move completely offline on a background thread
                val (localEval, bestMove) = withContext(Dispatchers.Default) {
                    chessEngine.getBestLocalMove(currentGameState, difficulty)
                }

                if (bestMove != null) {
                    currentGameState = chessEngine.makeMove(currentGameState, bestMove)
                    evaluation = localEval
                } else {
                    executeFallbackMove()
                }
            } catch (e: Exception) {
                Log.e("ChessViewModel", "Offline Stockfish Engine error", e)
                executeFallbackMove()
            } finally {
                isLoadingBestMove = false
                checkGameStatus()
                saveGameToDatabase()
            }
        }
    }

    private fun executeFallbackMove() {
        val (localEval, bestMove) = chessEngine.getBestLocalMove(currentGameState, difficulty)
        if (bestMove != null) {
            currentGameState = chessEngine.makeMove(currentGameState, bestMove)
            evaluation = localEval
        } else {
            val legalMoves = chessEngine.getLegalMoves(currentGameState)
            if (legalMoves.isNotEmpty()) {
                val randomMove = legalMoves.random()
                currentGameState = chessEngine.makeMove(currentGameState, randomMove)
                evaluation = chessEngine.evaluateBoard(currentGameState)
            }
        }
    }

    private fun fetchEvaluation() {
        viewModelScope.launch {
            try {
                val localEval = withContext(Dispatchers.Default) {
                    chessEngine.evaluateBoard(currentGameState)
                }
                evaluation = localEval
            } catch (e: Exception) {
                evaluation = 0.0
            }
        }
    }

    private fun checkGameStatus() {
        gameStatus = chessEngine.checkGameStatus(currentGameState)
    }

    fun resign() {
        if (gameStatus.isOver) return
        gameStatus = if (playerColor == PieceColor.WHITE) {
            GameStatus.BLACK_WIN_RESIGN
        } else {
            GameStatus.WHITE_WIN_RESIGN
        }
        saveGameToDatabase()
    }

    fun undo() {
        // To undo the player's last move, we actually have to undo BOTH the AI's move and the Player's move
        // unless the game is over and it was Black's (AI) turn, or if human is playing Black and first move hasn't happened.
        val history = currentGameState.moveHistory
        if (history.size < 2) return

        // Pop last 2 states
        val originalHistory = currentGameState.fenHistory
        if (originalHistory.size < 3) {
            startNewGame(playerColor, difficulty)
            return
        }

        val targetFen = originalHistory[originalHistory.size - 3]
        val poppedHistory = history.dropLast(2)
        val poppedAlgebraic = currentGameState.moveHistoryAlgebraic.dropLast(2)
        val poppedFenHistory = originalHistory.dropLast(2)

        val restoredState = ChessGameState.fromFen(targetFen).copy(
            moveHistory = poppedHistory,
            moveHistoryAlgebraic = poppedAlgebraic,
            fenHistory = poppedFenHistory
        )

        currentGameState = restoredState
        gameStatus = GameStatus.ONGOING
        selectedSquare = null
        validDestinations = emptyList()
        saveGameToDatabase()
        fetchEvaluation()
    }

    // Room Database Sync
    private fun saveGameToDatabase() {
        val fen = currentGameState.toFen()
        val playerColorStr = playerColor.name
        val difficultyStr = difficulty
        val statusStr = gameStatus.name
        val movesCsv = currentGameState.moveHistory.joinToString(",") { it.toUci() }
        val movesAlgCsv = currentGameState.moveHistoryAlgebraic.joinToString(",")
        val currentId = activeGameId

        viewModelScope.launch(Dispatchers.IO) {
            val entity = ChessGameEntity(
                id = currentId ?: 0,
                fen = fen,
                playerColor = playerColorStr,
                difficulty = difficultyStr,
                status = statusStr,
                movesListCsv = movesCsv,
                movesAlgebraicCsv = movesAlgCsv
            )
            
            val savedId = repository.saveGame(entity)
            withContext(Dispatchers.Main) {
                if (activeGameId == null) {
                    activeGameId = savedId
                }
            }
        }
    }

    fun loadGame(entity: ChessGameEntity) {
        viewModelScope.launch {
            activeGameId = entity.id
            difficulty = entity.difficulty
            playerColor = if (entity.playerColor == "WHITE") PieceColor.WHITE else PieceColor.BLACK
            gameStatus = GameStatus.valueOf(entity.status)
            selectedSquare = null
            validDestinations = emptyList()
            errorMessage = null
            isPromotionDialogVisible = false
            pendingPromotionMove = null

            // Reconstruct chess state
            var state = ChessGameState.fromFen(entity.fen)
            
            // Unpack moves lists
            val movesList = if (entity.movesListCsv.isNotEmpty()) {
                entity.movesListCsv.split(",").mapNotNull { ChessMove.fromUci(it) }
            } else emptyList()

            val movesAlg = if (entity.movesAlgebraicCsv.isNotEmpty()) {
                entity.movesAlgebraicCsv.split(",")
            } else emptyList()

            // Correct full FEN history building
            val fenList = mutableListOf<String>()
            var tempState = ChessGameState.createDefault()
            fenList.add(tempState.toFen())

            for (move in movesList) {
                // Execute move in engine to build proper FEN
                val legalMoves = chessEngine.getLegalMoves(tempState)
                val matched = legalMoves.firstOrNull {
                    it.fromRow == move.fromRow && it.fromCol == move.fromCol &&
                    it.toRow == move.toRow && it.toCol == move.toCol
                } ?: move
                tempState = chessEngine.makeMove(tempState, matched)
                fenList.add(tempState.toFen())
            }

            state = tempState.copy(
                moveHistory = movesList,
                moveHistoryAlgebraic = movesAlg,
                fenHistory = fenList
            )

            currentGameState = state
            isFlipped = (playerColor == PieceColor.BLACK)

            // Trigger AI if it's AI's turn
            if (gameStatus == GameStatus.ONGOING && currentGameState.activeColor != playerColor) {
                triggerStockfishMove()
            } else {
                fetchEvaluation()
            }
        }
    }

    fun deleteGame(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteGame(id)
            withContext(Dispatchers.Main) {
                if (activeGameId == id) {
                    activeGameId = null
                }
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearHistory()
            withContext(Dispatchers.Main) {
                activeGameId = null
            }
        }
    }
}
