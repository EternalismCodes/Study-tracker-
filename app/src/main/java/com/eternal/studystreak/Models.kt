package com.eternal.studystreak

enum class Verdict { STUDY, NOT_STUDY, UNKNOWN }

/** [score] is the study meter: 0 = clearly not study, 100 = clearly study, around 50 = undecided. */
data class Result(
    val verdict: Verdict,
    val tier: String,
    val score: Int = when (verdict) {
        Verdict.STUDY -> 90
        Verdict.NOT_STUDY -> 10
        Verdict.UNKNOWN -> 50
    }
)

data class Hit(
    val kind: String,
    val pkg: String,
    val title: String,
    val result: Result,
    val channel: String = "",
    /** Exact text that was classified; used to remember the user's answer. */
    val learnText: String = title,
    /** Identity used so the same thing is never asked about twice. */
    val about: String = Ask.about(kind, title)
)

data class Live(
    val status: String = "idle",
    val label: String = "",
    val study: Boolean = false,
    val score: Int = 50,
    val tier: String = ""
)

data class LogRow(
    val id: Long,
    val kind: String,
    val pkg: String,
    val title: String,
    val study: Boolean,
    val tier: String,
    val seconds: Int,
    val score: Int
)

/** [goalMin] is the goal that applied that day, [hitMs] when it was first reached (0 = not reached). */
data class DayRow(val studySec: Int, val otherSec: Int, val goalMin: Int = 0, val hitMs: Long = 0L)

/** One continuous stretch of studying in one mode (YouTube, PDF, App, Web). */
data class Seg(
    val day: String,
    val start: Long,
    val end: Long,
    val mode: String,
    val label: String,
    val channel: String,
    val subject: String
)
