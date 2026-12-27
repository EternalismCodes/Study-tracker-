package com.eternal.studystreak

import android.content.Context

/**
 * "Pause everything" for a while; the tracker service stays up and picks up again when the time is over.
 * A pause costs 1 XP a minute, the same as a minute of study earns. Resuming early hands back the minutes
 * that were not used.
 */
object Pause {
    fun cost(minutes: Int): Int = minutes

    /** What the balance must cover: the pause, plus the price of quitting a running focus session. */
    fun needed(minutes: Int): Int = cost(minutes) + if (Focus.active()) Focus.quitCost() else 0

    fun start(c: Context, minutes: Int): Boolean {
        val length = minutes.coerceIn(1, Prefs.MAX_PAUSE_MIN)
        // a second tap on the same choice must not charge twice
        if (!Store.prefs.trackingOn || needed(length) > Xp.balance()) return false
        Focus.quit()
        Xp.penalty(cost(length))
        Store.prefs.pausePaid = cost(length)
        Store.prefs.pausedUntil = System.currentTimeMillis() + length * 60_000L
        MediaState.clear()
        Engine.live.value = Live()
        TrackerService.start(c)
        Store.bump()
        return true
    }

    fun resume(c: Context) {
        val unused = ((Store.prefs.pausedUntil - System.currentTimeMillis()) / 60_000L)
        Xp.refund(unused.coerceIn(0L, Store.prefs.pausePaid.toLong()).toInt())
        Store.prefs.pausePaid = 0
        Store.prefs.pausedUntil = 0L
        TrackerService.start(c)
        Store.bump()
    }
}
