package com.eternal.studystreak

import android.app.AppOpsManager
import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * COUNTED: goal reached within 24 hours of the previous time you reached it (adds a day).
 * SAVED: reached 24 to 36 hours after it (keeps the streak, adds nothing). Later than 36 hours starts again.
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
    /** Last moment to reach the goal and add a day / keep the streak; 0 when there is no live streak. */
    val countBy: Long = 0L,
    val saveBy: Long = 0L
)

private val LEVELS = listOf(
    "Newbie", "Scholar", "Bookworm", "Brainiac", "Genius", "Sage", "Legend"
)
const val XP_PER_LEVEL = 300

private const val COUNT_MS = 24L * 3600_000L
private const val SAVE_MS = 36L * 3600_000L

fun computeStats(days: Map<String, DayRow>, currentGoal: Int): Stats {
    val today = LocalDate.now()
    fun goalFor(d: LocalDate): Int {
        val g = days[d.toString()]?.goalMin ?: 0
        return if (d == today || g <= 0) currentGoal else g
    }
    fun sec(d: LocalDate): Int = days[d.toString()]?.studySec ?: 0
    fun state(d: LocalDate) = stateOf(days[d.toString()], goalFor(d), d)

    // Walk every time the goal was reached, oldest first, on a rolling clock
    val states = HashMap<String, DayState>()
    var streak = 0
    var saved = 0
    var best = 0
    var lastHit = 0L
    for (key in days.keys.sorted()) {
        val date = LocalDate.parse(key)
        val r = days[key] ?: continue
        if (r.studySec < max(goalFor(date), 1) * 60) continue
        // older data has no timestamp: assume the evening of that day
        val hit = if (r.hitMs > 0L) r.hitMs
        else date.atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val gap = hit - lastHit
        val st = when {
            lastHit == 0L || gap > SAVE_MS -> {
                streak = 1
                saved = 0
                DayState.COUNTED
            }
            gap <= COUNT_MS -> {
                streak++
                DayState.COUNTED
            }
            else -> {
                saved++
                DayState.SAVED
            }
        }
        states[key] = st
        lastHit = hit
        best = max(best, streak)
    }
    val alive = lastHit > 0L && System.currentTimeMillis() - lastHit <= SAVE_MS
    if (!alive) {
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
        countBy = if (alive) lastHit + COUNT_MS else 0L,
        saveBy = if (alive) lastHit + SAVE_MS else 0L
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
