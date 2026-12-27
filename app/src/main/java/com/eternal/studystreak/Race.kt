package com.eternal.studystreak

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** You against your own best recent same weekday, at the same time of day. */
object Ghost {
    /** "7 min ahead of your best Sunday", or null when there is no earlier day to race. */
    fun line(now: Long = System.currentTimeMillis()): String? {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val intoDay = now - today.atStartOfDay(zone).toInstant().toEpochMilli()
        val segs = Store.db.segs(today.minusDays(29).toString())
        fun secondsBy(day: LocalDate): Long {
            val cut = day.atStartOfDay(zone).toInstant().toEpochMilli() + intoDay
            val key = day.toString()
            return segs.filter { it.day == key }.sumOf { (minOf(it.end, cut) - it.start).coerceAtLeast(0L) } / 1000L
        }
        val best = (1L..4L).maxOf { secondsBy(today.minusWeeks(it)) }
        if (best < 60) return null
        val diff = (secondsBy(today) - best) / 60
        val day = today.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
        return when {
            diff > 0 -> "$diff min ahead of your best $day"
            diff < 0 -> "${-diff} min behind your best $day"
            else -> "Level with your best $day"
        }
    }
}

/** XP staked on a promise: so many minutes of a subject before a time today. Kept, it pays double. */
object Bets {
    data class Bet(
        val subject: String, val minutes: Int, val stake: Int,
        val placed: Long, val deadline: Long, val state: String
    )

    val SUBJECTS = listOf("Anything", "Maths", "Physics", "Chemistry", "Biology", "English", "Social")
    private val SOCIAL = listOf("History", "Geography", "Polity", "Civics", "Economics", "Social")

    fun current(): Bet? = try {
        val o = JSONObject(Store.prefs.bet)
        Bet(
            o.getString("subject"), o.getInt("minutes"), o.getInt("stake"),
            o.getLong("placed"), o.getLong("deadline"), o.getString("state")
        )
    } catch (e: Exception) {
        null
    }

    private fun save(b: Bet?) {
        Store.prefs.bet = if (b == null) "" else JSONObject().put("subject", b.subject).put("minutes", b.minutes)
            .put("stake", b.stake).put("placed", b.placed).put("deadline", b.deadline).put("state", b.state).toString()
        Store.bump()
    }

    private fun matches(wanted: String, subject: String?): Boolean = when (wanted) {
        "Anything" -> true
        "Social" -> subject != null && SOCIAL.any { subject.contains(it, ignoreCase = true) }
        else -> subject?.contains(wanted, ignoreCase = true) == true
    }

    /** Seconds that count towards [b]: studied between placing it and its deadline. */
    fun progressSec(b: Bet): Long {
        val day = Instant.ofEpochMilli(b.placed).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        return Store.db.segs(day)
            .filter { matches(b.subject, Chapters.find(it.label)?.subject ?: it.subject) }
            .sumOf { (minOf(it.end, b.deadline) - maxOf(it.start, b.placed)).coerceAtLeast(0L) } / 1000L
    }

    @Synchronized
    fun place(subject: String, minutes: Int, stake: Int, deadline: Long): Boolean {
        val now = System.currentTimeMillis()
        if (current()?.state == "open") return false
        if (stake <= 0 || stake > Xp.balance() || deadline - now < minutes * 60_000L) return false
        Store.prefs.xpSpent += stake
        save(Bet(subject, minutes, stake, now, deadline, "open"))
        return true
    }

    /** A bet placed by mistake can be taken back for two minutes. */
    @Synchronized
    fun takeBack() {
        val b = current() ?: return
        if (b.state != "open" || System.currentTimeMillis() - b.placed > 120_000L) return
        Store.prefs.xpSpent -= b.stake
        save(null)
    }

    /** Pays out or writes off an open bet. Safe to call as often as you like. */
    @Synchronized
    fun settle() {
        val b = current() ?: return
        if (b.state != "open") return
        if (progressSec(b) >= b.minutes * 60L) {
            Store.prefs.xpSpent -= b.stake
            Store.prefs.xpBonusSec += b.stake * 60
            save(b.copy(state = "won"))
        } else if (System.currentTimeMillis() > b.deadline) {
            save(b.copy(state = "lost"))
        }
    }

    @Synchronized
    fun clear() {
        if (current()?.state != "open") save(null)
    }
}
