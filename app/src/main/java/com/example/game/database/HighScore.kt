package com.example.game.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "high_scores")
data class HighScore(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val playerName: String,
    val score: Int,
    val waveReached: Int,
    val mapName: String,
    val timestamp: Long = System.currentTimeMillis()
)
