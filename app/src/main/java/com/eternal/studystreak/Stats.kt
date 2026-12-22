package com.eternal.studystreak

import android.app.AppOpsManager
import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** COUNTED: goal reached in the first 12 hours of your day. SAVED: reached in the last 12 hours (keeps the streak, adds nothing). */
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
    val xpForLevel: Int
)

private val LEVELS = listOf(
    "Newbie", "Scholar", "Bookworm", "Brainiac", "Genius", "Sage", "Legend"
)
const val XP_PER_LEVEL = 300

/**
 * Daily totals reset at midnight, as usual. Only the streak rule uses a personal anchor: the time of day you
 * first studied (adjustable in Settings). A goal reached within 12 hours after that time of day counts toward
 * the streak; reached in the other 12 hours it only saves it.
 */
object Day {
    fun offsetMin(): Int {
        val p = Store.prefs
        val v = p.dayStartMin
        if (v >= 0) return v
        val first = try { Store.db.firstStudyMs() } catch (e: Exception) { null } ?: return 0
        val m = Instant.ofEpochMilli(first).atZone(ZoneId.systemDefault()).let { it.hour * 60 + it.minute }
        p.dayStartMin = m
        return m
    }

    fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

    fun today(): LocalDate = LocalDate.now()

    private fun relMin(ms: Long): Int {
        val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        return ((t.hour * 60 + t.minute - offsetMin()) % 1440 + 1440) % 1440
    }

    /** True when a goal reached at this moment counts toward the streak. */
    fun counts(ms: Long): Boolean = relMin(ms) < 720

    fun countsNow(): Boolean = counts(System.currentTimeMillis())

    /** Clock time at which the counting window ends. */
    fun windowEnd(): String { val m = (offsetMin() + 720) % 1440; return "%02d:%02d".format(m / 60, m % 60) }

    fun label(): String { val m = offsetMin(); return "%02d:%02d".format(m / 60, m % 60) }
}

private fun stateOf(r: DayRow?, goalMin: Int, date: LocalDate): DayState {
    if (r == null) return DayState.NONE
    val goal = max(goalMin, 1)
    if (r.studySec < goal * 60) return DayState.NONE
    if (r.hitMs <= 0L) return DayState.COUNTED // older data without a timestamp
    return if (Day.counts(r.hitMs)) DayState.COUNTED else DayState.SAVED
}

fun computeStats(days: Map<String, DayRow>, currentGoal: Int): Stats {
    val today = Day.today()
    fun goalFor(d: LocalDate): Int {
        val g = days[d.toString()]?.goalMin ?: 0
        return if (d == today || g <= 0) currentGoal else g
    }
    fun sec(d: LocalDate): Int = days[d.toString()]?.studySec ?: 0
    fun state(d: LocalDate) = stateOf(days[d.toString()], goalFor(d), d)

    // Today never breaks the streak while it is still running; it only adds to it once the goal is met.
    var d = if (state(today) != DayState.NONE) today else today.minusDays(1)
    var streak = 0
    var saved = 0
    while (true) {
        val st = state(d)
        if (st == DayState.NONE) break
        if (st == DayState.COUNTED) streak++ else saved++
        d = d.minusDays(1)
    }

    // best run, walking forward through all recorded days
    var best = 0
    var run = 0
    val first = days.keys.minOrNull()?.let { LocalDate.parse(it) }
    if (first != null) {
        var cur: LocalDate = first
        while (!cur.isAfter(today)) {
            when (state(cur)) {
                DayState.COUNTED -> {
                    run++
                    best = max(best, run)
                }
                DayState.SAVED -> {}
                DayState.NONE -> if (cur != today) run = 0
            }
            cur = cur.plusDays(1)
        }
    }
    best = max(best, streak)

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
        xpForLevel = XP_PER_LEVEL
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
