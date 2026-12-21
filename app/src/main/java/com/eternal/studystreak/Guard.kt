package com.eternal.studystreak

import java.time.LocalDate

sealed class GuardAction {
    object None : GuardAction()
    data class Budget(val leftSec: Int, val label: String) : GuardAction()
    data class Block(val reason: String) : GuardAction()
}

/**
 * Distraction guard: gives non-study YouTube and non-study web pages a daily time budget.
 * Once it is used up, non-study content is blocked and only study content keeps working.
 * Needs the Accessibility Service (advanced mode) to see the screen and to show the overlay.
 */
object Guard {
    fun enabled(p: Prefs): Boolean = p.trackingOn && p.advanced && (p.guardYt || p.guardWeb)

    /**
     * @param shorts the YouTube Shorts player is on screen
     * @param page (title, text) of the page on screen for browsers and the Google app
     */
    suspend fun evaluate(pkg: String, shorts: Boolean, page: Pair<String, String>?): GuardAction {
        val p = Store.prefs
        if (!enabled(p) || System.currentTimeMillis() < p.guardPausedUntil) return GuardAction.None
        val day = LocalDate.now().toString()

        if (pkg in Known.youtube && p.guardYt) {
            var nonStudy = false
            val m = MediaState.playingVideo()
            if (m != null) {
                // a study video is never interrupted, whatever else the screen looks like
                val r = Classifier.classify("${m.title} ${m.artist}", channel = m.artist)
                if (counts(r, p)) return GuardAction.None
                nonStudy = true
            } else if (shorts) {
                nonStudy = true
            }
            if (!nonStudy) return GuardAction.None
            if (shorts && p.blockShorts) return GuardAction.Block("YouTube Shorts are blocked.")
            val limit = p.ytLimitMin * 60
            val used = Store.db.usage(day, "yt")
            return if (used >= limit) {
                GuardAction.Block("You used your ${p.ytLimitMin} min of entertainment today.")
            } else {
                GuardAction.Budget(limit - used, "Entertainment")
            }
        }

        // Instagram, Facebook, Netflix and similar: no study content there, so no classifier, just the shared budget
        if (pkg in Known.entertainment && p.guardYt && p.guardFun && pkg !in p.studyApps) {
            val limit = p.ytLimitMin * 60
            val used = Store.db.usage(day, "yt")
            return if (used >= limit) {
                GuardAction.Block("You used your ${p.ytLimitMin} min of entertainment today.")
            } else {
                GuardAction.Budget(limit - used, "Entertainment")
            }
        }

        if (pkg in Known.webApps && p.guardWeb && page != null) {
            val r = Classifier.classify(page.first + " " + page.second)
            if (r.verdict != Verdict.NOT_STUDY) return GuardAction.None
            val limit = p.webLimitMin * 60
            val used = Store.db.usage(day, "web")
            // the Google app is never blocked, so you can always search for study material
            return if (used >= limit && pkg in Known.searchApps) {
                GuardAction.None
            } else if (used >= limit) {
                GuardAction.Block("You used your ${p.webLimitMin} min of non-study browsing today.")
            } else {
                GuardAction.Budget(limit - used, "Web")
            }
        }
        return GuardAction.None
    }
}
