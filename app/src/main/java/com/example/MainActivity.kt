package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.model.GameMap
import com.example.game.model.MapRegistry
import com.example.game.ui.GameScreen
import com.example.game.ui.LeaderboardScreen
import com.example.game.ui.TutorialDialog
import com.example.game.viewmodel.GameState
import com.example.game.viewmodel.GameViewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val gameViewModel: GameViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
                var currentScreen by remember { mutableStateOf("MENU") }

                // Synchronize sub-screen routers on core gameover / state callbacks
                LaunchedEffect(gameViewModel.gameState) {
                    if (gameViewModel.gameState == GameState.MENU) {
                        currentScreen = "MENU"
                    } else if (gameViewModel.gameState == GameState.PLAYING && currentScreen == "MENU") {
                        currentScreen = "GAME"
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF020617)
                ) {
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(250)) togetherWith fadeOut(animationSpec = tween(220))
                        },
                        label = "screen_router_transitions"
                    ) { targetScreen ->
                        when (targetScreen) {
                            "MENU" -> MainMenuScreen(
                                viewModel = gameViewModel,
                                onStartGame = {
                                    gameViewModel.startGame()
                                    currentScreen = "GAME"
                                },
                                onShowLeaderboard = {
                                    currentScreen = "LEADERBOARD"
                                }
                            )
                            "GAME" -> GameScreen(
                                viewModel = gameViewModel,
                                onBack = {
                                    gameViewModel.resetToMenu()
                                    currentScreen = "MENU"
                                }
                            )
                            "LEADERBOARD" -> LeaderboardScreen(
                                viewModel = gameViewModel,
                                onBack = {
                                    currentScreen = "MENU"
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MainMenuScreen(
    viewModel: GameViewModel,
    onStartGame: () -> Unit,
    onShowLeaderboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showHelpDialog by remember { mutableStateOf(false) }

    // Pulsing glowing anim for START button
    val infiniteTransition = rememberInfiniteTransition(label = "banner_pinger")
    val buttonScale by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = EaseInOutBack),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ping_button"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0F172A), Color(0xFF020617))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(20.dp))

            // --- FUTURISTIC METRIC TITLE ---
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "TOWER DEFENSE",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF00E5FF),
                    letterSpacing = 2.sp,
                    modifier = Modifier.testTag("app_manifest_title_top")
                )
                Text(
                    text = "SURVIVAL DEPLOYMENT",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFD500F9),
                    letterSpacing = 4.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            Spacer(modifier = Modifier.height(34.dp))

            // --- CAROUSEL HEADER ---
            Text(
                text = "SELECT OPERATIONAL ZONE",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF64748B),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            )

            // Maps Selection List
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MapRegistry.maps.forEach { mObj ->
                    val isSelected = viewModel.selectedMap.id == mObj.id

                    MapSelectionCard(
                        map = mObj,
                        isSelected = isSelected,
                        onClick = { viewModel.selectMap(mObj) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(36.dp))

            // --- BUTTON CONTROLS ---

            // Pulsing launcher button
            Button(
                onClick = onStartGame,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFD500F9),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("menu_start_mission_btn")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Play Icon")
                    Text(
                        text = "LAUNCH DEPLOYMENT",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        letterSpacing = 1.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Scoreboard navigation
                OutlinedButton(
                    onClick = onShowLeaderboard,
                    border = ButtonDefaults.outlinedButtonBorder().copy(brush = Brush.linearGradient(listOf(Color(0xFF00E5FF), Color(0xFF00E5FF)))),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00E5FF)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("menu_leaderboard_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Leaderboard, contentDescription = "Cup Icon", modifier = Modifier.size(18.dp))
                        Text("LEADERBOARD", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                // Tactical Operations Manual Dialog trigger
                OutlinedButton(
                    onClick = { showHelpDialog = true },
                    border = ButtonDefaults.outlinedButtonBorder().copy(brush = Brush.linearGradient(listOf(Color(0xFF94A3B8), Color(0xFF64748B)))),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE2E8F0)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("menu_intel_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Help Icon", modifier = Modifier.size(18.dp))
                        Text("TACTICS", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(30.dp))

            Text(
                text = "System security clearance certified • v1.0.0",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF334155),
                fontFamily = FontFamily.Monospace
            )
        }

        if (showHelpDialog) {
            TutorialDialog(onDismiss = { showHelpDialog = false })
        }
    }
}

@Composable
fun MapSelectionCard(
    map: GameMap,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val gradientColors = map.thumbnailGradient.map { Color(android.graphics.Color.parseColor(it)) }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFF1E293B) else Color(0xFF0F172A)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("map_card_${map.id}"),
        border = if (isSelected) {
            BorderStroke(1.8.dp, Brush.linearGradient(gradientColors))
        } else {
            BorderStroke(1.dp, Color(0xFF1E293B))
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Gradient thumbnail ring representing pathway path complex
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.linearGradient(gradientColors)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Map Active thumbnail Icon",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = map.name,
                    color = if (isSelected) Color(0xFF00E5FF) else Color(0xFFF1F5F9),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = map.description,
                    color = Color(0xFF64748B),
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}
