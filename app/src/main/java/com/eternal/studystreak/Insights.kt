package com.eternal.studystreak

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Guesses which subject a title belongs to, from plain keywords. Used for the "what you study most" insight. */
object Subjects {
    private val words: LinkedHashMap<String, List<String>> = linkedMapOf(
        "Physics" to listOf(
            "physics", "kinematics", "electrostatics", "thermodynamics", "optics", "mechanics", "magnetism",
            "waves", "modern physics", "rotational motion", "laws of motion", "gravitation", "current electricity"
        ),
        "Chemistry" to listOf(
            "chemistry", "organic", "inorganic", "physical chemistry", "mole concept", "periodic table",
            "chemical bonding", "equilibrium", "electrochemistry", "coordination compounds", "reactions"
        ),
        "Maths" to listOf(
            "maths", "math", "mathematics", "algebra", "calculus", "trigonometry", "geometry", "integration",
            "differentiation", "probability", "statistics", "matrices", "vectors", "quadratic"
        ),
        "Biology" to listOf(
            "biology", "botany", "zoology", "genetics", "cell", "human physiology", "ecology", "evolution",
            "anatomy", "photosynthesis", "neet biology"
        ),
        "Programming" to listOf(
            "programming", "coding", "javascript", "python", "kotlin", "java", "c++", "data structures",
            "algorithms", "leetcode", "web development", "android development", "react", "sql", "git"
        ),
        "History" to listOf(
            "history", "mughal", "medieval", "ancient india", "modern india", "freedom struggle", "world war"
        ),
        "Polity and Civics" to listOf(
            "polity", "constitution", "civics", "parliament", "fundamental rights", "laxmikant", "governance"
        ),
        "Geography" to listOf(
            "geography", "climatology", "monsoon", "rivers", "map", "oceanography", "geomorphology"
        ),
        "Economics" to listOf(
            "economics", "economy", "microeconomics", "macroeconomics", "budget", "gdp", "inflation", "banking"
        ),
        "Accounts and Commerce" to listOf(
            "accountancy", "accounts", "business studies", "taxation", "gst", "auditing", "cost accounting", "commerce"
        ),
        "English" to listOf(
            "english", "grammar", "vocabulary", "ielts", "toefl", "spoken english", "comprehension", "essay"
        ),
        "Hindi and Sanskrit" to listOf("hindi", "sanskrit", "vyakaran"),
        "Reasoning and Aptitude" to listOf(
            "reasoning", "aptitude", "quantitative", "puzzle", "number series", "csat", "data interpretation"
        ),
        "General Knowledge" to listOf("current affairs", "general knowledge", "gk", "general awareness", "static gk"),
        "Medicine and Health" to listOf(
            "pathology", "pharmacology", "biochemistry", "microbiology", "mbbs", "nursing", "clinical",
            "materia medica", "therapeutics", "diagnosis"
        ),
        "Acupressure" to listOf(
            "acupressure", "acupuncture", "meridian", "reflexology", "pressure points", "homeopathy", "ayurveda"
        ),
        "Engineering core" to listOf(
            "digital electronics", "operating system", "computer networks", "dbms", "control systems",
            "fluid mechanics", "signals and systems", "engineering mathematics", "theory of computation"
        )
    )

    private val normalized: Map<String, List<String>> by lazy {
        words.mapValues { (_, l) -> l.map { Classifier.norm(it) }.filter { it.isNotBlank() } }
    }

    /** Best matching subject for [text], or null when nothing matches. */
    fun of(text: String): String? {
        val padded = " ${Classifier.norm(text)} "
        var best: String? = null
        var bestScore = 0
        for ((name, list) in normalized) {
            var sc = 0
            for (w in list) if (padded.contains(" $w ")) sc += if (w.contains(' ')) 2 else 1
            if (sc > bestScore) {
                bestScore = sc
                best = name
            }
        }
        if (best != null) return best
        // fall back to the subject pack the user picked in onboarding
        val topics = Store.prefs.topics
        for (t in topics) {
            val pack = Topics.packs[t] ?: continue
            if (pack.any { padded.contains(" ${Classifier.norm(it)} ") }) return t
        }
        return null
    }
}

data class Ranked(val name: String, val min: Int)

