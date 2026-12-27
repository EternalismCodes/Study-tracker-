package com.eternal.studystreak

import java.time.LocalDate

/** A chapter as a patch of land. [health] 1 is high and dry, 0 is fully under water. */
data class Land(
    val cls: Int, val subject: String, val chapter: String,
    val health: Float, val daysAgo: Int, val dueIn: Int
) {
    val sinking: Boolean get() = health < 1f
}

/**
 * Each chapter you studied raises a tile. It stays dry for as long as spaced revision says you still
 * remember it (1, 7, 30, then 60 days, growing with every revision) and then slowly goes under.
 */
object IslandData {
    private val GAPS = intArrayOf(1, 7, 30, 60)
    const val MAX_TILES = 36

    fun lands(today: LocalDate = LocalDate.now()): List<Land> {
        val days = LinkedHashMap<Triple<Int, String, String>, HashMap<String, Long>>()
        for (s in Store.db.segs(today.minusDays(120).toString())) {
            val t = Chapters.find(s.label)?.takeIf { it.matched } ?: continue
            val m = days.getOrPut(Triple(t.cls, t.subject, t.chapter)) { HashMap() }
            m[s.day] = (m[s.day] ?: 0L) + (s.end - s.start)
        }
        val out = ArrayList<Pair<LocalDate, Land>>()
        for ((key, perDay) in days) {
            // a two minute glance does not raise land
            val studied = perDay.filterValues { it >= 120_000L }.keys.map { LocalDate.parse(it) }.sorted()
            if (studied.isEmpty()) continue
            var stage = 0
            var last = studied.first()
            for (d in studied.drop(1)) {
                // only a visit after a real gap counts as a revision that strengthens memory
                if (stage < GAPS.lastIndex && !d.isBefore(last.plusDays(GAPS[stage].toLong()))) stage++
                last = d
            }
            val gap = GAPS[stage]
            val age = (today.toEpochDay() - last.toEpochDay()).toInt()
            val health = if (age <= gap) 1f else (1f - (age - gap) / (gap + 6f)).coerceIn(0f, 1f)
            out.add(studied.first() to Land(key.first, key.second, key.third, health, age, gap - age))
        }
        // oldest first, so a chapter keeps its place on the island
        return out.sortedBy { it.second.daysAgo }.take(MAX_TILES).sortedBy { it.first }.map { it.second }
    }
}
