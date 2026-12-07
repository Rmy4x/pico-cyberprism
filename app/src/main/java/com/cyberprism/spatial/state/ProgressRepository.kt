package com.cyberprism.spatial.state

import android.content.Context
import android.content.SharedPreferences

data class LevelProgress(
    val bestStars: Int = 0,
    val quizPassed: Boolean = false,
)

class ProgressRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadProgress(scenarioIds: List<String>): Map<String, LevelProgress> =
        scenarioIds.associateWith { id ->
            LevelProgress(
                bestStars = prefs.getInt(bestStarsKey(id), 0),
                quizPassed = prefs.getBoolean(quizPassedKey(id), false),
            )
        }

    fun saveBestStarsIfHigher(scenarioId: String, stars: Int): Boolean {
        val prev = prefs.getInt(bestStarsKey(scenarioId), 0)
        if (stars <= prev) return false
        prefs.edit().putInt(bestStarsKey(scenarioId), stars).apply()
        return true
    }

    fun markQuizPassed(scenarioId: String) {
        if (!prefs.getBoolean(quizPassedKey(scenarioId), false)) {
            prefs.edit().putBoolean(quizPassedKey(scenarioId), true).apply()
        }
    }

    fun isTutorialDone(): Boolean = prefs.getBoolean(KEY_TUTORIAL_DONE, false)

    fun setTutorialDone(done: Boolean) {
        prefs.edit().putBoolean(KEY_TUTORIAL_DONE, done).apply()
    }

    private companion object {
        const val PREFS_NAME = "cyberprism_progress"
        const val KEY_TUTORIAL_DONE = "tutorial_done"
        fun bestStarsKey(scenarioId: String) = "best_stars_$scenarioId"
        fun quizPassedKey(scenarioId: String) = "quiz_passed_$scenarioId"
    }
}
