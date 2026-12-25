package com.eternal.studystreak

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.roundToInt

data class Phase(val work: Boolean, val min: Int)

data class FocusPlan(val phases: List<Phase>, val pickSec: Int, val why: String) {
    val totalMin: Int get() = phases.sumOf { it.min }
    val workMin: Int get() = phases.filter { it.work }.sumOf { it.min }
}

/** RUN: studying, the clock moves. HOLD: call or alarm, paused for free. IDLE: paused and may cost XP. */
enum class Beat { RUN, HOLD, IDLE }

data class FocusState(val work: Boolean, val phaseLeftSec: Int, val totalLeftSec: Int)

/** Plans and runs focus sessions. The session is wall-clock based and survives restarts. */
object Focus {
    private const val COOLDOWN_MS = 30 * 60_000L

    private fun history(days: Long): List<Seg> = Store.db.segs(LocalDate.now().minusDays(days).toString())

    private fun hourOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).hour

    /** Share (0..1) of recent study days on which this hour had studying. */
    private fun hourShare(segs: List<Seg>, hour: Int): Double {
        val days = segs.groupBy { it.day }
        if (days.size < 5) return 0.0
        val hit = days.values.count { list ->
            list.any { s -> hour in hourOf(s.start)..maxOf(hourOf(s.start), hourOf(s.end)) }
        }
        return hit.toDouble() / days.size
    }

    fun usualTime(): Boolean = hourShare(history(14), LocalTime.now().hour) >= 0.4

    /** Median length in minutes of the user's unbroken study stretches (breaks under 2 minutes are ignored). */
    private fun typicalStretch(segs: List<Seg>): Int? {
        val lengths = ArrayList<Long>()
        var start = 0L
        var end = 0L
        for (s in segs.sortedBy { it.start }) {
            if (start != 0L && s.start - end <= 120_000L) {
                end = maxOf(end, s.end)
            } else {
                if (end - start >= 180_000L) lengths.add((end - start) / 60_000L)
                start = s.start
                end = s.end
            }
        }
        if (end - start >= 180_000L) lengths.add((end - start) / 60_000L)
        if (lengths.size < 3) return null
        return lengths.sorted()[lengths.size / 2].toInt()
    }

    /** [minutes] overrides the suggested length when the user picks their own. */
    fun plan(minutes: Int? = null): FocusPlan {
        val p = Store.prefs
        val segs = history(30)
        val measured = typicalStretch(segs)
        val stretch = measured ?: 25
        val hour = LocalTime.now().hour
        val affinity = hourShare(segs, hour)
        val completion = (p.focusDone + 2.0) / (p.focusTried + 3.0)
        val done = (Store.db.allDaily()[LocalDate.now().toString()]?.studySec ?: 0) / 60
        val left = (p.goalMin - done).let { if (it <= 0) p.goalMin / 2 else it }

        // a session is a bit longer than one stretch; good hours and finished sessions lengthen it
        var len = stretch * 1.6 * (0.8 + 0.4 * affinity) * (0.7 + 0.45 * completion)
        if (hour >= 23 || hour < 5) len *= 0.7
        len = minOf(len, left + 10.0).coerceIn(15.0, 120.0)
        val total = minutes ?: ((len / 5).roundToInt() * 5)

        val block = stretch.coerceIn(20, 45)
        val phases = ArrayList<Phase>()
        if (total <= block + 10) {
            phases.add(Phase(true, total))
        } else {
            val n = ceil(total / (block + 5.0)).toInt().coerceAtLeast(2)
            val work = total - 5 * (n - 1)
            for (i in 0 until n) {
                phases.add(Phase(true, work / n + if (i < work % n) 1 else 0))
                if (i < n - 1) phases.add(Phase(false, 5))
            }
        }
        val pick = (total * 60 * 12 / 100).coerceIn(90, 360)
        val why = (if (measured == null) "Starting estimate, it learns your stretches as you study. "
        else "You usually study $stretch min in one go. ") +
            (if (affinity >= 0.4) "This is one of your usual study hours. " else "") +
            "$left min left on today's goal."
        return FocusPlan(phases, pick, why)
    }

    private fun phases(): List<Phase> = Store.prefs.focusPlan.split(",").mapNotNull {
        val n = it.dropLast(1).toIntOrNull() ?: return@mapNotNull null
        Phase(it.endsWith("w"), n)
    }

    fun start(plan: FocusPlan, ultra: Int = 0) {
        val p = Store.prefs
        if (state() != null) return // a second tap must not restart a running session
        p.focusPlan = plan.phases.joinToString(",") { "${it.min}${if (it.work) "w" else "b"}" }
        p.focusPickLeft = plan.pickSec
        p.focusUltra = ultra
        if (ultra != 0) {
            Ultra.endedBecause = ""
            Ultra.reset()
        }
        p.focusStudiedSec = 0
        p.focusIdleMs = 0L
        p.focusCharged = 0
        p.focusBeatAt = System.currentTimeMillis()
        p.focusTried = p.focusTried + 1
        p.focusStart = System.currentTimeMillis()
    }

    @Volatile private var studying = false
    @Volatile private var studyingAt = 0L

    fun setStudying(v: Boolean) {
        studying = v
        studyingAt = System.currentTimeMillis()
    }

    /** A work block is running and a study app is in front right now. */
    fun studyingNow(): Boolean = studying && System.currentTimeMillis() - studyingAt < 8_000L && working()

    /**
     * Session time only moves while studying: otherwise the start is pushed forward by the time that passed.
     * A gap of more than 10 seconds means the phone was asleep, which counts as idle.
     */
    @Synchronized
    fun beat(kind: Beat) {
        val p = Store.prefs
        if (p.focusStart <= 0L) return
        val now = System.currentTimeMillis()
        val last = p.focusBeatAt
        val gap = now - last
        if (last <= 0L || gap <= 0L) {
            p.focusBeatAt = now
            return
        }
        if (gap < 500L) return
        val then = state(last)
        val asleep = gap > 10_000L
        if (then != null && (asleep || kind != Beat.RUN)) {
            // time left in a break still passes normally
            val paused = if (then.work) gap else gap - then.phaseLeftSec * 1000L
            if (paused > 0L) {
                p.focusStart = p.focusStart + paused
                if (asleep || kind == Beat.IDLE) charge(paused)
            }
        }
        p.focusBeatAt = now
    }

    /** 90 seconds of grace, then 1 XP per idle minute. Two idle hours abandon the session. */
    private fun charge(ms: Long) {
        val p = Store.prefs
        p.focusIdleMs = p.focusIdleMs + ms
        val due = (((p.focusIdleMs / 1000L) - 90L).coerceAtLeast(0L) / 60L).toInt()
        if (due > p.focusCharged) {
            Xp.penalty(due - p.focusCharged)
            p.focusCharged = due
        }
        if (p.focusIdleMs > 2 * 3600_000L) {
            p.focusStart = 0L
            p.focusEndedAt = System.currentTimeMillis()
        }
    }

    fun state(at: Long = System.currentTimeMillis()): FocusState? {
        val start = Store.prefs.focusStart
        if (start <= 0L) return null
        val list = phases()
        val total = list.sumOf { it.min } * 60
        val gone = ((at - start) / 1000L).toInt().coerceAtLeast(0)
        if (gone >= total) return null
        var acc = 0
        for (ph in list) {
            acc += ph.min * 60
            if (gone < acc) return FocusState(ph.work, acc - gone, total - gone)
        }
        return null
    }

    fun active(): Boolean = state() != null

    fun working(): Boolean = state()?.work == true

    /** Closes a session whose time is up. Returns the bonus XP, or null if nothing just ended. */
    @Synchronized
    fun finishIfDone(): Int? {
        val p = Store.prefs
        if (p.focusStart > 0L && System.currentTimeMillis() - p.focusBeatAt > 10_000L) beat(Beat.IDLE)
        if (p.focusStart <= 0L || state() != null) return null
        val work = phases().filter { it.work }.sumOf { it.min }
        var bonus = 0
        // the bonus needs real studying, not just waiting the timer out
        if (p.focusStudiedSec >= work * 60 * 6 / 10) {
            // ultra focus is much harder to sit through, so it pays three times the bonus
            bonus = if (p.focusUltra != 0) work * 3 / 2 else work / 2
            p.xpBonusSec = p.xpBonusSec + bonus * 60
            p.focusDone = p.focusDone + 1
        }
        p.focusRewardXp = bonus
        p.focusRewardMin = p.focusStudiedSec / 60
        p.focusReward = true
        p.focusStart = 0L
        p.focusEndedAt = System.currentTimeMillis()
        return bonus
    }

    fun quitCost(): Int = maxOf(5, (state()?.totalLeftSec ?: 0) / 60)

    fun quit() {
        val p = Store.prefs
        if (state() == null) return
        Xp.penalty(quitCost())
        p.focusStart = 0L
        p.focusEndedAt = System.currentTimeMillis()
    }

    /** Ultra focus gave up on the session: no bonus, and the XP cost of quitting (at least 20). */
    @Synchronized
    fun fail(): Int {
        val p = Store.prefs
        if (state() == null) return 0
        val cost = maxOf(20, quitCost())
        Xp.penalty(cost)
        p.focusStart = 0L
        p.focusEndedAt = System.currentTimeMillis()
        return cost
    }

    /** Skipping the automatic start also costs XP and buys 30 quiet minutes. */
    fun skip() {
        Xp.penalty(5)
        Store.prefs.focusEndedAt = System.currentTimeMillis()
    }

    fun shouldForce(c: android.content.Context): Boolean {
        val p = Store.prefs
        if (!p.focusAuto || !p.trackingOn || !p.advanced || !Perms.accessibility(c) || active()) return false
        if (System.currentTimeMillis() - p.focusEndedAt < COOLDOWN_MS) return false
        val done = Store.db.allDaily()[LocalDate.now().toString()]?.studySec ?: 0
        return done < p.goalMin * 60 && usualTime()
    }
}
