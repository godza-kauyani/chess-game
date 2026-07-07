package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.chess.ui.ChessViewModel
import com.example.chess.ui.screens.GameScreen
import com.example.chess.ui.screens.HistoryScreen
import com.example.chess.ui.screens.OnboardingScreen
import com.example.ui.theme.MyApplicationTheme

enum class ChessAppScreen {
    ONBOARDING,
    GAME,
    HISTORY
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val viewModel: ChessViewModel = viewModel()
                var currentScreen by remember { mutableStateOf(ChessAppScreen.ONBOARDING) }

                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    BoxWithScreen(
                        screen = currentScreen,
                        viewModel = viewModel,
                        onNavigate = { screen -> currentScreen = screen },
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun BoxWithScreen(
    screen: ChessAppScreen,
    viewModel: ChessViewModel,
    onNavigate: (ChessAppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    when (screen) {
        ChessAppScreen.ONBOARDING -> {
            OnboardingScreen(
                onStartGame = { color, difficulty ->
                    viewModel.startNewGame(color, difficulty)
                    onNavigate(ChessAppScreen.GAME)
                },
                onViewHistory = {
                    onNavigate(ChessAppScreen.HISTORY)
                },
                modifier = modifier
            )
        }
        ChessAppScreen.GAME -> {
            GameScreen(
                viewModel = viewModel,
                onBack = {
                    onNavigate(ChessAppScreen.ONBOARDING)
                },
                modifier = modifier
            )
        }
        ChessAppScreen.HISTORY -> {
            HistoryScreen(
                viewModel = viewModel,
                onBack = {
                    onNavigate(ChessAppScreen.ONBOARDING)
                },
                onLoadGame = { gameEntity ->
                    viewModel.loadGame(gameEntity)
                    onNavigate(ChessAppScreen.GAME)
                },
                modifier = modifier
            )
        }
    }
}
