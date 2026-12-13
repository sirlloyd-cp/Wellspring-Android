package com.lloyd.wellspring.data

import android.content.Context
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manager class for tracking and retrieving monthly application statistics.
 *
 * @param context Application context used for SharedPreferences access.
 */
class StatsManager(context: Context) {
    private val prefs = context.getSharedPreferences("app_stats", Context.MODE_PRIVATE)

    data class MonthlyStats(
        val apiCalls: Int,
        val versesRead: Int,
        val searches: Int,
        val monthLabel: String
    )

    private val _stats = MutableStateFlow(getCurrentMonthlyStats())
    val stats: StateFlow<MonthlyStats> = _stats.asStateFlow()

    fun incrementApiCalls() = incrementStat(KEY_API_CALLS)
    fun incrementVersesRead() = incrementStat(KEY_VERSES_READ)
    fun incrementSearches() = incrementStat(KEY_SEARCHES)

    private fun incrementStat(baseKey: String) {
        val key = getMonthlyKey(baseKey)
        val currentCount = prefs.getInt(key, 0)
        prefs.edit().putInt(key, currentCount + 1).apply()
        _stats.value = getCurrentMonthlyStats()
    }

    private fun getCurrentMonthlyStats(): MonthlyStats {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1 // Calendar.MONTH is 0-indexed
        
        val monthName = when (calendar.get(Calendar.MONTH)) {
            Calendar.JANUARY -> "January"
            Calendar.FEBRUARY -> "February"
            Calendar.MARCH -> "March"
            Calendar.APRIL -> "April"
            Calendar.MAY -> "May"
            Calendar.JUNE -> "June"
            Calendar.JULY -> "July"
            Calendar.AUGUST -> "August"
            Calendar.SEPTEMBER -> "September"
            Calendar.OCTOBER -> "October"
            Calendar.NOVEMBER -> "November"
            Calendar.DECEMBER -> "December"
            else -> "Unknown"
        }

        return MonthlyStats(
            apiCalls = prefs.getInt(getMonthlyKey(KEY_API_CALLS), 0),
            versesRead = prefs.getInt(getMonthlyKey(KEY_VERSES_READ), 0),
            searches = prefs.getInt(getMonthlyKey(KEY_SEARCHES), 0),
            monthLabel = "$monthName $year"
        )
    }

    private fun getMonthlyKey(baseKey: String): String {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        return "${baseKey}_${year}_$month"
    }

    fun resetStats() {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        
        prefs.edit()
            .putInt("${KEY_API_CALLS}_${year}_$month", 0)
            .putInt("${KEY_VERSES_READ}_${year}_$month", 0)
            .putInt("${KEY_SEARCHES}_${year}_$month", 0)
            .apply()
        _stats.value = getCurrentMonthlyStats()
    }

    companion object {
        private const val KEY_API_CALLS = "api_calls"
        private const val KEY_VERSES_READ = "verses_read"
        private const val KEY_SEARCHES = "searches"
    }
}
