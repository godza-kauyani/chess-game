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
import android.content.Intent
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.os.Bundle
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

    // Speech/Voice Recognition States
    var isListeningByVoice by mutableStateOf(false)
        private set
    var recognizedVoiceText by mutableStateOf("")
        private set
    var voiceStatusMessage by mutableStateOf("Tap the microphone to play with your voice!")
        private set

    private var speechRecognizer: SpeechRecognizer? = null

    fun startListening() {
        val context = getApplication<Application>()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            voiceStatusMessage = "Voice recognition is not supported on this device."
            return
        }

        // Clean up previous recognizer
        speechRecognizer?.destroy()
        speechRecognizer = null

        isListeningByVoice = true
        recognizedVoiceText = ""
        voiceStatusMessage = "Listening... Speak now!"

        viewModelScope.launch(Dispatchers.Main) {
            try {
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                speechRecognizer = recognizer

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        voiceStatusMessage = "Ready! Say a move (e.g., 'e2 to e4' or 'knight f3')"
                    }

                    override fun onBeginningOfSpeech() {
                        voiceStatusMessage = "Listening..."
                    }

                    override fun onRmsChanged(rmsdB: Float) {}

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        voiceStatusMessage = "Processing your move..."
                        isListeningByVoice = false
                    }

                    override fun onError(error: Int) {
                        isListeningByVoice = false
                        val errorMessageStr = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                            SpeechRecognizer.ERROR_CLIENT -> "Speech client error"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Audio permission denied"
                            SpeechRecognizer.ERROR_NETWORK -> "Network error"
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                            SpeechRecognizer.ERROR_NO_MATCH -> "Could not understand. Try saying 'e2 to e4'"
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice system busy"
                            SpeechRecognizer.ERROR_SERVER -> "Voice server error"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Speak sooner!"
                            else -> "Voice input error ($error)"
                        }
                        voiceStatusMessage = errorMessageStr
                    }

                    override fun onResults(results: Bundle?) {
                        isListeningByVoice = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            val spokenText = matches[0]
                            recognizedVoiceText = spokenText
                            processSpokenMove(spokenText)
                        } else {
                            voiceStatusMessage = "No speech detected. Try again!"
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            recognizedVoiceText = matches[0]
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                recognizer.startListening(intent)
            } catch (e: Exception) {
                isListeningByVoice = false
                voiceStatusMessage = "Failed to start listening: ${e.localizedMessage}"
            }
        }
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
        isListeningByVoice = false
        voiceStatusMessage = "Voice listening stopped."
    }

    fun clearVoiceMessage() {
        voiceStatusMessage = "Tap the microphone to play with your voice!"
        recognizedVoiceText = ""
    }

    fun processSpokenMove(text: String) {
        val textLower = text.lowercase().trim()
        
        // 1. Check special command shortcuts
        if (textLower.contains("undo") || textLower.contains("take back")) {
            undo()
            voiceStatusMessage = "Executed command: UNDO"
            return
        }
        if (textLower.contains("resign") || textLower.contains("give up")) {
            resign()
            voiceStatusMessage = "Executed command: RESIGN"
            return
        }
        if (textLower.contains("restart") || textLower.contains("reset") || textLower.contains("new game")) {
            startNewGame(playerColor, difficulty)
            voiceStatusMessage = "Executed command: RESTART GAME"
            return
        }

        // 2. Normalize and look for coordinates
        val normalized = normalizeSpokenText(text)
        val coordinateRegex = "[a-h][1-8]".toRegex()
        val coordinatesFound = coordinateRegex.findAll(normalized).map { it.value }.toList()

        val legalMoves = chessEngine.getLegalMoves(currentGameState)

        if (coordinatesFound.size >= 2) {
            // Coordinate to Coordinate format (e.g. "e2e4")
            val fromSquare = coordinatesFound[0]
            val toSquare = coordinatesFound[1]
            val uciMoveStr = fromSquare + toSquare

            val matchedMove = legalMoves.firstOrNull { it.toUci().startsWith(uciMoveStr) }
            if (matchedMove != null) {
                if (matchedMove.promotion != null || isPawnPromotionPotential(matchedMove)) {
                    // Promote to Queen automatically for speech shortcuts
                    val promoMove = ChessMove(
                        fromRow = matchedMove.fromRow,
                        fromCol = matchedMove.fromCol,
                        toRow = matchedMove.toRow,
                        toCol = matchedMove.toCol,
                        promotion = PieceType.QUEEN,
                        isCastlingKing = matchedMove.isCastlingKing,
                        isCastlingQueen = matchedMove.isCastlingQueen,
                        isEnPassant = matchedMove.isEnPassant
                    )
                    executePlayerMove(promoMove)
                    voiceStatusMessage = "Played: ${fromSquare.uppercase()} to ${toSquare.uppercase()} (Promoted to Queen)"
                } else {
                    executePlayerMove(matchedMove)
                    voiceStatusMessage = "Played: ${fromSquare.uppercase()} to ${toSquare.uppercase()}"
                }
            } else {
                voiceStatusMessage = "Move ${fromSquare.uppercase()} to ${toSquare.uppercase()} is not legal."
            }
        } else if (coordinatesFound.size == 1) {
            // Single square specified (e.g. "e4" or "Knight f3")
            val destSquare = coordinatesFound[0]
            val pieceType = when {
                textLower.contains("knight") || textLower.contains("night") -> PieceType.KNIGHT
                textLower.contains("bishop") -> PieceType.BISHOP
                textLower.contains("rook") || textLower.contains("castle") -> PieceType.ROOK
                textLower.contains("queen") -> PieceType.QUEEN
                textLower.contains("king") -> PieceType.KING
                textLower.contains("pawn") -> PieceType.PAWN
                else -> null
            }

            val matchingMoves = legalMoves.filter { move ->
                val toSquare = "${('a' + move.toCol)}${8 - move.toRow}"
                val correctDest = toSquare == destSquare
                val correctPiece = if (pieceType != null) {
                    val movingPiece = currentGameState.board[move.fromRow][move.fromCol]
                    movingPiece?.type == pieceType
                } else {
                    true
                }
                correctDest && correctPiece
            }

            if (matchingMoves.size == 1) {
                val matchedMove = matchingMoves[0]
                if (matchedMove.promotion != null || isPawnPromotionPotential(matchedMove)) {
                    val promoMove = ChessMove(
                        fromRow = matchedMove.fromRow,
                        fromCol = matchedMove.fromCol,
                        toRow = matchedMove.toRow,
                        toCol = matchedMove.toCol,
                        promotion = PieceType.QUEEN,
                        isCastlingKing = matchedMove.isCastlingKing,
                        isCastlingQueen = matchedMove.isCastlingQueen,
                        isEnPassant = matchedMove.isEnPassant
                    )
                    executePlayerMove(promoMove)
                    voiceStatusMessage = "Played: ${matchedMove.toUci().substring(0,2).uppercase()} to ${destSquare.uppercase()} (Promoted to Queen)"
                } else {
                    executePlayerMove(matchedMove)
                    voiceStatusMessage = "Played: ${matchedMove.toUci().substring(0,2).uppercase()} to ${destSquare.uppercase()}"
                }
            } else if (matchingMoves.size > 1) {
                voiceStatusMessage = "Ambiguous move. Multiple pieces can move to ${destSquare.uppercase()}. Please specify start square, e.g. 'e2 to e4'."
            } else {
                voiceStatusMessage = "No legal move found to ${destSquare.uppercase()}."
            }
        } else {
            voiceStatusMessage = "Could not recognize move '$text'. Say e.g. 'e2 to e4', 'Knight f3', or 'undo'."
        }
    }

    private fun normalizeSpokenText(text: String): String {
        var clean = text.lowercase()
        
        // Replace words with digits
        clean = clean.replace("one", "1")
        clean = clean.replace("two", "2")
        clean = clean.replace("too", "2")
        clean = clean.replace("to", " ") // remove 'to' as spacing
        clean = clean.replace("through", " ")
        clean = clean.replace("three", "3")
        clean = clean.replace("four", "4")
        clean = clean.replace("for", "4")
        clean = clean.replace("five", "5")
        clean = clean.replace("six", "6")
        clean = clean.replace("seven", "7")
        clean = clean.replace("eight", "8")
        clean = clean.replace("ate", "8")
        
        // NATO phonetics
        clean = clean.replace("alpha", "a")
        clean = clean.replace("bravo", "b")
        clean = clean.replace("charlie", "c")
        clean = clean.replace("delta", "d")
        clean = clean.replace("echo", "e")
        clean = clean.replace("foxtrot", "f")
        clean = clean.replace("golf", "g")
        clean = clean.replace("hotel", "h")
        
        // Common misheard letters as separate words or letter sounds
        clean = clean.replace("\\bsee\\b".toRegex(), "c")
        clean = clean.replace("\\bsea\\b".toRegex(), "c")
        clean = clean.replace("\\bbee\\b".toRegex(), "b")
        clean = clean.replace("\\bbe\\b".toRegex(), "b")
        clean = clean.replace("\\bthe\\b".toRegex(), "d")
        clean = clean.replace("\\bhe\\b".toRegex(), "e")
        clean = clean.replace("\\bex\\b".toRegex(), "f")
        clean = clean.replace("\\bgee\\b".toRegex(), "g")
        
        // Remove spaces between letter a-h and number 1-8
        val spacingRegex = "([a-h])\\s*([1-8])".toRegex()
        clean = spacingRegex.replace(clean) { matchResult ->
            matchResult.groupValues[1] + matchResult.groupValues[2]
        }
        
        return clean
    }

    override fun onCleared() {
        super.onCleared()
        speechRecognizer?.destroy()
        speechRecognizer = null
    }
}
