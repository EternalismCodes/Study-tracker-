package com.eternal.studystreak

import android.app.AppOpsManager
import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Calendar days. COUNTED: goal reached the day after the previous goal day (adds a day). SAVED: reached after
 * missing exactly one day (keeps the streak, adds nothing). Missing two days in a row starts again.
 */
enum class DayState { COUNTED, SAVED, NONE }

data class DayBar(val label: String, val min: Int, val state: DayState, val goalMin: Int)

data class Stats(
    val todayMin: Int,
    val todayState: DayState,
    val streak: Int,
    val savedInStreak: Int,
    val best: Int,
    val week: List<DayBar>,
    val weekMin: Int,
    val totalMin: Int,
    val levelName: String,
    val xpInLevel: Int,
    val xpForLevel: Int,
    /** Yesterday was missed: reaching today's goal keeps the streak but adds nothing. */
    val saveToday: Boolean = false
)

private val LEVELS = listOf(
    "Newbie", "Scholar", "Bookworm", "Brainiac", "Genius", "Sage", "Legend"
)
const val XP_PER_LEVEL = 300

fun computeStats(days: Map<String, DayRow>, currentGoal: Int): Stats {
    val today = LocalDate.now()
    fun goalFor(d: LocalDate): Int {
        val g = days[d.toString()]?.goalMin ?: 0
        return if (d == today || g <= 0) currentGoal else g
    }
    fun sec(d: LocalDate): Int = days[d.toString()]?.studySec ?: 0

    // Walk the days the goal was reached, oldest first
    val states = HashMap<String, DayState>()
    var streak = 0
    var saved = 0
    var best = 0
    var lastHit: LocalDate? = null
    for (key in days.keys.sorted()) {
        val date = LocalDate.parse(key)
        val r = days[key] ?: continue
        if (r.studySec < max(goalFor(date), 1) * 60) continue
        val gap = lastHit?.let { date.toEpochDay() - it.toEpochDay() } ?: Long.MAX_VALUE
        states[key] = when (gap) {
            1L -> {
                streak++
                DayState.COUNTED
            }
            2L -> {
                saved++
                DayState.SAVED
            }
            else -> {
                streak = 1
                saved = 0
                DayState.COUNTED
            }
        }
        lastHit = date
        best = max(best, streak)
    }
    val since = lastHit?.let { today.toEpochDay() - it.toEpochDay() } ?: Long.MAX_VALUE
    if (since > 2L) {
        streak = 0
        saved = 0
    }
    fun state(d: LocalDate) = states[d.toString()] ?: DayState.NONE

    val week = (6 downTo 0).map {
        val dd = today.minusDays(it.toLong())
        DayBar(dd.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), sec(dd) / 60, state(dd), goalFor(dd))
    }
    val total = days.values.sumOf { it.studySec } / 60
    val lvl = min(total / XP_PER_LEVEL, LEVELS.size - 1)
    return Stats(
        todayMin = sec(today) / 60,
        todayState = state(today),
        streak = streak,
        savedInStreak = saved,
        best = best,
        week = week,
        weekMin = week.sumOf { it.min },
        totalMin = total,
        levelName = LEVELS[lvl],
        xpInLevel = total % XP_PER_LEVEL,
        xpForLevel = XP_PER_LEVEL,
        saveToday = since == 2L
    )
}

object Perms {
    /** "All files access": lets the app find and read any PDF on the phone by its title. */
    fun allFiles(c: Context): Boolean =
        android.os.Build.VERSION.SDK_INT >= 30 && android.os.Environment.isExternalStorageManager()

    fun usage(c: Context): Boolean {
        val a = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val m = a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        return m == AppOpsManager.MODE_ALLOWED
    }

    fun notifListener(c: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.packageName)

    fun accessibility(c: Context): Boolean {
        val s = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return s.contains(c.packageName)
    }

    fun battery(c: Context): Boolean =
        (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)
}
