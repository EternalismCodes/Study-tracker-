package com.eternal.studystreak

import android.content.Context
import android.content.SharedPreferences

class Prefs(c: Context) {
    private val sp = c.getSharedPreferences("studystreak", Context.MODE_PRIVATE)

    private fun edit(f: SharedPreferences.Editor.() -> Unit) {
        val e = sp.edit()
        e.f()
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
}
