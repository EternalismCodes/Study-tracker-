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

    var goalMin: Int
        get() = sp.getInt("goalMin", 60)
        set(v) = edit { putInt("goalMin", v) }

    /** Advanced mode: use the Accessibility Service to read PDF / browser titles. */
    var advanced: Boolean
        get() = sp.getBoolean("advanced", false)
        set(v) = edit { putBoolean("advanced", v) }

    var studyApps: Set<String>
        get() = sp.getStringSet("studyApps", emptySet())!!.toSet()
        set(v) = edit { putStringSet("studyApps", v.toSet()) }

    var pdfViewers: Set<String>
        get() = sp.getStringSet("pdfViewers", emptySet())!!.toSet()
        set(v) = edit { putStringSet("pdfViewers", v.toSet()) }

    /** If the classifier cannot decide, count the time as study? */
    var unknownAsStudy: Boolean
        get() = sp.getBoolean("unknownAsStudy", false)
        set(v) = edit { putBoolean("unknownAsStudy", v) }

    /** Basic mode cannot see which PDF is open. Count PDF viewer time as study anyway? */
    var countUnverifiedPdf: Boolean
        get() = sp.getBoolean("countUnverifiedPdf", true)
        set(v) = edit { putBoolean("countUnverifiedPdf", v) }

    var useLlm: Boolean
        get() = sp.getBoolean("useLlm", false)
        set(v) = edit { putBoolean("useLlm", v) }

    var apiKey: String
        get() = sp.getString("apiKey", "") ?: ""
        set(v) = edit { putString("apiKey", v) }

    var customStudy: String
        get() = sp.getString("customStudy", "") ?: ""
        set(v) = edit { putString("customStudy", v) }

    var customOther: String
        get() = sp.getString("customOther", "") ?: ""
        set(v) = edit { putString("customOther", v) }
}
