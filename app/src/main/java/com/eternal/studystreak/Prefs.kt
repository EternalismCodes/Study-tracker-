package com.eternal.studystreak

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

class Prefs(c: Context) {
    private val sp = c.getSharedPreferences("studystreak", Context.MODE_PRIVATE)

    private fun edit(f: SharedPreferences.Editor.() -> Unit) {
        val e = sp.edit()
        e.f()
        e.apply()
        Store.bump()
    }

    /** Master switch: when false nothing is tracked, read or shown. */
    /** NCERT class (6 to 12) used to match videos and PDFs to chapters; 0 = not set. */
    var myClass: Int
        get() = sp.getInt("myClass", 0)
        set(v) = edit { putInt("myClass", v) }

    /** End of a "pause everything", or 0. A pause never lasts more than [MAX_PAUSE_MIN] minutes. */
    var pausedUntil: Long
        get() = sp.getLong("pausedUntil", 0L)
        set(v) = edit { putLong("pausedUntil", v) }

    /** Things already asked about, with your answers (JSON). */
    var asked: String
        get() = sp.getString("asked", "{}") ?: "{}"
        set(v) = edit { putString("asked", v) }

    /** XP taken for the running pause, so an early resume can return the unused part. */
    var pausePaid: Int
        get() = sp.getInt("pausePaid", 0)
        set(v) = edit { putInt("pausePaid", v) }

    /** False only while a pause is running. A clock moved backwards cannot stretch it past the maximum. */
    val trackingOn: Boolean
        get() {
            val left = pausedUntil - System.currentTimeMillis()
            return left <= 0L || left > MAX_PAUSE_MIN * 60_000L
        }

    fun exportAll(): JSONObject {
        val o = JSONObject()
        for ((k, v) in sp.all) {
            if (k in BACKUP_SKIP) continue
            val e = JSONObject()
            when (v) {
                is Boolean -> e.put("t", "b").put("v", v)
                is Int -> e.put("t", "i").put("v", v)
                is Long -> e.put("t", "l").put("v", v)
                is Float -> e.put("t", "f").put("v", v.toDouble())
                is String -> e.put("t", "s").put("v", v)
                is Set<*> -> e.put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                else -> continue
            }
            o.put(k, e)
        }
        return o
    }

