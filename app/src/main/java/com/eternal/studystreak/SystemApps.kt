package com.eternal.studystreak

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri

/**
 * Which of the phone's own apps a focus session leaves alone: the "Open with" sheet, file pickers, file
 * managers and other everyday system tools. Browsers, app stores, games, video and social apps are not included.
 */
class SystemApps(private val c: Context) {
    private val pm get() = c.packageManager

    private fun handlers(i: Intent): Set<String> = try {
        pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName }.toSet()
    } catch (e: Exception) {
        emptySet()
    }

    private val openPdf = Intent(Intent.ACTION_VIEW)
        .setDataAndType(Uri.parse("content://com.eternal.studystreak/x.pdf"), "application/pdf")

    /** Sheets that appear on the way to a file: they close by themselves, so the clock simply waits. */
    val pickers: Set<String> by lazy {
        val s = hashSetOf(
            "android", "com.android.intentresolver", "com.google.android.intentresolver",
            "com.android.documentsui", "com.google.android.documentsui",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller"
        )
        listOf(openPdf, Intent.createChooser(openPdf, null)).forEach { i ->
            val name = try {
                pm.resolveActivity(i, 0)?.activityInfo
            } catch (e: Exception) {
                null
            }
            // only a resolver screen, never a viewer that happens to be the default
            if (name != null && (name.name.contains("Resolver") || name.name.contains("Chooser"))) s.add(name.packageName)
        }
        s
    }

    private val browsers: Set<String> by lazy {
        Known.webApps + handlers(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE))
    }

    private fun distracting(pkg: String) =
        pkg in Known.entertainment || pkg in browsers || pkg == "com.android.vending" ||
            listOf("video", "browser", "game", "appstore", "market", "store").any { pkg.lowercase().contains(it) }

    /** Apps that can open a PDF. */
    val pdfApps: Set<String> by lazy { handlers(openPdf).filterNot { distracting(it) }.toSet() }

    private val known = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    fun harmless(pkg: String): Boolean = known.getOrPut(pkg) {
        if (distracting(pkg)) return@getOrPut false
        val info = try {
            pm.getApplicationInfo(pkg, 0)
        } catch (e: Exception) {
            return@getOrPut false
        }
        val system = info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        @Suppress("DEPRECATION")
        val game = info.flags and ApplicationInfo.FLAG_IS_GAME != 0
        val fun_ = info.category in setOf(
            ApplicationInfo.CATEGORY_GAME, ApplicationInfo.CATEGORY_VIDEO,
            ApplicationInfo.CATEGORY_SOCIAL, ApplicationInfo.CATEGORY_NEWS
        )
        system && !game && !fun_
    }
}
