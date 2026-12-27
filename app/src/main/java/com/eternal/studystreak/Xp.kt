package com.eternal.studystreak

/** XP: 1 per study minute ever (2 once the day's goal is met) and focus bonuses, minus what was spent. */
object Xp {
    const val PER_PAID_MIN = 2

    @Synchronized
    fun balance(): Int {
        val p = Store.prefs
        val earned = (Store.db.totalStudySec() + p.xpBonusSec) / 60
        return (earned - p.xpSpent).toInt().coerceAtLeast(0)
    }

    /** Free entertainment seconds left today; nothing is for sale while there are any. */
    fun freeLeftSec(): Int {
        val p = Store.prefs
        if (!p.guardYt || !p.advanced) return Int.MAX_VALUE
        val used = Store.db.usage(java.time.LocalDate.now().toString(), "yt")
        return (p.ytLimitMin * 60 - used).coerceAtLeast(0)
    }

    fun cost(sec: Int): Int = (sec + 59) / 60 * PER_PAID_MIN

    private val paid = HashSet<String>()

    /**
     * Buys entertainment time, usable once the free limit is gone. [key] names one offer on screen, so a
     * double tap on the same button is charged once.
     */
    @Synchronized
    fun buy(sec: Int, key: String? = null): Boolean {
        if (key != null && key in paid) return true
        val price = cost(sec)
        if (sec <= 0 || price > balance()) return false
        val p = Store.prefs
        p.xpSpent = p.xpSpent + price
        p.passSec = p.passSec + sec
        if (key != null) paid.add(key)
        return true
    }

    @Synchronized
    fun refund(xp: Int) {
        val p = Store.prefs
        p.xpSpent = (p.xpSpent - xp).coerceAtLeast(0)
    }

    @Synchronized
    fun penalty(xp: Int) {
        val p = Store.prefs
        p.xpSpent = p.xpSpent + minOf(xp, balance())
    }
}
