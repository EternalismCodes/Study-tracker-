package com.eternal.studystreak

import java.time.LocalDate

data class Due(val cls: Int, val subject: String, val chapter: String, val daysAgo: Int)

/**
 * Spaced revision from what was actually studied: a chapter comes back 1 day after it was first read,
 * then 7 days after that revision, then 30. Studying it on or after the due day counts as the revision.
 */
object Revision {
    private val GAPS = longArrayOf(1, 7, 30)

    fun due(): List<Due> {
        val today = LocalDate.now()
        val days = HashMap<Triple<Int, String, String>, HashMap<String, Long>>()
        for (s in Store.db.segs(today.minusDays(120).toString())) {
            if (s.mode == "App") continue
            val t = Chapters.find(s.label)?.takeIf { it.matched } ?: continue
            val m = days.getOrPut(Triple(t.cls, t.subject, t.chapter)) { HashMap() }
            m[s.day] = (m[s.day] ?: 0L) + (s.end - s.start)
        }
        val out = ArrayList<Pair<Long, Due>>()
        for ((key, perDay) in days) {
            // a two minute glance is neither a first read nor a revision
            val studied = perDay.filterValues { it >= 120_000L }.keys.map { LocalDate.parse(it) }.sorted()
            if (studied.isEmpty()) continue
            var stage = 0
            var dueOn = studied.first().plusDays(GAPS[0])
            for (d in studied.drop(1)) {
                if (stage >= GAPS.size || d.isBefore(dueOn)) continue
                stage++
                if (stage < GAPS.size) dueOn = d.plusDays(GAPS[stage])
            }
            if (stage >= GAPS.size || today.isBefore(dueOn) || studied.last() == today) continue
            val ago = (today.toEpochDay() - studied.last().toEpochDay()).toInt()
            out.add(dueOn.toEpochDay() to Due(key.first, key.second, key.third, ago))
        }
        // the freshest ones first: an overdue pile from weeks ago must not bury yesterday's chapter
        return out.sortedByDescending { it.first }.map { it.second }
    }
}
