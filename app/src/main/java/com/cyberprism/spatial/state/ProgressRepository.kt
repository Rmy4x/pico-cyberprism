package com.cyberprism.spatial.state

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class LeaderboardEntry(
    val score: Int,
    val grade: String,
    val date: String,
)

data class LevelProgress(
    val bestStars: Int = 0,
    val quizPassed: Boolean = false,
    val bestScore: Int = 0,
    val leaderboard: List<LeaderboardEntry> = emptyList(),
)

class ProgressRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadProgress(scenarioIds: List<String>): Map<String, LevelProgress> =
        scenarioIds.associateWith { id ->
            val board = loadLeaderboard(id)
            LevelProgress(
                bestStars = prefs.getInt(bestStarsKey(id), 0),
                quizPassed = prefs.getBoolean(quizPassedKey(id), false),
                bestScore = board.maxOfOrNull { it.score } ?: 0,
                leaderboard = board,
            )
        }

    fun loadLeaderboard(scenarioId: String): List<LeaderboardEntry> {
        val raw = prefs.getString(leaderboardKey(scenarioId), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        LeaderboardEntry(
                            score = o.optInt("score", 0),
                            grade = o.optString("grade", "C"),
                            date = o.optString("date", ""),
                        )
                    )
                }
            }.sortedByDescending { it.score }.take(MAX_LEADERBOARD_ENTRIES)
        }.getOrDefault(emptyList())
    }

    /**
     * Inserts a non-demo run score into the top-5 leaderboard for [scenarioId].
     * Returns (updatedTop5, isNewRecord, insertedIndexOrMinusOne).
     */
    fun recordScore(
        scenarioId: String,
        score: Int,
        grade: String,
    ): Triple<List<LeaderboardEntry>, Boolean, Int> {
        val current = loadLeaderboard(scenarioId)
        val prevBest = current.maxOfOrNull { it.score } ?: 0
        val isNewRecord = score > prevBest && score > 0
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val entry = LeaderboardEntry(score = score, grade = grade, date = today)

        val sorted = (current + entry).sortedWith(
            compareByDescending<LeaderboardEntry> { it.score }
        )
        val top5 = sorted.take(MAX_LEADERBOARD_ENTRIES)
        val insertedIdx = top5.indexOfFirst { it === entry }

        val arr = JSONArray()
        for (item in top5) {
            arr.put(
                JSONObject().apply {
                    put("score", item.score)
                    put("grade", item.grade)
                    put("date", item.date)
                }
            )
        }
        prefs.edit().putString(leaderboardKey(scenarioId), arr.toString()).apply()
        return Triple(top5, isNewRecord, insertedIdx)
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
        const val MAX_LEADERBOARD_ENTRIES = 5
        fun bestStarsKey(scenarioId: String) = "best_stars_$scenarioId"
        fun quizPassedKey(scenarioId: String) = "quiz_passed_$scenarioId"
        fun leaderboardKey(scenarioId: String) = "leaderboard_$scenarioId"
    }
}