    fun importAll(o: JSONObject) {
        val e = sp.edit()
        for (k in o.keys()) {
            if (k in BACKUP_SKIP) continue
            val x = o.optJSONObject(k) ?: continue
            when (x.optString("t")) {
                "b" -> e.putBoolean(k, x.getBoolean("v"))
                "i" -> e.putInt(k, x.getInt("v"))
                "l" -> e.putLong(k, x.getLong("v"))
                "f" -> e.putFloat(k, x.getDouble("v").toFloat())
                "s" -> e.putString(k, x.getString("v"))
                "set" -> {
                    val a = x.getJSONArray("v")
                    e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet())
                }
            }
        }
        e.apply()
        Store.bump()
    }

    var initDone: Boolean
        get() = sp.getBoolean("initDone", false)
        set(v) = edit { putBoolean("initDone", v) }

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = edit { putBoolean("onboarded", v) }

    var goalMin: Int
        get() = sp.getInt("goalMin", 60)
        set(v) = edit { putInt("goalMin", v) }

    var dayFixDone: Boolean
        get() = sp.getBoolean("dayFixDone", false)
        set(v) = edit { putBoolean("dayFixDone", v) }

    // ---- loosening lock for the limits (once a day, like lowering the goal) ----

    fun useLoosen(bucket: String): Boolean {
        val today = java.time.LocalDate.now().toString()
        if (sp.getString("loosened_$bucket", "") == today) return false
        edit { putString("loosened_$bucket", today) }
        return true
    }

    fun changeYtLimit(v: Int): Boolean {
        if (v > ytLimitMin && !useLoosen("yt")) return false
        ytLimitMin = v
        return true
    }

    fun changeWebLimit(v: Int): Boolean {
        if (v > webLimitMin && !useLoosen("web")) return false
        webLimitMin = v
        return true
    }

    // ---- XP wallet ----

    var xpBaseSec: Long
        get() = sp.getLong("xpBaseSec", -1L)
        set(v) = edit { putLong("xpBaseSec", v) }
    var xpBonusSec: Int
        get() = sp.getInt("xpBonusSec", 0)
        set(v) = edit { putInt("xpBonusSec", v) }
    var xpSpent: Int
        get() = sp.getInt("xpSpent", 0)
        set(v) = edit { putInt("xpSpent", v) }
    var passSec: Int
        get() = sp.getInt("passSec", 0)
        set(v) = edit { putInt("passSec", v) }

    // ---- focus sessions ----

    var focusStart: Long
        get() = sp.getLong("focusStart", 0L)
        set(v) = edit { putLong("focusStart", v) }
    var focusPlan: String
        get() = sp.getString("focusPlan", "") ?: ""
        set(v) = edit { putString("focusPlan", v) }
    var focusPickLeft: Int
        get() = sp.getInt("focusPickLeft", 0)
        set(v) = edit { putInt("focusPickLeft", v) }
    var focusStudiedSec: Int
        get() = sp.getInt("focusStudiedSec", 0)
        set(v) = edit { putInt("focusStudiedSec", v) }
    var focusEndedAt: Long
        get() = sp.getLong("focusEndedAt", 0L)
        set(v) = edit { putLong("focusEndedAt", v) }
    var focusTried: Int
        get() = sp.getInt("focusTried", 0)
        set(v) = edit { putInt("focusTried", v) }
    var focusDone: Int
        get() = sp.getInt("focusDone", 0)
        set(v) = edit { putInt("focusDone", v) }
    var slimDone: Boolean
        get() = sp.getBoolean("slimDone", false)
        set(v) = edit { putBoolean("slimDone", v) }
    /** 0 normal session, 1 ultra on screen, 2 ultra with paper books. */
    var focusUltra: Int
        get() = sp.getInt("focusUltra", 0)
        set(v) = edit { putInt("focusUltra", v) }
    var remindOn: Boolean
        get() = sp.getBoolean("remindOn", true)
        set(v) = edit { putBoolean("remindOn", v) }
    var remindHour: Int
        get() = sp.getInt("remindHour", 21)
        set(v) = edit { putInt("remindHour", v) }
    var reviseOn: Boolean
        get() = sp.getBoolean("reviseOn", true)
        set(v) = edit { putBoolean("reviseOn", v) }
    var backupFolder: String
        get() = sp.getString("backupFolder", "") ?: ""
        set(v) = edit { putString("backupFolder", v) }
    var lastBackup: Long
        get() = sp.getLong("lastBackup", 0L)
        set(v) = edit { putLong("lastBackup", v) }
    var quizOn: Boolean
        get() = sp.getBoolean("quizOn", false)
        set(v) = edit { putBoolean("quizOn", v) }
    var quizDoneFor: Long
        get() = sp.getLong("quizDoneFor", -1L)
        set(v) = edit { putLong("quizDoneFor", v) }
    var themeMode: Int
        get() = sp.getInt("themeMode", 0)
        set(v) = edit { putInt("themeMode", v) }
    var accent: Int
        get() = sp.getInt("accent", 0)
        set(v) = edit { putInt("accent", v) }
    /** JSON lists kept for the hard-part map, the doubt button and the current XP bet. */
    var hardSpots: String
        get() = sp.getString("hardSpots", "[]") ?: "[]"
        set(v) = edit { putString("hardSpots", v) }

    var doubts: String
        get() = sp.getString("doubts", "[]") ?: "[]"
        set(v) = edit { putString("doubts", v) }

    /** How long pages usually take you, per file. */
    var dwell: String
        get() = sp.getString("dwell", "{}") ?: "{}"
        set(v) = edit { putString("dwell", v) }

    var bet: String
        get() = sp.getString("bet", "") ?: ""
        set(v) = edit { putString("bet", v) }

    var focusNotes: String
        get() = sp.getString("focusNotes", "[]") ?: "[]"
        set(v) = edit { putString("focusNotes", v) }
    var booksUpdated: Boolean
        get() = sp.getBoolean("books2026", false)
        set(v) = edit { putBoolean("books2026", v) }
    var focusBeatAt: Long
        get() = sp.getLong("focusBeatAt", 0L)
        set(v) = edit { putLong("focusBeatAt", v) }
    var focusIdleMs: Long
        get() = sp.getLong("focusIdleMs", 0L)
        set(v) = edit { putLong("focusIdleMs", v) }
    var focusCharged: Int
        get() = sp.getInt("focusCharged", 0)
        set(v) = edit { putInt("focusCharged", v) }
    var focusCamera: Boolean
        get() = sp.getBoolean("focusCamera", false)
        set(v) = edit { putBoolean("focusCamera", v) }
    /** A finished session still waiting to be celebrated. */
    var focusReward: Boolean
        get() = sp.getBoolean("focusReward", false)
        set(v) = edit { putBoolean("focusReward", v) }
    var focusRewardXp: Int
        get() = sp.getInt("focusRewardXp", 0)
        set(v) = edit { putInt("focusRewardXp", v) }
    var focusRewardMin: Int
        get() = sp.getInt("focusRewardMin", 0)
        set(v) = edit { putInt("focusRewardMin", v) }
    var focusHiddenUntil: Long
        get() = sp.getLong("focusHiddenUntil", 0L)
        set(v) = edit { putLong("focusHiddenUntil", v) }
    var focusAuto: Boolean
        get() = sp.getBoolean("focusAuto", true)
        set(v) = edit { putBoolean("focusAuto", v) }

    /** Day (ISO date) on which the goal was last lowered; lowering is allowed once per day. */
    var goalLoweredDay: String
        get() = sp.getString("goalLoweredDay", "") ?: ""
        set(v) = edit { putString("goalLoweredDay", v) }

    val canLowerGoal: Boolean
        get() = goalLoweredDay != java.time.LocalDate.now().toString()

    /** Raising is always fine. Lowering works once per day. Returns false if it was refused. */
    fun changeGoal(v: Int): Boolean {
        val cur = goalMin
        return when {
            v == cur -> true
            v > cur -> {
                goalMin = v
                true
            }
            canLowerGoal -> {
                goalLoweredDay = java.time.LocalDate.now().toString()
                goalMin = v
                true
            }
            else -> false
        }
    }

    /** Advanced mode: use the Accessibility Service (PDF / browser titles, distraction guard). */
    var advanced: Boolean
        get() = sp.getBoolean("advanced", false)
        set(v) = edit { putBoolean("advanced", v) }

    var studyApps: Set<String>
        get() = sp.getStringSet("studyApps", emptySet())!!.toSet()
        set(v) = edit { putStringSet("studyApps", v.toSet()) }

    var pdfViewers: Set<String>
        get() = sp.getStringSet("pdfViewers", emptySet())!!.toSet()
        set(v) = edit { putStringSet("pdfViewers", v.toSet()) }

    /** Subjects chosen in onboarding (keys of [Topics.packs]). */
    var topics: Set<String>
        get() = sp.getStringSet("topics", emptySet())!!.toSet()
        set(v) = edit { putStringSet("topics", v.toSet()) }

    var unknownAsStudy: Boolean
        get() = sp.getBoolean("unknownAsStudy", false)
        set(v) = edit { putBoolean("unknownAsStudy", v) }

    var countUnverifiedPdf: Boolean
        get() = sp.getBoolean("countUnverifiedPdf", true)
        set(v) = edit { putBoolean("countUnverifiedPdf", v) }

    // ---- AI ----------------------------------------------------------------

    /** 0 off, 1 rarely, 2 balanced, 3 often, 4 always (AI is the main judge). */
    var aiMode: Int
        get() = sp.getInt("aiMode", 2)
        set(v) = edit { putInt("aiMode", v) }

    var apiKey: String
        get() = sp.getString("apiKey", "") ?: ""
        set(v) = edit { putString("apiKey", v) }

    /** "anthropic" or "openai" (any OpenAI-compatible chat completions endpoint). */
    var llmProvider: String
        get() = sp.getString("llmProvider", "anthropic") ?: "anthropic"
        set(v) = edit { putString("llmProvider", v) }

    var llmBase: String
        get() = sp.getString("llmBase", "https://api.anthropic.com") ?: ""
        set(v) = edit { putString("llmBase", v) }

    var llmModel: String
        get() = sp.getString("llmModel", "claude-haiku-5-5") ?: ""
        set(v) = edit { putString("llmModel", v) }

    /** Look an unknown YouTube channel up on Wikipedia (no key needed) when the meter is undecided. */
    var webSearch: Boolean
        get() = sp.getBoolean("webSearch", true)
        set(v) = edit { putBoolean("webSearch", v) }

    // ---- PDFs --------------------------------------------------------------

    var pdfFolder: String
        get() = sp.getString("pdfFolder", "") ?: ""
        set(v) = edit { putString("pdfFolder", v) }

    // ---- Distraction guard -------------------------------------------------

    var guardYt: Boolean
        get() = sp.getBoolean("guardYt", false)
        set(v) = edit { putBoolean("guardYt", v) }

    var ytLimitMin: Int
        get() = sp.getInt("ytLimitMin", 30)
        set(v) = edit { putInt("ytLimitMin", v) }

    /** Entertainment apps (Instagram, Facebook, Netflix...) share the non-study YouTube budget. */
    var guardFun: Boolean
        get() = sp.getBoolean("guardFun", true)
        set(v) = edit { putBoolean("guardFun", v) }

    /** Highest streak badge that has been celebrated already. */
    var badgeShown: Int
        get() = sp.getInt("badgeShown", 0)
        set(v) = edit { putInt("badgeShown", v) }

    var blockShorts: Boolean
        get() = sp.getBoolean("blockShorts", false)
        set(v) = edit { putBoolean("blockShorts", v) }

    var guardWeb: Boolean
        get() = sp.getBoolean("guardWeb", false)
        set(v) = edit { putBoolean("guardWeb", v) }

    var webLimitMin: Int
        get() = sp.getInt("webLimitMin", 30)
        set(v) = edit { putInt("webLimitMin", v) }

    var guardPausedUntil: Long
        get() = sp.getLong("guardPausedUntil", 0L)
        set(v) = edit { putLong("guardPausedUntil", v) }

    // ---- Keywords ----------------------------------------------------------

    var customStudy: String
        get() = sp.getString("customStudy", "") ?: ""
        set(v) = edit { putString("customStudy", v) }

    var customOther: String
        get() = sp.getString("customOther", "") ?: ""
        set(v) = edit { putString("customOther", v) }

    companion object {
        /** Never exported: secrets and things tied to this install. */
        const val MAX_PAUSE_MIN = 120
        private val BACKUP_SKIP = setOf("apiKey", "pdfFolder", "guardPausedUntil", "trackingOn", "pausedUntil", "pausePaid", "backupFolder", "lastBackup")
    }
}
