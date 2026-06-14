package com.example.game.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import com.example.game.model.*
import com.example.game.viewmodel.GameState
import com.example.game.viewmodel.GameViewModel

private fun Color(hexString: String): Color {
    return Color(android.graphics.Color.parseColor(hexString))
}


@Composable
fun GameScreen(
    viewModel: GameViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "core_pulse")
    val coreGlowScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse_glow"
    )

    var canvasWidth by remember { mutableStateOf(0f) }
    var canvasHeight by remember { mutableStateOf(0f) }

    var showTutorial by remember { mutableStateOf(false) }

    // Configure ViewModel to let UI direct the loop (Analogous to UI/Renderer driven frames)
    DisposableEffect(viewModel) {
        viewModel.isDrivenByExternalLoop = true
        onDispose {
            viewModel.isDrivenByExternalLoop = false
        }
    }

    // Main Game Loop driven frame-by-frame (Analogous to Web requestAnimationFrame)
    LaunchedEffect(viewModel.gameState) {
        if (viewModel.gameState == GameState.PLAYING) {
            var lastTimeNanos = System.nanoTime()
            var accumulatorMs = 0L
            val tickMs = 30L

            while (true) {
                withFrameNanos { _ ->
                    val currentTimeNanos = System.nanoTime()
                    val elapsedMs = (currentTimeNanos - lastTimeNanos) / 1_000_000L
                    lastTimeNanos = currentTimeNanos

                    // Cap elapsed time to avoid thread strain under extreme latency conditions (up to 100ms)
                    accumulatorMs += elapsedMs.coerceIn(0L, 100L)

                    while (accumulatorMs >= tickMs) {
                        viewModel.gameTick()
                        accumulatorMs -= tickMs
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF020617))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // --- TOP STATS BAR HUD ---
            StatsHeaderHUD(
                viewModel = viewModel,
                onBack = onBack,
                onShowTutorial = { showTutorial = true }
            )

            // Boss warning alert banner
            viewModel.recentBossSpawnedName?.let { bossName ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF7F1D1D))
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "⚠️ DETECTED MAJOR ANOMALY: $bossName",
                        color = Color(0xFFF3F4F6),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // --- MAIN GAMEBOARD CANVAS GRID ---
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF020617))
                    .border(
                        2.dp,
                        if (viewModel.showCoreDamageFlash) Color(0xFFEF4444) else Color(0xFF1E293B),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged {
                            canvasWidth = it.width.toFloat()
                            canvasHeight = it.height.toFloat()
                        }
                        .pointerInput(viewModel.selectedMap) {
                            detectTapGestures { offset ->
                                if (canvasWidth > 0 && canvasHeight > 0) {
                                    val col =
                                        (offset.x / (canvasWidth / GRID_COLUMNS)).toInt()
                                            .coerceIn(0, GRID_COLUMNS - 1)
                                    val row =
                                        (offset.y / (canvasHeight / GRID_ROWS)).toInt()
                                            .coerceIn(0, GRID_ROWS - 1)
                                    viewModel.onGridCellSelect(col, row)
                                }
                            }
                        }
                        .testTag("game_board_canvas_box")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cellW = canvasWidth / GRID_COLUMNS
                        val cellH = canvasHeight / GRID_ROWS

                        // 1. Draw subtle grid gridlines
                        for (c in 1 until GRID_COLUMNS) {
                            drawLine(
                                color = Color(0xFF1E293B).copy(alpha = 0.35f),
                                start = Offset(c * cellW, 0f),
                                end = Offset(c * cellW, canvasHeight),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        for (r in 1 until GRID_ROWS) {
                            drawLine(
                                color = Color(0xFF1E293B).copy(alpha = 0.35f),
                                start = Offset(0f, r * cellH),
                                end = Offset(canvasWidth, r * cellH),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        // 2. Draw map pathway
                        val pathPoints = viewModel.selectedMap.path
                        val strokeW = 16.dp.toPx()
                        val drawPathObj = Path()

                        for (i in pathPoints.indices) {
                            val wNode = pathPoints[i]
                            val nodeCenterX = (wNode.col + 0.5f) * cellW
                            val nodeCenterY = (wNode.row + 0.5f) * cellH
                            if (i == 0) {
                                drawPathObj.moveTo(nodeCenterX, nodeCenterY)
                            } else {
                                drawPathObj.lineTo(nodeCenterX, nodeCenterY)
                            }
                        }

                        // Glowing path borders
                        drawPath(
                            path = drawPathObj,
                            color = Color(0xFF0F172A),
                            style = Stroke(
                                width = strokeW + 6.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        drawPath(
                            path = drawPathObj,
                            color = Color(0xFF131c36),
                            style = Stroke(
                                width = strokeW,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        drawPath(
                            path = drawPathObj,
                            color = Color(0xFF1E293B),
                            style = Stroke(
                                width = strokeW * 0.45f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )

                        // 3. Draw Portal/Core landmarks
                        val spawnCell = pathPoints.first()
                        val coreCell = pathPoints.last()

                        // Spawn portal (green)
                        drawCircle(
                            color = Color(0xFF00E676).copy(alpha = 0.2f),
                            radius = cellW * 0.45f,
                            center = Offset((spawnCell.col + 0.5f) * cellW, (spawnCell.row + 0.5f) * cellH)
                        )
                        drawCircle(
                            color = Color(0xFF00E676),
                            radius = cellW * 0.25f * coreGlowScale,
                            center = Offset((spawnCell.col + 0.5f) * cellW, (spawnCell.row + 0.5f) * cellH),
                            style = Stroke(width = 2.dp.toPx())
                        )

                        // Escaped endpoint Core (red reactor)
                        drawCircle(
                            color = Color(0xFFE94057).copy(alpha = 0.25f),
                            radius = cellW * 0.55f * coreGlowScale,
                            center = Offset((coreCell.col + 0.5f) * cellW, (coreCell.row + 0.5f) * cellH)
                        )
                        drawCircle(
                            color = Color(0xFFEF4444),
                            radius = cellW * 0.35f,
                            center = Offset((coreCell.col + 0.5f) * cellW, (coreCell.row + 0.5f) * cellH)
                        )

                        // 4. Draw selection/range circles
                        viewModel.selectedGridCell?.let { cell ->
                            val cx = (cell.col + 0.5f) * cellW
                            val cy = (cell.row + 0.5f) * cellH
                            val rangeRadius = viewModel.activeBuildTowerType.baseRange * cellW
                            drawCircle(
                                color = Color(viewModel.activeBuildTowerType.colorHex).copy(alpha = 0.15f),
                                radius = rangeRadius,
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = Color(viewModel.activeBuildTowerType.colorHex).copy(alpha = 0.4f),
                                radius = rangeRadius,
                                center = Offset(cx, cy),
                                style = Stroke(
                                    width = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(15f, 15f), 0f)
                                )
                            )
                        }

                        viewModel.selectedTowerForInspection?.let { tower ->
                            val cx = (tower.col + 0.5f) * cellW
                            val cy = (tower.row + 0.5f) * cellH
                            val rangeRadius = tower.getRange() * cellW
                            drawCircle(
                                color = Color(tower.type.colorHex).copy(alpha = 0.15f),
                                radius = rangeRadius,
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = Color(tower.type.colorHex).copy(alpha = 0.6f),
                                radius = rangeRadius,
                                center = Offset(cx, cy),
                                style = Stroke(
                                    width = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(15f, 15f), 0f)
                                )
                            )
                        }

                        // 5. Render Deployments (Towers)
                        for (tower in viewModel.towers) {
                            val tx = (tower.col + 0.5f) * cellW
                            val ty = (tower.row + 0.5f) * cellH
                            val tRadius = cellW * 0.40f

                            // Outer frame
                            drawCircle(
                                color = Color(0xFF1E293B),
                                radius = tRadius,
                                center = Offset(tx, ty)
                            )
                            drawCircle(
                                color = Color(tower.type.colorHex),
                                radius = tRadius * 0.85f,
                                center = Offset(tx, ty),
                                style = Stroke(width = 2.dp.toPx())
                            )

                            // Inner weapon details
                            when (tower.type) {
                                TowerType.BLASTER -> {
                                    // Twin blaster barrels
                                    drawRect(
                                        color = Color(tower.type.colorHex),
                                        topLeft = Offset(tx - 4.dp.toPx(), ty - tRadius * 0.95f),
                                        size = Size(8.dp.toPx(), tRadius * 0.95f)
                                    )
                                }
                                TowerType.BEAM -> {
                                    // Cryo cooling aura ring
                                    drawCircle(
                                        color = Color(tower.type.colorHex).copy(alpha = 0.35f),
                                        radius = tRadius * 0.65f,
                                        center = Offset(tx, ty)
                                    )
                                    drawCircle(
                                        color = Color(0xFFE2E8F0),
                                        radius = tRadius * 0.25f,
                                        center = Offset(tx, ty)
                                    )
                                }
                                TowerType.TESLA -> {
                                    // Three layered electric capacitors
                                    drawCircle(
                                        color = Color(tower.type.colorHex),
                                        radius = tRadius * 0.55f,
                                        center = Offset(tx, ty),
                                        style = Stroke(width = 1.5.dp.toPx())
                                    )
                                    drawCircle(
                                        color = Color(0xFFFFFFFF),
                                        radius = tRadius * 0.20f,
                                        center = Offset(tx, ty)
                                    )
                                }
                                TowerType.PLASMA -> {
                                    // Big heavy rotating launcher nozzle
                                    drawCircle(
                                        color = Color(tower.type.colorHex),
                                        radius = tRadius * 0.45f,
                                        center = Offset(tx, ty)
                                    )
                                    drawLine(
                                        color = Color(tower.type.colorHex),
                                        start = Offset(tx, ty),
                                        end = Offset(tx - 3.dp.toPx(), ty - tRadius * 1.1f),
                                        strokeWidth = 6.dp.toPx()
                                    )
                                }
                            }

                            // Render star bars for upgrades
                            for (l in 0 until tower.level) {
                                val barWValue = 5.dp.toPx()
                                val startXOffset = tx - (tower.level * (barWValue + 2.dp.toPx())) / 2f
                                val barX = startXOffset + l * (barWValue + 2.dp.toPx())
                                drawRect(
                                    color = Color(0xFFFFD700),
                                    topLeft = Offset(barX, ty + tRadius * 0.45f),
                                    size = Size(barWValue, 3.dp.toPx())
                                )
                            }
                        }

                        // 6. Draw Spawning Enemies
                        for (enemy in viewModel.enemies) {
                            val ex = enemy.x * cellW
                            val ey = enemy.y * cellH
                            val eRad = cellW * 0.25f * enemy.type.sizeScale

                            // Draw shadow base
                            drawCircle(
                                color = Color(0xFF020617).copy(alpha = 0.4f),
                                radius = eRad,
                                center = Offset(ex + 2.dp.toPx(), ey + 2.dp.toPx())
                            )
                            // Draw core threat body
                            drawCircle(
                                color = Color(enemy.type.baseColorHex),
                                radius = eRad,
                                center = Offset(ex, ey)
                            )

                            // Halo rings
                            if (enemy.isSlowed) {
                                drawCircle(
                                    color = Color(0xFF2979FF),
                                    radius = eRad + 4.dp.toPx(),
                                    center = Offset(ex, ey),
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            }

                            // Tiny core reactor dot in monsters
                            drawCircle(
                                color = Color(0xFFFFFFFF).copy(alpha = 0.8f),
                                radius = eRad * 0.25f,
                                center = Offset(ex, ey)
                            )

                            // Health indicator bar
                            val healthBarW = eRad * 2.2f
                            val healthBarH = 3.dp.toPx()
                            val barLeft = ex - healthBarW / 2
                            val barTop = ey - eRad - 7.dp.toPx()

                            // Base bg
                            drawRect(
                                color = Color(0xFFEF4444),
                                topLeft = Offset(barLeft, barTop),
                                size = Size(healthBarW, healthBarH)
                            )
                            // Health Pct
                            val pct = (enemy.health / enemy.maxHealth).coerceIn(0f, 1f)
                            drawRect(
                                color = Color(0xFF10B981),
                                topLeft = Offset(barLeft, barTop),
                                size = Size(healthBarW * pct, healthBarH)
                            )
                        }

                        // 7. Draw projectiles (laser/fireballs)
                        for (proj in viewModel.projectiles) {
                            val px = proj.x * cellW
                            val py = proj.y * cellH
                            val pRad = if (proj.isSplash) 7.dp.toPx() else 4.dp.toPx()

                            drawCircle(
                                color = Color(proj.colorHex),
                                radius = pRad,
                                center = Offset(px, py)
                            )
                            if (proj.isSplash) {
                                drawCircle(
                                    color = Color(proj.colorHex).copy(alpha = 0.3f),
                                    radius = pRad * 2f,
                                    center = Offset(px, py)
                                )
                            }
                        }

                        // 8. Continuous laser and jagged lightning shocks
                        for (beam in viewModel.laserBeams) {
                            val startPt = Offset(beam.startX * cellW, beam.startY * cellH)
                            val endPt = Offset(beam.endX * cellW, beam.endY * cellH)

                            if (beam.isLightning) {
                                val nodes = 4
                                var currPt = startPt
                                val deltaX = (endPt.x - startPt.x) / nodes
                                val deltaY = (endPt.y - startPt.y) / nodes

                                for (s in 1 until nodes) {
                                    val rWobbleX = (Math.random() - 0.5) * 12.dp.toPx()
                                    val rWobbleY = (Math.random() - 0.5) * 12.dp.toPx()
                                    val nextPt = Offset(
                                        startPt.x + deltaX * s + rWobbleX.toFloat(),
                                        startPt.y + deltaY * s + rWobbleY.toFloat()
                                    )
                                    drawLine(
                                        color = Color(beam.colorHex),
                                        start = currPt,
                                        end = nextPt,
                                        strokeWidth = 3.dp.toPx()
                                    )
                                    currPt = nextPt
                                }
                                drawLine(
                                    color = Color(beam.colorHex),
                                    start = currPt,
                                    end = endPt,
                                    strokeWidth = 3.dp.toPx()
                                )
                            } else {
                                // Ice laser rail
                                drawLine(
                                    color = Color(beam.colorHex),
                                    start = startPt,
                                    end = endPt,
                                    strokeWidth = 2.dp.toPx()
                                )
                            }
                        }

                        // 9. Particle embers explosions
                        for (part in viewModel.particles) {
                            val partX = part.x * cellW
                            val partY = part.y * cellH
                            drawCircle(
                                color = Color(part.colorHex).copy(alpha = part.alpha),
                                radius = 2.dp.toPx(),
                                center = Offset(partX, partY)
                            )
                        }
                    }
                }
            }

            // --- BOTTOM CONTROLS & HUD ---
            BottomCombatControlPanel(viewModel = viewModel)
        }

        // --- SUBMIT SCORE SCREEN OVERLAY ON GAME OVER ---
        if (viewModel.gameState == GameState.GAMEOVER) {
            GameOverScoreSubmitOverlay(viewModel = viewModel)
        }

        // Help tactical dialog manual
        if (showTutorial) {
            TutorialDialog(onDismiss = { showTutorial = false })
        }
    }
}

@Composable
fun StatsHeaderHUD(
    viewModel: GameViewModel,
    onBack: () -> Unit,
    onShowTutorial: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0F172A))
            .drawBehind {
                drawLine(
                    color = Color(0xFF1E293B),
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Exit to menu
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(36.dp)
                .testTag("game_back_menu_btn")
        ) {
            Icon(Icons.Default.ExitToApp, contentDescription = "Exit to Main Menu", tint = Color(0xFFEF4444))
        }

        // Gold Cash status
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF1E293B))
                .border(BorderStroke(1.dp, Color(0xFF334155)), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Default.MonetizationOn, contentDescription = "Cosmic Gold", tint = Color(0xFFFFD700), modifier = Modifier.size(16.dp))
                Text(
                    text = "${viewModel.gold}G",
                    color = Color(0xFFFFD700),
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    modifier = Modifier.testTag("score_gold_text")
                )
            }
        }

        // Heart Reactor Lives
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF1E293B))
                .border(BorderStroke(1.dp, Color(0xFF334155)), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Default.Favorite,
                    contentDescription = "Core Reactor Health Integrity",
                    tint = if (viewModel.lives < 30) Color(0xFFEF4444) else Color(0xFF10B981),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${viewModel.lives}%",
                    color = if (viewModel.lives < 30) Color(0xFFEF4444) else Color(0xFF10B981),
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    modifier = Modifier.testTag("score_lives_text")
                )
            }
        }

        // Score tracker badge
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("SCORE", color = Color(0xFF64748B), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            Text(
                "${viewModel.score}",
                color = Color(0xFFE2E8F0),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Info Help book
        IconButton(
            onClick = onShowTutorial,
            modifier = Modifier
                .size(36.dp)
                .testTag("game_help_action_btn")
        ) {
            Icon(Icons.Default.Info, contentDescription = "Open Tactical Manual", tint = Color(0xFF00E5FF))
        }
    }
}

