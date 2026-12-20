package com.eternal.studystreak

import android.content.Context

object Known {
    /** Video apps whose media session title/channel we classify. */
    val youtube = setOf(
        "com.google.android.youtube",
        "app.revanced.android.youtube",
        "com.vanced.android.youtube",
        "org.schabi.newpipe"
    )

    val pdfViewers = mapOf(
        "com.adobe.reader" to "Adobe Acrobat",
        "com.google.android.apps.pdfviewer" to "Google PDF Viewer",
        "com.xodo.pdf.reader" to "Xodo",
        "cn.wps.moffice_eng" to "WPS Office",
        "com.foxit.mobile.pdf.lite" to "Foxit PDF",
        "org.readera" to "ReadEra",
        "com.flyersoft.moonreaderp" to "Moon+ Reader Pro",
        "com.flyersoft.moonreader" to "Moon+ Reader",
        "com.google.android.apps.books" to "Google Play Books",
        "com.amazon.kindle" to "Kindle"
    )

    /** Well known study apps; shown as one-tap suggestions if installed. */
    val presets = mapOf(
        "com.duolingo" to "Duolingo",
        "org.khanacademy.android" to "Khan Academy",
        "com.ichi2.anki" to "AnkiDroid",
        "com.penpencil.physicswala" to "Physics Wallah",
        "com.unacademyapp" to "Unacademy",
        "com.byjus.thelearningapp" to "BYJU'S",
        "com.vedantu.app" to "Vedantu",
        "com.doubtnutapp" to "Doubtnut",
        "com.testbook.tbapp" to "Testbook",
        "org.coursera.android" to "Coursera",
        "com.udemy.android" to "Udemy",
        "com.quizlet.quizletandroid" to "Quizlet",
        "com.microblink.photomath" to "Photomath",
        "com.google.android.apps.classroom" to "Google Classroom",
        "notion.id" to "Notion",
        "md.obsidian" to "Obsidian"
    )

    val browsers = setOf(
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.brave.browser",
        "com.microsoft.emmx",
        "com.sec.android.app.sbrowser",
        "com.opera.browser",
        "com.duckduckgo.mobile.android",
        "com.kiwibrowser.browser",
        "com.vivaldi.browser"
    )

    fun isInstalled(ctx: Context, pkg: String): Boolean =
        ctx.packageManager.getLaunchIntentForPackage(pkg) != null

    fun firstRun(ctx: Context, prefs: Prefs) {
        if (prefs.initDone) return
        prefs.pdfViewers = pdfViewers.keys.filter { isInstalled(ctx, it) }.toSet()
        prefs.initDone = true
    }
}
