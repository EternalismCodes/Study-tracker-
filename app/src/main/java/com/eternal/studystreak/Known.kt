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

    /** Apps that open PDFs but do plenty of other things: they count only while a PDF is visibly open. */
    val mixedViewers = setOf(
        "com.google.android.apps.docs",
        "com.google.android.apps.nbu.files",
        "com.microsoft.office.officehubrow",
        "com.mi.android.globalFileexplorer",
        "com.sec.android.app.myfiles",
        "com.google.android.gm",
        "com.whatsapp",
        "org.telegram.messenger",
        "com.dropbox.android"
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
        "com.amazon.kindle" to "Kindle",
        "com.google.android.apps.nbu.files" to "Files by Google",
        "com.microsoft.office.officehubrow" to "Microsoft 365",
        "com.infraware.polarisoffice5" to "Polaris Office",
        "com.artifex.mupdf.viewer.app" to "MuPDF",
        "com.mi.android.globalFileexplorer" to "Mi File Manager"
    )

    /** Well known study apps; shown as one-tap suggestions if installed. Unknown packages are simply never matched. */
    val presets = mapOf(
        // Indian exam and school platforms
        "xyz.penpencil.physicswala" to "Physics Wallah",
        "com.penpencil.physicswala" to "Physics Wallah",
        "com.unacademyapp" to "Unacademy",
        "com.byjus.thelearningapp" to "BYJU'S",
        "com.byjus.neetprep" to "BYJU'S Exam Prep",
        "com.gradeup.baseapp" to "BYJU'S Exam Prep (Gradeup)",
        "com.vedantu.app" to "Vedantu",
        "com.doubtnutapp" to "Doubtnut",
        "com.testbook.tbapp" to "Testbook",
        "com.adda247.app" to "Adda247",
        "com.allen.digital" to "ALLEN",
        "com.aakash.app" to "Aakash",
        "com.embibe.student" to "Embibe",
        "com.toppr.learning" to "Toppr",
        "com.oliveboard.prepare" to "Oliveboard",
        "com.diksha.mobile" to "DIKSHA",
        "in.gov.diksha.app" to "DIKSHA",
        "com.ncert.ncertbooks" to "NCERT Books",
        "in.swayam.app" to "SWAYAM",
        // global learning platforms
        "org.khanacademy.android" to "Khan Academy",
        "org.coursera.android" to "Coursera",
        "com.udemy.android" to "Udemy",
        "org.edx.mobile" to "edX",
        "com.linkedin.android.learning" to "LinkedIn Learning",
        "com.skillshare.Skillshare" to "Skillshare",
        "org.brilliant.android" to "Brilliant",
        "com.sololearn" to "Sololearn",
        "com.getmimo" to "Mimo",
        "co.datacamp.android" to "DataCamp",
        "com.ted.android" to "TED",
        // languages
        "com.duolingo" to "Duolingo",
        "com.memrise.android.memrisecompanion" to "Memrise",
        "com.babbel.mobile.android.en" to "Babbel",
        "com.busuu.android.enc" to "Busuu",
        // revision and homework
        "com.ichi2.anki" to "AnkiDroid",
        "com.quizlet.quizletandroid" to "Quizlet",
        "com.microblink.photomath" to "Photomath",
        "com.google.android.apps.classroom" to "Google Classroom",
        "com.google.socratic" to "Socratic",
        "com.chegg" to "Chegg",
        "com.wolfram.android.alpha" to "Wolfram Alpha",
        "com.geogebra.android" to "GeoGebra",
        // notes
        "notion.id" to "Notion",
        "md.obsidian" to "Obsidian"
    )

    private val eduWords = setOf(
        "academy", "learn", "learning", "learner", "tutor", "tutorial", "tutorials", "exam", "exams", "study",
        "quiz", "course", "courses", "coaching", "classes", "lectures", "lecture", "wallah", "ncert", "upsc",
        "jee", "neet", "gate", "prep", "revision", "flashcards", "school", "edu", "education", "ssc", "ielts"
    )

    /** True when an app's name reads like an education app, so it can be suggested even if it is not in [presets]. */
    fun looksEducational(label: String): Boolean =
        label.lowercase().split(Regex("[^a-z0-9]+")).any { it in eduWords }

    /** Entertainment and social apps (games excluded). Whole-app time counts against the entertainment budget. */
    val entertainment = setOf(
        "com.instagram.android", "com.instagram.lite", "com.instagram.barcelona",
        "com.facebook.katana", "com.facebook.lite", "com.snapchat.android",
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.twitter.android",
        "com.reddit.frontpage", "com.pinterest", "com.tumblr", "com.ninegag.android.app",
        "com.netflix.mediaclient", "com.amazon.avod.thirdpartyclient", "in.startv.hotstar",
        "in.startv.hotstar.dplus", "com.jio.media.ondemand", "com.sonyliv", "com.graymatrix.did",
        "com.mxtech.videoplayer.ad", "tv.twitch.android.app", "in.mohalla.sharechat",
        "in.mohalla.video", "com.eka.moj", "com.disney.disneyplus", "com.google.android.apps.youtube.kids"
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

    /** Google app / search widgets: treated like a browser (the visible search text is classified). */
    val searchApps = setOf("com.google.android.googlequicksearchbox")

    val webApps: Set<String> = browsers + searchApps

    fun isInstalled(ctx: Context, pkg: String): Boolean =
        ctx.packageManager.getLaunchIntentForPackage(pkg) != null

    fun firstRun(ctx: Context, prefs: Prefs) {
        if (prefs.initDone) return
        prefs.pdfViewers = pdfViewers.keys.filter { isInstalled(ctx, it) }.toSet()
        prefs.initDone = true
    }
}
