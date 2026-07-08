package com.example.chess.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.model.ChessGameState
import com.example.chess.model.ChessMove
import com.example.chess.model.ChessPiece
import com.example.chess.model.GameStatus
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import com.example.chess.ui.ChessViewModel
import kotlinx.coroutines.launch
import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import android.content.pm.PackageManager
import android.Manifest
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicNone
import androidx.compose.animation.core.*

@Composable
fun GameScreen(
    viewModel: ChessViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state = viewModel.currentGameState
    val activeColor = state.activeColor
    val playerColor = viewModel.playerColor
    val isEngineTurn = activeColor != playerColor && !viewModel.gameStatus.isOver

    // Speech properties and runtime permission checks
    val context = LocalContext.current
    val isListening = viewModel.isListeningByVoice
    val voiceStatusMessage = viewModel.voiceStatusMessage
    val recognizedText = viewModel.recognizedVoiceText

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startListening()
        }
    }

    val toggleVoiceListening = {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (isListening) {
            viewModel.stopListening()
        } else {
            if (hasPermission) {
                viewModel.startListening()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // Colors for the board
    val creamColor = Color(0xFFEEEED2)
    val greenColor = Color(0xFF769656)
    val highlightColor = Color(0xBFF7F785)
    val dotColor = Color(0x7F111827)

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 16.dp)
        ) {
            // Header Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Go Back")
                }
                
                Spacer(modifier = Modifier.width(8.dp))

                Column {
                    Text(
                        text = "Stockfish Offline Engine",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Difficulty: ${viewModel.difficulty}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (isEngineTurn || viewModel.isLoadingBestMove) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "AI thinking...",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Fallback Engine banner if offline
            if (viewModel.errorMessage != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(
                        text = viewModel.errorMessage ?: "",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Top Player Profile (AI / Opponent)
            PlayerProfileRow(
                name = "Stockfish AI (${viewModel.difficulty})",
                capturedPieces = getCapturedPieces(state, playerColor),
                color = playerColor.opponent(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Evaluation Indicator Bar & Board Layout Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Vertical Evaluation Bar (Lichess/Chess.com style!)
                EvaluationBar(
                    evaluation = viewModel.evaluation,
                    isPlayerWhite = playerColor == PieceColor.WHITE,
                    modifier = Modifier
                        .width(10.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF2B2825))
                )

                // Board Container
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .shadow(6.dp, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF2B2825))
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        for (indexRow in 0..7) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                              ) {
                                for (indexCol in 0..7) {
                                    // Handle board flipping/rotation mapping
                                    val actualRow = if (viewModel.isFlipped) 7 - indexRow else indexRow
                                    val actualCol = if (viewModel.isFlipped) 7 - indexCol else indexCol

                                    val squareColor = if ((actualRow + actualCol) % 2 == 0) creamColor else greenColor
                                    val isSelected = viewModel.selectedSquare == Pair(actualRow, actualCol)
                                    val isValidDest = viewModel.validDestinations.contains(Pair(actualRow, actualCol))
                                    val piece = state.board[actualRow][actualCol]

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .background(
                                                if (isSelected) highlightColor else squareColor
                                            )
                                            .clickable {
                                                viewModel.selectSquare(actualRow, actualCol)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        // Draw file/rank text markers on board edge tiles
                                        DrawBoardLabels(
                                            row = indexRow,
                                            col = indexCol,
                                            actualRow = actualRow,
                                            actualCol = actualCol,
                                            isFlipped = viewModel.isFlipped,
                                            squareColor = squareColor
                                        )

                                        // Draw Chess Piece - Made larger (38.sp) for improved offline play and aesthetic polish
                                        if (piece != null) {
                                            Text(
                                                text = getPieceUnicode(piece.type),
                                                fontSize = 38.sp,
                                                fontWeight = FontWeight.Normal,
                                                color = if (piece.color == PieceColor.WHITE) {
                                                    Color(0xFFFFFFFF) // White piece outline
                                                } else {
                                                    Color(0xFF1E1E1E) // Black piece outline
                                                },
                                                modifier = Modifier
                                                    .shadow(
                                                        if (piece.color == PieceColor.WHITE) 1.dp else 0.dp,
                                                        CircleShape
                                                    )
                                            )
                                        }

                                        // Draw Valid Move Indicators
                                        if (isValidDest) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Game Over Dialog Overlay
                    if (viewModel.gameStatus.isOver) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Card(
                                modifier = Modifier
                                    .padding(24.dp)
                                    .widthIn(max = 300.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Game Over",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 24.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = viewModel.gameStatus.description,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        textAlign = TextAlign.Center,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(24.dp))
                                    Button(
                                        onClick = { viewModel.startNewGame(playerColor, viewModel.difficulty) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Play Again", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Bottom Player Profile (User)
            PlayerProfileRow(
                name = "You (${playerColor.name.lowercase().replaceFirstChar { it.titlecase() }})",
                capturedPieces = getCapturedPieces(state, playerColor.opponent()),
                color = playerColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.weight(1f))

            Spacer(modifier = Modifier.height(16.dp))

            // Scrollable Move History Logs List
            MoveHistoryLog(
                moveHistory = state.moveHistoryAlgebraic,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Voice Control Card with Pulse/Breathing mic button
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isListening) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    }
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (isListening) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (isListening) "🎙️ LISTENING..." else "SPEECH MODE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            letterSpacing = 0.5.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = voiceStatusMessage,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2
                        )
                        if (recognizedText.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Heard: \"$recognizedText\"",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                style = androidx.compose.ui.text.TextStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                            )
                        }
                    }

                    // Pulsing Microphone Container
                    val infiniteTransition = rememberInfiniteTransition(label = "mic_pulse")
                    val pulseScale by infiniteTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = if (isListening) 1.25f else 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(800, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "pulse"
                    )

                    val micSize = if (isListening) (44f + 8f * pulseScale).dp else 44.dp

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .testTag("voice_mic_button")
                            .size(micSize)
                            .clip(CircleShape)
                            .background(
                                if (isListening) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.primaryContainer
                            )
                            .clickable { toggleVoiceListening() }
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicNone,
                            contentDescription = "Speech Recognition Microphone",
                            tint = if (isListening) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Primary Control Buttons Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Flip Board
                IconButtonWithLabel(
                    icon = Icons.Default.SwapVert,
                    label = "Flip",
                    onClick = { viewModel.isFlipped = !viewModel.isFlipped },
                    modifier = Modifier.weight(1f)
                )

                // Undo
                val canUndo = state.moveHistory.size >= 2
                IconButtonWithLabel(
                    icon = Icons.Default.Undo,
                    label = "Undo",
                    enabled = canUndo,
                    onClick = { viewModel.undo() },
                    modifier = Modifier.weight(1f)
                )

                // Restart
                IconButtonWithLabel(
                    icon = Icons.Default.Refresh,
                    label = "Restart",
                    onClick = { viewModel.startNewGame(playerColor, viewModel.difficulty) },
                    modifier = Modifier.weight(1f)
                )

                // Resign
                IconButtonWithLabel(
                    icon = Icons.Default.Flag,
                    label = "Resign",
                    enabled = !viewModel.gameStatus.isOver,
                    onClick = { viewModel.resign() },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // Pawn Promotion Selection Dialog
    if (viewModel.isPromotionDialogVisible) {
        AlertDialog(
            onDismissRequest = { /* Cannot dismiss without selection to prevent illegal state */ },
            title = { Text("Pawn Promotion", fontWeight = FontWeight.Bold) },
            text = { Text("Choose a piece to promote your pawn:") },
            confirmButton = {},
            dismissButton = {},
            properties = androidx.compose.ui.window.DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            ),
            modifier = Modifier.clip(RoundedCornerShape(16.dp)),
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(
                        Pair(PieceType.QUEEN, "♛"),
                        Pair(PieceType.ROOK, "♜"),
                        Pair(PieceType.BISHOP, "♝"),
                        Pair(PieceType.KNIGHT, "♞")
                    ).forEach { (type, symbol) ->
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.promotePawn(type) }
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(symbol, fontSize = 36.sp, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = type.name.lowercase().replaceFirstChar { it.titlecase() },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun EvaluationBar(
    evaluation: Double?,
    isPlayerWhite: Boolean,
    modifier: Modifier = Modifier
) {
    val score = evaluation ?: 0.0
    // Keep clamping realistic for display
    val clampedScore = score.coerceIn(-8.0, 8.0)
    // White is on top / occupies positive. Let's compute height scale.
    val relativeScore = if (isPlayerWhite) clampedScore else -clampedScore
    val percentage = ((relativeScore + 8.0) / 16.0).toFloat().coerceIn(0.05f, 0.95f)

    val animatedPercent by animateFloatAsState(targetValue = percentage, label = "EvalAnimation")

    Box(
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // White advantage covers top (if player is Black, Black is top? Let's make top always white for chess standards)
            // Lichess standard: White is light, Black is dark.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f - animatedPercent)
                    .background(Color(0xFF1C1A17)) // Dark area
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(animatedPercent)
                    .background(Color(0xFFF7F5F0)) // Light area
            )
        }

        // Eval value overlay text
        val formattedEval = if (Math.abs(score) >= 99.0) "M" else String.format(Locale.US, "%.1f", score)
        Text(
            text = (if (score > 0) "+" else "") + formattedEval,
            color = if (percentage > 0.5f) Color(0xFF1E1E1E) else Color(0xFFFFFFFF),
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier
                .align(Alignment.Center)
                .background(
                    if (percentage > 0.5f) Color.White.copy(alpha = 0.5f)
                    else Color.Black.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(4.dp)
                )
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun PlayerProfileRow(
    name: String,
    capturedPieces: List<PieceType>,
    color: PieceColor,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (color == PieceColor.WHITE) Color(0xFFF7F5F0) else Color(0xFF2B2825))
                    .border(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f), CircleShape)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = name,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Row of captured pieces of other color
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            capturedPieces.forEach { pieceType ->
                Text(
                    text = getPieceUnicode(pieceType),
                    fontSize = 14.sp,
                    color = if (color == PieceColor.WHITE) Color(0xFF2B2825) else Color(0xFFF7F5F0)
                )
            }
        }
    }
}

@Composable
fun DrawBoardLabels(
    row: Int,
    col: Int,
    actualRow: Int,
    actualCol: Int,
    isFlipped: Boolean,
    squareColor: Color
) {
    val textColor = if (squareColor == Color(0xFFEEEED2)) Color(0xFF769656) else Color(0xFFEEEED2)

    // Show files at bottom row
    if (row == 7) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 2.dp, end = 4.dp),
            contentAlignment = Alignment.BottomEnd
        ) {
            Text(
                text = ('a' + actualCol).toString(),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }

    // Show ranks on left column
    if (col == 0) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 2.dp, start = 4.dp),
            contentAlignment = Alignment.TopStart
        ) {
            Text(
                text = (8 - actualRow).toString(),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }
}

@Composable
fun MoveHistoryLog(
    moveHistory: List<String>,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    // Auto-scroll move history to end
    LaunchedEffect(moveHistory.size) {
        if (moveHistory.isNotEmpty()) {
            coroutineScope.launch {
                listState.animateScrollToItem(moveHistory.size - 1)
            }
        }
    }

    Card(
        modifier = modifier.height(60.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        if (moveHistory.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No moves played yet",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        } else {
            LazyRow(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(moveHistory) { index, algebraic ->
                    val isWhiteMove = index % 2 == 0
                    val moveNum = (index / 2) + 1

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isWhiteMove) {
                            Text(
                                text = "$moveNum.",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                        Text(
                            text = algebraic,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IconButtonWithLabel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f)
        )
    }
}

// Maps piece unicode glyphs
fun getPieceUnicode(type: PieceType): String {
    return when (type) {
        PieceType.KING -> "♚"
        PieceType.QUEEN -> "♛"
        PieceType.ROOK -> "♜"
        PieceType.BISHOP -> "♝"
        PieceType.KNIGHT -> "♞"
        PieceType.PAWN -> "♟"
    }
}

// Computes captured pieces list of a certain color
fun getCapturedPieces(state: ChessGameState, targetColor: PieceColor): List<PieceType> {
    // Standard pieces count
    val startingCount = mapOf(
        PieceType.PAWN to 8,
        PieceType.KNIGHT to 2,
        PieceType.BISHOP to 2,
        PieceType.ROOK to 2,
        PieceType.QUEEN to 1
    )

    val currentCount = mutableMapOf(
        PieceType.PAWN to 0,
        PieceType.KNIGHT to 0,
        PieceType.BISHOP to 0,
        PieceType.ROOK to 0,
        PieceType.QUEEN to 0
    )

    // Count on board
    for (r in 0..7) {
        for (c in 0..7) {
            val piece = state.board[r][c] ?: continue
            if (piece.color == targetColor && piece.type != PieceType.KING) {
                currentCount[piece.type] = (currentCount[piece.type] ?: 0) + 1
            }
        }
    }

    val captured = mutableListOf<PieceType>()
    startingCount.forEach { (type, startingVal) ->
        val currentVal = currentCount[type] ?: 0
        val diff = startingVal - currentVal
        if (diff > 0) {
            repeat(diff) {
                captured.add(type)
            }
        }
    }

    return captured
}
