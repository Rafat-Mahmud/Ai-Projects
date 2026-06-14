package com.example.game.database

import kotlinx.coroutines.flow.Flow

class HighScoreRepository(private val highScoreDao: HighScoreDao) {
    val topScores: Flow<List<HighScore>> = highScoreDao.getTopScores()

    suspend fun insertScore(score: HighScore) {
        highScoreDao.insertScore(score)
    }

    suspend fun clearAllScores() {
        highScoreDao.clearAllScores()
    }
}
