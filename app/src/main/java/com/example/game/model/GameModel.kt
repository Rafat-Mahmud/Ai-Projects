package com.example.game.model

import androidx.compose.ui.graphics.Color
import java.util.UUID

// Grid boundaries
const val GRID_COLUMNS = 7
const val GRID_ROWS = 9

data class GridPosition(val col: Int, val row: Int)

enum class TowerType(
    val title: String,
    val description: String,
    val baseCost: Int,
    val baseRange: Float, // cell distance
    val baseDamage: Float,
    val baseFireDelayMs: Long,
    val colorHex: String,
    val bulletColorHex: String
) {
    BLASTER("Quantum Blaster", "High rate of fire, single target cannon.", 100, 2.5f, 15f, 600, "#00E5FF", "#00FFFF"),
    BEAM("Cryorail Engine", "Slowing cryo beam in a radius around the tower.", 150, 2.0f, 5f, 150, "#2979FF", "#82B1FF"),
    TESLA("Aether Tesla", "Discharges chain lightning zapping multiple targets.", 250, 2.2f, 32f, 1100, "#D500F9", "#FF00FF"),
    PLASMA("Nova Artillery", "Fires explosive plasma dealing AoE splash damage.", 300, 3.2f, 65f, 1700, "#FF3D00", "#FFD600")
}

data class Tower(
    val id: String = UUID.randomUUID().toString(),
    val col: Int,
    val row: Int,
    val type: TowerType,
    var level: Int = 1,
    var lastFiredTimeMs: Long = 0
) {
    fun getCostForUpgrade(): Int = (type.baseCost * 0.7f * level).toInt()
    fun getSellValue(): Int = (type.baseCost * 0.5f * level).toInt()
    fun getRange(): Float = type.baseRange * (1f + (level - 1) * 0.20f)
    fun getDamage(): Float = type.baseDamage * (1f + (level - 1) * 0.45f)
    fun getFireDelayMs(): Long = (type.baseFireDelayMs * (1f - (level - 1) * 0.12f)).toLong().coerceAtLeast(100)
}

enum class EnemyType(
    val title: String,
    val maxHealth: Float,
    val speed: Float, // cells per second
    val goldReward: Int,
    val valueWeight: Int, // lives lost in leaking core
    val sizeScale: Float,
    val baseColorHex: String
) {
    RUNNER("Scout Sentinel", 45f, 2.0f, 15, 1, 0.7f, "#FFEB3B"),
    SOLDIER("Void Wanderer", 110f, 1.3f, 25, 2, 0.9f, "#00E676"),
    BRUTE("Abyssal Goliath", 350f, 0.75f, 60, 5, 1.25f, "#AA00FF"),
    BOSS("Hyperion Leviathan", 1500f, 0.45f, 200, 15, 1.6f, "#FF1744")
}

data class Enemy(
    val id: String = UUID.randomUUID().toString(),
    val type: EnemyType,
    var x: Float,
    var y: Float,
    var health: Float,
    var currentWaypointIndex: Int = 0,
    var slowDurationTicks: Int = 0, // Number of ticks remaining for slowing debuff
    val maxHealth: Float = type.maxHealth
) {
    fun getSpeed(speedScaling: Float = 1.0f): Float {
        val multiplier = if (slowDurationTicks > 0) 0.55f else 1.0f
        return type.speed * multiplier * speedScaling
    }
    val isSlowed: Boolean get() = slowDurationTicks > 0
}

data class Projectile(
    val id: String = UUID.randomUUID().toString(),
    var x: Float,
    var y: Float,
    val targetEnemyId: String,
    val damage: Float,
    val speed: Float = 9.0f, // logical cells per second
    val isSplash: Boolean = false,
    val splashRadius: Float = 1.5f,
    val colorHex: String = "#FFFFFF"
)

data class ParticleEffect(
    val id: String = UUID.randomUUID().toString(),
    val x: Float,
    val y: Float,
    val velocityX: Float,
    val velocityY: Float,
    val colorHex: String,
    var lifespan: Int, // in frames/ticks
    val maxLifespan: Int
) {
    val alpha: Float get() = lifespan.toFloat() / maxLifespan.toFloat()
}

data class LaserBeamEffect(
    val id: String = UUID.randomUUID().toString(),
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val colorHex: String,
    var durationTicks: Int,
    val maxDurationTicks: Int = 4,
    val isLightning: Boolean = false
)

data class GameMap(
    val id: String,
    val name: String,
    val description: String,
    val path: List<GridPosition>,
    val thumbnailGradient: List<String>
)

object MapRegistry {
    val maps = listOf(
        GameMap(
            id = "serpent",
            name = "Serpent's Canyon",
            description = "A long snake-like winding pathway with deep cliffs perfect for defensive pockets.",
            path = listOf(
                GridPosition(0, 0),
                GridPosition(4, 0),
                GridPosition(4, 2),
                GridPosition(1, 2),
                GridPosition(1, 5),
                GridPosition(5, 5),
                GridPosition(5, 7),
                GridPosition(3, 7),
                GridPosition(3, 8)
            ),
            thumbnailGradient = listOf("#11998e", "#38ef7d")
        ),
        GameMap(
            id = "crossroads",
            name = "Double Bend Wilderness",
            description = "Shorter pathing structure. Forces you to concentrate heavy firepower early on.",
            path = listOf(
                GridPosition(3, 0),
                GridPosition(3, 2),
                GridPosition(1, 2),
                GridPosition(1, 4),
                GridPosition(5, 4),
                GridPosition(5, 6),
                GridPosition(3, 6),
                GridPosition(3, 8)
            ),
            thumbnailGradient = listOf("#f12711", "#f5af19")
        ),
        GameMap(
            id = "fortress",
            name = "Iron Bastion Grid",
            description = "Tough high-altitude layout curving sharply. Requires careful placement of heavy artillery.",
            path = listOf(
                GridPosition(6, 1),
                GridPosition(1, 1),
                GridPosition(1, 3),
                GridPosition(5, 3),
                GridPosition(5, 6),
                GridPosition(0, 6),
                GridPosition(0, 8)
            ),
            thumbnailGradient = listOf("#8A2387", "#E94057", "#F27121")
        )
    )
}

fun String.toColor(): Color {
    return Color(android.graphics.Color.parseColor(this))
}

