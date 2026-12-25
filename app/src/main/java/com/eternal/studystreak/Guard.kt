package com.eternal.studystreak

import java.time.LocalDate

sealed class GuardAction {
    object None : GuardAction()
    data class Budget(val leftSec: Int, val label: String) : GuardAction()
    /** [offerSec] of extra time can be bought for [cost] XP (0 offerSec = nothing on sale). */
    data class Block(val reason: String, val offerSec: Int = 0, val cost: Int = 0) : GuardAction()

    /** Tell the cost before a long video: pause it, never close it. Nothing is paid up front. */
    data class Confirm(val key: String, val reason: String) : GuardAction()
}

/**
 * Distraction guard: gives non-study YouTube and non-study web pages a daily time budget.
 * Once it is used up, non-study content is blocked and only study content keeps working.
 * Needs the Accessibility Service (advanced mode) to see the screen and to show the overlay.
 */
object Guard {
    fun enabled(p: Prefs): Boolean = p.trackingOn && p.advanced && (p.guardYt || p.guardWeb)

    /** Long videos the user has already agreed to. */
    val confirmed: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private const val PACK_SEC = 300

    private fun entertainment(p: Prefs, used: Int): GuardAction {
        val limit = p.ytLimitMin * 60
        return when {
            used < limit -> GuardAction.Budget(limit - used, "Entertainment")
            p.passSec > 0 -> GuardAction.Budget(p.passSec, "Bought time")
            else -> GuardAction.Block(
                "You used your ${p.ytLimitMin} free minutes. 5 more cost ${Xp.cost(PACK_SEC)} XP.",
                PACK_SEC, Xp.cost(PACK_SEC)
            )
        }
    }

    /**
     * @param shorts the YouTube Shorts player is on screen
     * @param page (title, text) of the page on screen for browsers and the Google app
     */
    suspend fun evaluate(pkg: String, shorts: Boolean, page: Pair<String, String>?): GuardAction {
        val p = Store.prefs
        if (!enabled(p) || System.currentTimeMillis() < p.guardPausedUntil) return GuardAction.None
        if (Focus.working()) return GuardAction.None // the focus lock is in charge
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
            val used = Store.db.usage(day, "yt")
            val free = (p.ytLimitMin * 60 - used).coerceAtLeast(0) + p.passSec
            val agreed = m != null && m.title in confirmed
            val canPay = Xp.balance() >= Xp.PER_PAID_MIN
            if (m != null && m.durationSec >= 600 && !agreed && (free > 0 || canPay)) {
                val cost = Xp.cost((m.durationSec - free).coerceAtLeast(0))
                val mins = (m.durationSec + 59) / 60
                val why = if (cost == 0) "This video is $mins min long and fits in your free time, so it costs no XP."
                else "This video is $mins min long. Watching it will cost about $cost XP, taken minute by minute as you " +
                    "watch. You have ${Xp.balance()} XP."
                return GuardAction.Confirm(m.title, why)
            }
            // an agreed video keeps playing while there is XP to pay for the next minute
            if (agreed && free == 0 && canPay) return GuardAction.Budget(Xp.balance() / Xp.PER_PAID_MIN * 60, "Paid by XP")
            return entertainment(p, used)
        }

        // Instagram, Facebook, Netflix and similar: no study content there, so no classifier, just the shared budget
        if (pkg in Known.entertainment && p.guardYt && p.guardFun && pkg !in p.studyApps) {
            return entertainment(p, Store.db.usage(day, "yt"))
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
