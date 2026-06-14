package com.example.game.viewmodel

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.database.GameDatabase
import com.example.game.database.HighScore
import com.example.game.database.HighScoreRepository
import com.example.game.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.sqrt

enum class GameState {
    MENU,
    PLAYING,
    PAUSED,
    GAMEOVER
}

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: HighScoreRepository
    val topScores: StateFlow<List<HighScore>>

    init {
        val database = GameDatabase.getDatabase(application)
        repository = HighScoreRepository(database.highScoreDao())
        topScores = repository.topScores.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    }

    // --- State variables ---
    var gameState by mutableStateOf(GameState.MENU)
        private set

    var selectedMap by mutableStateOf(MapRegistry.maps[0])
        private set

    // Resource trackers
    var gold by mutableStateOf(350)
        private set

    var lives by mutableStateOf(100)
        private set

    var score by mutableStateOf(0)
        private set

    var waveReached by mutableStateOf(0)
        private set

    var waveInProgress by mutableStateOf(false)
        private set

    // Entity lists
    var towers by mutableStateOf<List<Tower>>(emptyList())
        private set

    var enemies by mutableStateOf<List<Enemy>>(emptyList())
        private set

    var projectiles by mutableStateOf<List<Projectile>>(emptyList())
        private set

    var particles by mutableStateOf<List<ParticleEffect>>(emptyList())
        private set

    var laserBeams by mutableStateOf<List<LaserBeamEffect>>(emptyList())
        private set

    // Selection indicators
    var selectedGridCell by mutableStateOf<GridPosition?>(null)
    var selectedTowerForInspection by mutableStateOf<Tower?>(null)
    var activeBuildTowerType by mutableStateOf(TowerType.BLASTER)

    // Game configurations
    var speedMultiplier by mutableStateOf(1.0f)
        private set

    // Screen ripple and animation alerts
    var showCoreDamageFlash by mutableStateOf(false)
        private set
    var recentBossSpawnedName by mutableStateOf<String?>(null)
        private set

    // Spawning wave variables
    private var spawnQueue = mutableListOf<EnemyType>()
    private var ticksSinceLastSpawn = 0
    private val spawnIntervalTicks = 35 // Base interval ticks (approx 1s)

    // Job reference for game ticks
    private var gameLoopJob: Job? = null
    private val tickDurationMs = 30L
    var isDrivenByExternalLoop = false

    // --- Actions & Settings ---

    fun selectMap(map: GameMap) {
        if (gameState == GameState.MENU) {
            selectedMap = map
        }
    }

    fun selectBuildTowerType(type: TowerType) {
        activeBuildTowerType = type
    }

    fun startGame() {
        gold = 400
        lives = 100
        score = 0
        waveReached = 0
        waveInProgress = false
        towers = emptyList()
        enemies = emptyList()
        projectiles = emptyList()
        particles = emptyList()
        laserBeams = emptyList()
        selectedGridCell = null
        selectedTowerForInspection = null
        gameState = GameState.PLAYING
        recentBossSpawnedName = null

        startGameLoop()
    }

    fun togglePause() {
        if (gameState == GameState.PLAYING) {
            gameState = GameState.PAUSED
        } else if (gameState == GameState.PAUSED) {
            gameState = GameState.PLAYING
        }
    }

    fun toggleSpeed() {
        speedMultiplier = if (speedMultiplier == 1.0f) 2.0f else 1.0f
    }

    fun resetToMenu() {
        stopGameLoop()
        gameState = GameState.MENU
    }

    private fun startGameLoop() {
        gameLoopJob?.cancel()
        gameLoopJob = viewModelScope.launch {
            while (true) {
                if (gameState == GameState.PLAYING && !isDrivenByExternalLoop) {
                    gameTick()
                }
                delay(tickDurationMs)
            }
        }
    }

    private fun stopGameLoop() {
        gameLoopJob?.cancel()
        gameLoopJob = null
    }

    // --- Realtime Calculations / Game Engine ---

    fun gameTick() {
        // Calculate adjusted factor based on speed setting
        val multiplier = speedMultiplier
        val rateFactor = multiplier / 33.3f // normalized delta seconds per tick representing approx 30ms

        // 1. Decrement state indicators
        if (showCoreDamageFlash) {
            showCoreDamageFlash = false
        }

        // 2. Clear out expired visual feedback
        laserBeams = laserBeams.map {
            it.copy(durationTicks = it.durationTicks - 1)
        }.filter { it.durationTicks > 0 }

        particles = particles.map {
            it.copy(
                x = it.x + it.velocityX * multiplier * 0.15f,
                y = it.y + it.velocityY * multiplier * 0.15f,
                lifespan = it.lifespan - 1
            )
        }.filter { it.lifespan > 0 }

        // 3. Spawning management
        if (waveInProgress) {
            if (spawnQueue.isNotEmpty()) {
                ticksSinceLastSpawn++
                if (ticksSinceLastSpawn >= (spawnIntervalTicks / multiplier).toInt().coerceAtLeast(8)) {
                    val nextEnemyType = spawnQueue.removeAt(0)
                    spawnEnemy(nextEnemyType)
                    ticksSinceLastSpawn = 0

                    if (nextEnemyType == EnemyType.BOSS) {
                        recentBossSpawnedName = nextEnemyType.title
                    }
                }
            } else if (enemies.isEmpty() && projectiles.isEmpty()) {
                // Wave fully cleared! Award rewards
                waveInProgress = false
                val waveBonusGold = 60 + waveReached * 20
                gold += waveBonusGold
                score += (waveReached * 150) + (gold * 0.1f).toInt()
                recentBossSpawnedName = null
            }
        }

        // 4. Update Enemy kinematics
        val path = selectedMap.path
        val currentEnemies = enemies.toMutableList()
        val enemiesToRemove = mutableListOf<Enemy>()

        for (enemy in currentEnemies) {
            // Update slow-tick debuffs
            if (enemy.slowDurationTicks > 0) {
                enemy.slowDurationTicks--
            }

            val targetWaypointIndex = enemy.currentWaypointIndex + 1
            if (targetWaypointIndex >= path.size) {
                // Reached core! Escapes!
                lives -= enemy.type.valueWeight
                showCoreDamageFlash = true
                enemiesToRemove.add(enemy)
                if (lives <= 0) {
                    lives = 0
                    triggerGameOver()
                }
                continue
            }

            val targetCell = path[targetWaypointIndex]
            val targetX = targetCell.col + 0.5f
            val targetY = targetCell.row + 0.5f

            val dx = targetX - enemy.x
            val dy = targetY - enemy.y
            val distance = sqrt(dx * dx + dy * dy)

            val step = enemy.getSpeed() * rateFactor
            if (distance <= step) {
                // Snap to waypoint and move to targeting next
                enemy.x = targetX
                enemy.y = targetY
                enemy.currentWaypointIndex = targetWaypointIndex

                if (targetWaypointIndex == path.size - 1) {
                    // Reached core! Escapes!
                    lives -= enemy.type.valueWeight
                    showCoreDamageFlash = true
                    enemiesToRemove.add(enemy)
                    if (lives <= 0) {
                        lives = 0
                        triggerGameOver()
                    }
                }
            } else {
                enemy.x += (dx / distance) * step
                enemy.y += (dy / distance) * step
            }
        }
        enemies = currentEnemies.filter { it !in enemiesToRemove }

        // 5. Update Projectiles
        val currentProj = projectiles.toMutableList()
        val projToRemove = mutableListOf<Projectile>()

        for (proj in currentProj) {
            val target = enemies.find { it.id == proj.targetEnemyId }
            if (target == null) {
                // Target lost. Bullet self-destructs or flies towards last known position (for simplicity, we track or delete)
                projToRemove.add(proj)
                continue
            }

            val dx = target.x - proj.x
            val dy = target.y - proj.y
            val dist = sqrt(dx * dx + dy * dy)

            val pStep = proj.speed * rateFactor
            if (dist <= pStep) {
                // Projectile Hits Target! Deal damage
                damageEnemy(target, proj.damage, proj.isSplash, proj.splashRadius, proj.colorHex)
                projToRemove.add(proj)
            } else {
                proj.x += (dx / dist) * pStep
                proj.y += (dy / dist) * pStep
            }
        }
        projectiles = currentProj.filter { it !in projToRemove }

        // 6. Tower Attack Engine
        val currentTimeMs = System.currentTimeMillis()
        for (tower in towers) {
            val fireDelay = tower.getFireDelayMs()
            if (currentTimeMs - tower.lastFiredTimeMs >= fireDelay) {
                // Search for suitable enemies in range
                val range = tower.getRange()
                val centerCol = tower.col + 0.5f
                val centerRow = tower.row + 0.5f

                // Find target(s) based on progress along the path (maximizing index + proximity to next target)
                val inRangeEnemies = enemies.filter {
                    val dx = it.x - centerCol
                    val dy = it.y - centerRow
                    val d = sqrt(dx * dx + dy * dy)
                    d <= range
                }.sortedByDescending {
                    // Sort by progress: furthest index down path first
                    it.currentWaypointIndex * 1000f - sqrt((it.x - centerCol)*(it.x - centerCol) + (it.y - centerRow)*(it.y - centerRow))
                }

                if (inRangeEnemies.isNotEmpty()) {
                    when (tower.type) {
                        TowerType.BLASTER -> {
                            val primaryTarget = inRangeEnemies.first()
                            projectiles = projectiles + Projectile(
                                x = centerCol,
                                y = centerRow,
                                targetEnemyId = primaryTarget.id,
                                damage = tower.getDamage(),
                                colorHex = tower.type.bulletColorHex
                            )
                            tower.lastFiredTimeMs = currentTimeMs
                        }
                        TowerType.BEAM -> {
                            // Beam fires slowing beam radially on ALL enemies in range
                            inRangeEnemies.forEach { enemy ->
                                enemy.slowDurationTicks = 45 // slow for 1.35 seconds
                                // Apply small passive damage per tick
                                enemy.health -= tower.getDamage() * rateFactor
                                if (enemy.health <= 0) {
                                    awardGoldAndScore(enemy)
                                }
                            }
                            // Spawn visual lines radiating from central nozzle
                            if (inRangeEnemies.isNotEmpty()) {
                                laserBeams = laserBeams + inRangeEnemies.take(3).map { e ->
                                    LaserBeamEffect(
                                        startX = centerCol,
                                        startY = centerRow,
                                        endX = e.x,
                                        endY = e.y,
                                        colorHex = tower.type.bulletColorHex,
                                        durationTicks = 3
                                    )
                                }
                            }
                            tower.lastFiredTimeMs = currentTimeMs
                        }
                        TowerType.TESLA -> {
                            // Zap primary target, chain up to 2 other targets nearby
                            val target1 = inRangeEnemies.first()
                            target1.health -= tower.getDamage()
                            awardGoldAndScoreIfKilled(target1)

                            val listBeams = mutableListOf<LaserBeamEffect>()
                            listBeams.add(
                                LaserBeamEffect(
                                    startX = centerCol,
                                    startY = centerRow,
                                    endX = target1.x,
                                    endY = target1.y,
                                    colorHex = tower.type.bulletColorHex,
                                    durationTicks = 5,
                                    isLightning = true
                                )
                            )

                            // Chain 2
                            val remainingEnemies = inRangeEnemies.filter { it.id != target1.id }
                            var lastChainNodeX = target1.x
                            var lastChainNodeY = target1.y
                            var chainCount = 0

                            for (subTarget in remainingEnemies) {
                                if (chainCount >= 2) break
                                val chainDist = sqrt(
                                    (subTarget.x - lastChainNodeX) * (subTarget.x - lastChainNodeX) +
                                            (subTarget.y - lastChainNodeY) * (subTarget.y - lastChainNodeY)
                                )
                                if (chainDist <= 1.8f) { // Chain spacing
                                    subTarget.health -= tower.getDamage() * 0.7f // chain deals slightly less
                                    awardGoldAndScoreIfKilled(subTarget)

                                    listBeams.add(
                                        LaserBeamEffect(
                                            startX = lastChainNodeX,
                                            startY = lastChainNodeY,
                                            endX = subTarget.x,
                                            endY = subTarget.y,
                                            colorHex = "#FF80AB", // Electric rose chain
                                            durationTicks = 5,
                                            isLightning = true
                                        )
                                    )
                                    lastChainNodeX = subTarget.x
                                    lastChainNodeY = subTarget.y
                                    chainCount++
                                }
                            }

                            laserBeams = laserBeams + listBeams
                            tower.lastFiredTimeMs = currentTimeMs
                        }
                        TowerType.PLASMA -> {
                            val primaryTarget = inRangeEnemies.first()
                            projectiles = projectiles + Projectile(
                                x = centerCol,
                                y = centerRow,
                                targetEnemyId = primaryTarget.id,
                                damage = tower.getDamage(),
                                isSplash = true,
                                splashRadius = 1.6f,
                                speed = 5.5f, // Arcing fire is slower
                                colorHex = tower.type.bulletColorHex
                            )
                            tower.lastFiredTimeMs = currentTimeMs
                        }
                    }
                }
            }
        }

        // Clean out any dead enemies in the list
        enemies = enemies.filter { it.health > 0 }
    }

    private fun awardGoldAndScoreIfKilled(enemy: Enemy) {
        if (enemy.health <= 0) {
            awardGoldAndScore(enemy)
        }
    }

    private fun awardGoldAndScore(enemy: Enemy) {
        gold += enemy.type.goldReward
        score += enemy.type.goldReward * 3
    }

    private fun damageEnemy(enemy: Enemy, damage: Float, isSplash: Boolean, splashRadius: Float, colorHex: String) {
        if (isSplash) {
            // Apply damage to all enemies in splashRadius
            enemies.forEach { other ->
                val dx = other.x - enemy.x
                val dy = other.y - enemy.y
                val dist = sqrt(dx * dx + dy * dy)
                if (dist <= splashRadius) {
                    val damageRatio = (1f - (dist / splashRadius * 0.4f)).coerceIn(0.2f, 1f)
                    other.health -= damage * damageRatio
                    if (other.health <= 0) {
                        awardGoldAndScore(other)
                    }
                }
            }
            // Plasma Blast Particle burst
            spawnExplosionParticles(enemy.x, enemy.y, colorHex, particlesCount = 16, force = 4f)
        } else {
            // Single target hit
            enemy.health -= damage
            if (enemy.health <= 0) {
                awardGoldAndScore(enemy)
            }
            // Bullet Sparks Particle burst
            spawnExplosionParticles(enemy.x, enemy.y, colorHex, particlesCount = 6, force = 2.2f)
        }
    }

    private fun spawnExplosionParticles(x: Float, y: Float, color: String, particlesCount: Int, force: Float) {
        val newParticles = mutableListOf<ParticleEffect>()
        for (i in 0 until particlesCount) {
            val angle = Math.random() * 2 * Math.PI
            val speedFactor = 0.2f + Math.random() * force
            val vx = (Math.cos(angle) * speedFactor).toFloat()
            val vy = (Math.sin(angle) * speedFactor).toFloat()
            val lifespan = 12 + (Math.random() * 15).toInt()

            newParticles.add(
                ParticleEffect(
                    x = x,
                    y = y,
                    velocityX = vx,
                    velocityY = vy,
                    colorHex = color,
                    lifespan = lifespan,
                    maxLifespan = lifespan
                )
            )
        }
        particles = particles + newParticles
    }

    private fun spawnEnemy(type: EnemyType) {
        val spawnPoint = selectedMap.path[0]
        enemies = enemies + Enemy(
            type = type,
            x = spawnPoint.col + 0.5f,
            y = spawnPoint.row + 0.5f,
            health = type.maxHealth * (1f + waveReached * 0.22f) // Enemies scale up stronger each wave
        )
    }

    private fun triggerGameOver() {
        gameState = GameState.GAMEOVER
        stopGameLoop()
    }

    // --- Wave Management ---

    fun startNextWave() {
        if (waveInProgress || gameState != GameState.PLAYING) return

        waveReached++
        waveInProgress = true
        ticksSinceLastSpawn = 0

        // Build enemy lineup list based on current wave scale
        spawnQueue.clear()

        val waveLevel = waveReached
        // Boss waves appear every 10 levels
        val isBossWave = (waveLevel % 10 == 0)

        val scoutCount = if (isBossWave) 6 else (4 + waveLevel * 2).coerceAtMost(25)
        val soldierCount = if (isBossWave) 8 else (2 + waveLevel * 3).coerceAtMost(30)
        val bruteCount = when {
            waveLevel < 3 -> 0
            isBossWave -> 5
            else -> (waveLevel - 2).coerceAtMost(12)
        }

        // Add to spawn lineup
        repeat(scoutCount) { spawnQueue.add(EnemyType.RUNNER) }
        repeat(soldierCount) { spawnQueue.add(EnemyType.SOLDIER) }
        repeat(bruteCount) { spawnQueue.add(EnemyType.BRUTE) }

        if (isBossWave) {
            spawnQueue.add(EnemyType.BOSS)
        }

        // Shuffle queue slightly but keep tougher enemies on the later side of the horde
        spawnQueue.shuffle()
        if (isBossWave) {
            // Guarantee boss is at the back
            spawnQueue.add(EnemyType.BOSS)
        }
    }

    // --- Tower Interaction Methods (HUD & Grid) ---

    fun onGridCellSelect(col: Int, row: Int) {
        // Clear previous inspection states
        selectedTowerForInspection = null

        val path = selectedMap.path
        val isCellOnPath = path.any { it.col == col && it.row == row }

        if (isCellOnPath) {
            selectedGridCell = null
            return // Cannot build or inspect on pathways
        }

        val existingTower = towers.find { it.col == col && it.row == row }
        if (existingTower != null) {
            selectedTowerForInspection = existingTower
            selectedGridCell = null
        } else {
            selectedGridCell = GridPosition(col, row)
        }
    }

    fun buildTower() {
        val cell = selectedGridCell ?: return
        val cost = activeBuildTowerType.baseCost

        if (gold >= cost) {
            gold -= cost
            towers = towers + Tower(
                col = cell.col,
                row = cell.row,
                type = activeBuildTowerType
            )
            selectedGridCell = null
            score += (cost * 0.4f).toInt()
        }
    }

    fun upgradeTowerSpec(tower: Tower) {
        val cost = tower.getCostForUpgrade()
        if (gold >= cost) {
            gold -= cost
            tower.level++
            selectedTowerForInspection = null // Close detail bottom sheet
            score += (cost * 0.5f).toInt()
        }
    }

    fun sellTowerSpec(tower: Tower) {
        val reward = tower.getSellValue()
        gold += reward
        towers = towers.filter { it.id != tower.id }
        selectedTowerForInspection = null // Close detail bottom sheet
    }

    // --- Persistency Pipeline ---

    fun submitScore(playerName: String) {
        val nameTrimmed = playerName.trim().ifEmpty { "Tower Defender" }
        viewModelScope.launch {
            repository.insertScore(
                HighScore(
                    playerName = nameTrimmed,
                    score = score,
                    waveReached = waveReached,
                    mapName = selectedMap.name
                )
            )
            // Navigate back to menu after saving score
            gameState = GameState.MENU
        }
    }

    fun clearAllHighScores() {
        viewModelScope.launch {
            repository.clearAllScores()
        }
    }
}
