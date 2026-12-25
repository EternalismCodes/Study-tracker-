package com.eternal.studystreak

import android.content.Context

/** "Pause everything" for a while; the tracker service stays up and picks up again when the time is over. */
object Pause {
    fun start(c: Context, minutes: Int) {
        Focus.quit()
        Store.prefs.pausedUntil = System.currentTimeMillis() + minutes.coerceIn(1, Prefs.MAX_PAUSE_MIN) * 60_000L
        MediaState.clear()
        Engine.live.value = Live()
        TrackerService.start(c)
        Store.bump()
    }

    fun resume(c: Context) {
        Store.prefs.pausedUntil = 0L
        TrackerService.start(c)
        Store.bump()
    }
}
