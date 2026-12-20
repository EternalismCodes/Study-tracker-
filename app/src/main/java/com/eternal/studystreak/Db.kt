package com.eternal.studystreak

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class Db(ctx: Context) : SQLiteOpenHelper(ctx, "study.db", null, 1) {

    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL(
            "CREATE TABLE daily(day TEXT PRIMARY KEY, " +
                "study_sec INTEGER NOT NULL DEFAULT 0, other_sec INTEGER NOT NULL DEFAULT 0)"
        )
        d.execSQL(
            "CREATE TABLE log(id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, " +
                "kind TEXT NOT NULL, pkg TEXT NOT NULL, title TEXT NOT NULL, verdict TEXT NOT NULL, " +
                "tier TEXT NOT NULL, seconds INTEGER NOT NULL DEFAULT 0, last_ts INTEGER NOT NULL DEFAULT 0, " +
                "UNIQUE(day, kind, title, verdict))"
        )
        d.execSQL("CREATE TABLE nb(token TEXT PRIMARY KEY, study REAL NOT NULL DEFAULT 0, other REAL NOT NULL DEFAULT 0)")
        d.execSQL("CREATE TABLE override(title TEXT PRIMARY KEY, verdict TEXT NOT NULL)")
    }

    override fun onUpgrade(d: SQLiteDatabase, o: Int, n: Int) {}

    // ---- time totals -----------------------------------------------------

    @Synchronized
    fun addSeconds(day: String, study: Int, other: Int) {
        val d = writableDatabase
        d.execSQL("INSERT OR IGNORE INTO daily(day, study_sec, other_sec) VALUES(?, 0, 0)", arrayOf<Any>(day))
        d.execSQL(
            "UPDATE daily SET study_sec = study_sec + ?, other_sec = other_sec + ? WHERE day = ?",
            arrayOf<Any>(study, other, day)
        )
    }

    @Synchronized
    fun allDaily(): Map<String, DayRow> {
        val out = HashMap<String, DayRow>()
        readableDatabase.rawQuery("SELECT day, study_sec, other_sec FROM daily", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = DayRow(c.getInt(1), c.getInt(2))
        }
        return out
    }

    // ---- activity log ----------------------------------------------------

    @Synchronized
    fun addLog(day: String, kind: String, pkg: String, title: String, verdict: String, tier: String, sec: Int) {
        val d = writableDatabase
        d.execSQL(
            "INSERT OR IGNORE INTO log(day, kind, pkg, title, verdict, tier, seconds, last_ts) VALUES(?,?,?,?,?,?,0,0)",
            arrayOf<Any>(day, kind, pkg, title, verdict, tier)
        )
        d.execSQL(
            "UPDATE log SET seconds = seconds + ?, last_ts = ?, tier = ? " +
                "WHERE day = ? AND kind = ? AND title = ? AND verdict = ?",
            arrayOf<Any>(sec, System.currentTimeMillis(), tier, day, kind, title, verdict)
        )
    }

    @Synchronized
    fun logs(day: String): List<LogRow> {
        val out = ArrayList<LogRow>()
        readableDatabase.rawQuery(
            "SELECT id, kind, pkg, title, verdict, tier, seconds FROM log WHERE day = ? ORDER BY last_ts DESC",
            arrayOf(day)
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    LogRow(
                        c.getLong(0), c.getString(1), c.getString(2), c.getString(3),
                        c.getString(4) == "STUDY", c.getString(5), c.getInt(6)
                    )
                )
            }
        }
        return out
    }

    /** User says an entry was actually (not) studying: move its time and rewrite the row. */
    @Synchronized
    fun correct(id: Long, newVerdict: String) {
        val d = writableDatabase
        var day = ""
        var kind = ""
        var pkg = ""
        var title = ""
        var verdict = ""
        var sec = 0
        var found = false
        d.rawQuery("SELECT day, kind, pkg, title, verdict, seconds FROM log WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) {
                found = true
                day = c.getString(0)
                kind = c.getString(1)
                pkg = c.getString(2)
                title = c.getString(3)
                verdict = c.getString(4)
                sec = c.getInt(5)
            }
        }
        if (!found || verdict == newVerdict) return
        d.execSQL("DELETE FROM log WHERE id = ?", arrayOf<Any>(id))
        val shift = if (newVerdict == "STUDY") sec else -sec
        addSeconds(day, shift, -shift)
        addLog(day, kind, pkg, title, newVerdict, "you", sec)
    }

    // ---- classifier state ------------------------------------------------

    @Synchronized
    fun nbLoad(): Map<String, DoubleArray> {
        val out = HashMap<String, DoubleArray>()
        readableDatabase.rawQuery("SELECT token, study, other FROM nb", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = doubleArrayOf(c.getDouble(1), c.getDouble(2))
        }
        return out
    }

    @Synchronized
    fun nbAdd(token: String, study: Double, other: Double) {
        val d = writableDatabase
        d.execSQL("INSERT OR IGNORE INTO nb(token, study, other) VALUES(?, 0, 0)", arrayOf<Any>(token))
        d.execSQL("UPDATE nb SET study = study + ?, other = other + ? WHERE token = ?", arrayOf<Any>(study, other, token))
    }

    @Synchronized
    fun setOverride(title: String, verdict: String) {
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO override(title, verdict) VALUES(?, ?)",
            arrayOf<Any>(title, verdict)
        )
    }

    @Synchronized
    fun getOverride(title: String): String? {
        readableDatabase.rawQuery("SELECT verdict FROM override WHERE title = ?", arrayOf(title)).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }
}
