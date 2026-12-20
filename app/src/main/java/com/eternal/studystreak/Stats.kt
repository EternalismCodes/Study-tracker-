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

data class DayBar(val label: String, val min: Int)

data class Stats(
    val todayMin: Int,
    val streak: Int,
    val best: Int,
    val week: List<DayBar>,
    val weekMin: Int,
    val totalMin: Int,
    val levelName: String,
    val xpInLevel: Int,
    val xpForLevel: Int
)

private val LEVELS = listOf(
    "Newbie 🌱", "Scholar 📘", "Bookworm 🐛", "Brainiac 🧠", "Genius ⚡", "Sage 🔮", "Legend 👑"
)
const val XP_PER_LEVEL = 300

fun computeStats(days: Map<String, DayRow>, goalMin: Int): Stats {
    val goalSec = max(goalMin, 1) * 60
    val today = LocalDate.now()
    fun sec(d: LocalDate): Int = days[d.toString()]?.studySec ?: 0

    // Today only keeps the streak alive once the goal is met; until then it runs from yesterday.
    var d = if (sec(today) >= goalSec) today else today.minusDays(1)
    var streak = 0
    while (sec(d) >= goalSec) {
        streak++
        d = d.minusDays(1)
    }

    var best = 0
    var run = 0
    var prev: LocalDate? = null
    val goalDays = days.filter { it.value.studySec >= goalSec }.keys.map { LocalDate.parse(it) }.sorted()
    for (k in goalDays) {
        val p = prev
        run = if (p != null && p.plusDays(1) == k) run + 1 else 1
        best = max(best, run)
        prev = k
    }
    best = max(best, streak)

    val week = (6 downTo 0).map {
        val dd = today.minusDays(it.toLong())
        DayBar(dd.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), sec(dd) / 60)
    }
    val total = days.values.sumOf { it.studySec } / 60
    val lvl = min(total / XP_PER_LEVEL, LEVELS.size - 1)
    return Stats(
        todayMin = sec(today) / 60,
        streak = streak,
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
