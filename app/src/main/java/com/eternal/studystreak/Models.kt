package com.eternal.studystreak

enum class Verdict { STUDY, NOT_STUDY, UNKNOWN }

data class Result(val verdict: Verdict, val tier: String)

data class Hit(val kind: String, val pkg: String, val title: String, val result: Result)

data class Live(val status: String = "idle", val label: String = "", val study: Boolean = false)

data class LogRow(
    val id: Long,
    val kind: String,
    val pkg: String,
    val title: String,
    val study: Boolean,
    val tier: String,
    val seconds: Int
)

data class DayRow(val studySec: Int, val otherSec: Int)
