package com.eternal.studystreak

/** Spendable XP: 1 per study minute (2 once the day's goal is met) and focus bonuses, minus what was spent. */
object Xp {
    const val PER_PAID_MIN = 2

    @Synchronized
    fun balance(): Int {
        val p = Store.prefs
        val total = Store.db.totalStudySec()
        // the wallet starts empty: time studied before it existed is level XP only
        if (p.xpBaseSec < 0L) p.xpBaseSec = total
        val earned = (total - p.xpBaseSec + p.xpBonusSec) / 60
        return (earned - p.xpSpent).toInt().coerceAtLeast(0)
    }

    fun cost(sec: Int): Int = (sec + 59) / 60 * PER_PAID_MIN

    /** Buys entertainment time, usable once the free limit is gone. */
    @Synchronized
    fun buy(sec: Int): Boolean {
        val price = cost(sec)
        if (sec <= 0 || price > balance()) return false
        val p = Store.prefs
        p.xpSpent = p.xpSpent + price
        p.passSec = p.passSec + sec
        return true
    }

    @Synchronized
    fun penalty(xp: Int) {
        val p = Store.prefs
        p.xpSpent = p.xpSpent + minOf(xp, balance())
    }
}