data class Insights(
    val studyMin: Int,
    val sessions: Int,
    val breaks: Int,
    val longestMin: Int,
    val avgSessionMin: Int,
    /** Minutes per time-of-day period, in [PERIODS] order. */
    val periodMin: List<Int>,
    val bestHourLabel: String,
    val bestHourMin: Int,
    val modes: List<Ranked>,
    val channels: List<Ranked>,
    val subjects: List<Ranked>,
    val taggedMin: Int
)

val PERIODS = listOf("Night 0-4", "Dawn 4-8", "Morning 8-12", "Afternoon 12-16", "Evening 16-20", "Late 20-24")

private fun hourLabel(h: Int): String {
    fun f(x: Int): String {
        val hh = x % 24
        val ampm = if (hh < 12) "AM" else "PM"
        val h12 = if (hh % 12 == 0) 12 else hh % 12
        return "$h12 $ampm"
    }
    return "${f(h)} - ${f(h + 1)}"
}

/** Number of calendar days in each range option of the insights screen. */
val INSIGHT_DAYS = listOf(1, 7, 30)

fun computeInsights(rangeDays: Int): Insights {
    val from = LocalDate.now().minusDays((rangeDays - 1).toLong()).toString()
    val segs = Store.db.segs(from)
    val zone = ZoneId.systemDefault()

    // minutes per clock hour
    val hourSec = LongArray(24)
    for (s in segs) {
        var cur = s.start
        var guard = 0
        while (cur < s.end && guard++ < 48) {
            val z = Instant.ofEpochMilli(cur).atZone(zone)
            val nextHour = z.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
            val chunk = minOf(s.end, nextHour) - cur
            hourSec[z.hour] += chunk / 1000
            cur += chunk
        }
    }
    val period = IntArray(6)
    for (h in 0 until 24) period[h / 4] += (hourSec[h] / 60).toInt()
    var bestH = 0
    for (h in 1 until 24) if (hourSec[h] > hourSec[bestH]) bestH = h
    val bestMin = (hourSec[bestH] / 60).toInt()

    // sessions and breaks: a break is a gap of 1 minute in the same mode, or 2 minutes when the mode changes
    var sessions = 0
    var breaks = 0
    var longest = 0L
    var runStart = 0L
    var runEnd = 0L
    var runSum = 0L
    var prev: Seg? = null
    for (s in segs) {
        val p = prev
        if (p == null) {
            sessions = 1
            runStart = s.start
        } else {
            val gap = s.start - p.end
            val limit = if (p.mode == s.mode) 60_000L else 120_000L
            if (p.day != s.day || gap >= limit) {
                if (p.day == s.day) breaks++
                longest = maxOf(longest, p.end - runStart)
                runSum += p.end - runStart
                sessions++
                runStart = s.start
            }
        }
        runEnd = s.end
        prev = s
    }
    if (prev != null) {
        longest = maxOf(longest, runEnd - runStart)
        runSum += runEnd - runStart
    }

    fun rank(sel: (Seg) -> String): List<Ranked> {
        val m = HashMap<String, Long>()
        for (s in segs) {
            val k = sel(s)
            if (k.isBlank()) continue
            m[k] = (m[k] ?: 0L) + (s.end - s.start)
        }
        return m.entries.map { Ranked(it.key, (it.value / 60_000L).toInt()) }
            .filter { it.min > 0 }
            .sortedByDescending { it.min }
    }

    val subjects = rank { it.subject }
    val totalMs = segs.sumOf { it.end - it.start }
    return Insights(
        studyMin = (totalMs / 60_000L).toInt(),
        sessions = if (segs.isEmpty()) 0 else sessions,
        breaks = breaks,
        longestMin = (longest / 60_000L).toInt(),
        avgSessionMin = if (sessions == 0) 0 else (runSum / sessions / 60_000L).toInt(),
        periodMin = period.toList(),
        bestHourLabel = if (bestMin > 0) hourLabel(bestH) else "",
        bestHourMin = bestMin,
        modes = rank { it.mode },
        channels = rank { if (it.mode == "YouTube") it.channel else "" }.take(6),
        subjects = subjects.take(6),
        taggedMin = subjects.sumOf { it.min }
    )
}