@Composable
fun BottomCombatControlPanel(
    viewModel: GameViewModel
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .background(Color(0xFF0F172A))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)),
        color = Color(0xFF0F172A)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 16.dp)
        ) {
            // Context Action Trays (Upgrade, build or core mechanics queue)
            if (viewModel.selectedTowerForInspection != null) {
                // Tower upgrade details panel
                val tower = viewModel.selectedTowerForInspection!!
                TowerInspectionPanel(viewModel = viewModel, tower = tower)
            } else if (viewModel.selectedGridCell != null) {
                // Ground Build selector details panel
                val cell = viewModel.selectedGridCell!!
                TowerBuildSectorPanel(viewModel = viewModel, cell = cell)
            } else {
                // Standard default combat deck configuration (Choose active deck & Fire waves)
                StandardCombatHUDDeck(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun StandardCombatHUDDeck(
    viewModel: GameViewModel
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "DEFENSIVE TRAY SELECTION",
                    color = Color(0xFF64748B),
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Tap any grid tile to deploy",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
            }

            // Wave Survival Banner
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1E293B))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "WAVE: ${viewModel.waveReached}",
                    color = Color(0xFF00E5FF),
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }

        // Horizontal Tray items
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TowerType.values().forEach { tType ->
                val isSelected = viewModel.activeBuildTowerType == tType
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1E293B))
                        .border(
                            if (isSelected) BorderStroke(2.dp, Color(tType.colorHex)) else BorderStroke(1.dp, Color(0xFF334155)),
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { viewModel.selectBuildTowerType(tType) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(tType.colorHex))
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = tType.title.split(" ").last(),
                            fontSize = 11.sp,
                            color = Color(0xFFF1F5F9),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${tType.baseCost}G",
                            fontSize = 9.sp,
                            color = Color(0xFFFFD700),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Action controls (Launch Wave, pause, multiplier)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Speed Toggle multiplier
            Button(
                onClick = { viewModel.toggleSpeed() },
                modifier = Modifier
                    .weight(0.9f)
                    .height(44.dp)
                    .testTag("speed_toggle_btn"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1E293B),
                    contentColor = Color(0xFFE2E8F0)
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (viewModel.speedMultiplier > 1.0f) Icons.Default.FastForward else Icons.Default.PlayArrow,
                        contentDescription = "Double speed indicator",
                        modifier = Modifier.size(16.dp),
                        tint = if (viewModel.speedMultiplier > 1.0f) Color(0xFFFFD700) else Color(0xFF94A3B8)
                    )
                    Text(
                        "${viewModel.speedMultiplier.toInt()}X",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            // Pause toggle
            Button(
                onClick = { viewModel.togglePause() },
                modifier = Modifier
                    .weight(0.9f)
                    .height(44.dp)
                    .testTag("pause_toggle_btn"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1E293B),
                    contentColor = Color(0xFFE2E8F0)
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    if (viewModel.gameState == GameState.PLAYING) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Toggle pause",
                    modifier = Modifier.size(20.dp)
                )
            }

            // NEXT WAVE MASS TRIGGER LAUNCHER
            Button(
                onClick = { viewModel.startNextWave() },
                enabled = !viewModel.waveInProgress,
                modifier = Modifier
                    .weight(2.2f)
                    .height(44.dp)
                    .testTag("next_wave_trigger_btn"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFD500F9),
                    disabledContainerColor = Color(0xFF32003D),
                    disabledContentColor = Color(0xFF8C9EFF)
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Play", modifier = Modifier.size(20.dp))
                    Text(
                        text = if (viewModel.waveInProgress) "SURVIVING WAVE" else "LAUNCH WAVE",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
fun TowerBuildSectorPanel(
    viewModel: GameViewModel,
    cell: GridPosition
) {
    val activeType = viewModel.activeBuildTowerType
    val canAfford = viewModel.gold >= activeType.baseCost

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1.2f)) {
            Text(
                "DEPLOY TURRET AT (${cell.col}, ${cell.row})",
                color = Color(0xFF64748B),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                activeType.title,
                color = Color(activeType.colorHex),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Text(
                activeType.description,
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.weight(0.9f)
        ) {
            // Cancel clear Selection Close indicator
            IconButton(
                onClick = { viewModel.selectedGridCell = null },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Clear Selection", tint = Color(0xFF94A3B8))
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = { viewModel.buildTower() },
                enabled = canAfford,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(activeType.colorHex),
                    disabledContainerColor = Color(0xFF1E293B)
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hull_build_btn")
            ) {
                Text(
                    text = "${activeType.baseCost}G",
                    color = if (canAfford) Color(0xFF0F172A) else Color(0xFF475569),
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun TowerInspectionPanel(
    viewModel: GameViewModel,
    tower: Tower
) {
    val upCost = tower.getCostForUpgrade()
    val sellValue = tower.getSellValue()
    val canAffordUpgrade = viewModel.gold >= upCost

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1.2f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(tower.type.colorHex))
                )
                Text(
                    "${tower.type.title} (LV.${tower.level})",
                    color = Color(tower.type.colorHex),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            Text(
                text = "Grid position: sector (${tower.col}, ${tower.row})",
                color = Color(0xFF64748B),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(vertical = 2.dp)
            )

            // Dynamic specifications review
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    "Dmg: ${tower.getDamage().toInt()}",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    "Rng: ${String.format("%.1f", tower.getRange())}c",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    "Delay: ${tower.getFireDelayMs()}ms",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.weight(1f)
        ) {
            IconButton(
                onClick = { viewModel.selectedTowerForInspection = null },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Clear Selection", tint = Color(0xFF94A3B8))
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Sell Spec
                Button(
                    onClick = { viewModel.sellTowerSpec(tower) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF7F1D1D),
                        contentColor = Color(0xFFEF4444)
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("sell_tower_btn")
                ) {
                    Text(
                        "+${sellValue}G",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // UPGRADE Spec
                Button(
                    onClick = { viewModel.upgradeTowerSpec(tower) },
                    enabled = canAffordUpgrade,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFFD700),
                        disabledContainerColor = Color(0xFF1E293B)
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .height(38.dp)
                        .testTag("upgrade_tower_btn")
                ) {
                    Text(
                        "UPG: ${upCost}G",
                        color = if (canAffordUpgrade) Color(0xFF0F172A) else Color(0xFF475569),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameOverScoreSubmitOverlay(
    viewModel: GameViewModel
) {
    var txtPlayerName by remember { mutableStateOf("Sentinel") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF020617).copy(alpha = 0.85f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
            border = BorderStroke(1.dp, Brush.linearGradient(listOf(Color(0xFFEF4444), Color(0xFFD500F9)))),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .testTag("game_over_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Red Warning node icon
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFFF1744).copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.SettingsBackupRestore,
                        contentDescription = "GameOver Warning",
                        tint = Color(0xFFFF1744),
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "CORE COMPROMISED",
                    fontSize = 20.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFF1744),
                    letterSpacing = 1.sp
                )

                Text(
                    text = "The defensive barrier broke and invaders corrupted the reactor core.",
                    color = Color(0xFF64748B),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
                )

                // Stats row
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("WAVES SURVIVED", color = Color(0xFF94A3B8), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text(
                                "${viewModel.waveReached}",
                                color = Color(0xFF00E5FF),
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("FINAL SCORE", color = Color(0xFF94A3B8), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text(
                                "${viewModel.score}",
                                color = Color(0xFFFFD700),
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Name input
                Text(
                    text = "REGISTER YOUR CALLSIGN",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFE2E8F0),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                )

                OutlinedTextField(
                    value = txtPlayerName,
                    onValueChange = { if (it.length <= 15) txtPlayerName = it },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, color = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gamover_name_input_field"),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF00E5FF),
                        unfocusedBorderColor = Color(0xFF1E293B),
                        focusedContainerColor = Color(0xFF0A0F1D),
                        unfocusedContainerColor = Color(0xFF0A0F1D)
                    )
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Submit pipeline button
                Button(
                    onClick = { viewModel.submitScore(txtPlayerName) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("gameover_submit_score_btn")
                ) {
                    Text(
                        "SUBMIT SCORE",
                        color = Color(0xFF0F172A),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(
                    onClick = { viewModel.resetToMenu() },
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .testTag("gameover_skip_score_btn")
                ) {
                    Text("DISCARD RECORD", color = Color(0xFF64748B), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
            }
        }
    }
}
