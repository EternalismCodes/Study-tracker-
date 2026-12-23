package com.eternal.studystreak

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import org.json.JSONArray
import org.json.JSONObject
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class Db(ctx: Context) : SQLiteOpenHelper(ctx, "study.db", null, 5) {

    private fun createPdfTable(d: SQLiteDatabase) {
        d.execSQL(
            "CREATE TABLE IF NOT EXISTS pdf(name_key TEXT PRIMARY KEY, name TEXT NOT NULL, " +
                "verdict TEXT NOT NULL, tier TEXT NOT NULL, ts INTEGER NOT NULL)"
        )
    }

    private fun createChapTable(d: SQLiteDatabase) {
        d.execSQL(
            "CREATE TABLE IF NOT EXISTS chaptag(key TEXT PRIMARY KEY, cls INTEGER NOT NULL, subject TEXT NOT NULL, " +
                "chapter TEXT NOT NULL, conf INTEGER NOT NULL, src TEXT NOT NULL, ts INTEGER NOT NULL)"
        )
    }

    private fun createSegTable(d: SQLiteDatabase) {
        d.execSQL(
            "CREATE TABLE IF NOT EXISTS seg(id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, " +
                "start_ms INTEGER NOT NULL, end_ms INTEGER NOT NULL, mode TEXT NOT NULL, " +
                "label TEXT NOT NULL, channel TEXT NOT NULL, subject TEXT NOT NULL)"
        )
        d.execSQL("CREATE INDEX IF NOT EXISTS seg_day ON seg(day)")
    }

    private fun createExtraTables(d: SQLiteDatabase) {
        d.execSQL(
            "CREATE TABLE IF NOT EXISTS usage(day TEXT NOT NULL, bucket TEXT NOT NULL, " +
                "sec INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(day, bucket))"
        )
        d.execSQL(
            "CREATE TABLE IF NOT EXISTS chan(name_key TEXT PRIMARY KEY, score INTEGER NOT NULL, ts INTEGER NOT NULL)"
        )
    }

    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL(
            "CREATE TABLE daily(day TEXT PRIMARY KEY, " +
                "study_sec INTEGER NOT NULL DEFAULT 0, other_sec INTEGER NOT NULL DEFAULT 0, " +
                "goal_min INTEGER NOT NULL DEFAULT 0, hit_ms INTEGER NOT NULL DEFAULT 0)"
        )
        d.execSQL(
            "CREATE TABLE log(id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, " +
                "kind TEXT NOT NULL, pkg TEXT NOT NULL, title TEXT NOT NULL, verdict TEXT NOT NULL, " +
                "tier TEXT NOT NULL, seconds INTEGER NOT NULL DEFAULT 0, last_ts INTEGER NOT NULL DEFAULT 0, " +
                "score INTEGER NOT NULL DEFAULT 50, " +
                "UNIQUE(day, kind, title, verdict))"
        )
        d.execSQL("CREATE TABLE nb(token TEXT PRIMARY KEY, study REAL NOT NULL DEFAULT 0, other REAL NOT NULL DEFAULT 0)")
        d.execSQL("CREATE TABLE override(title TEXT PRIMARY KEY, verdict TEXT NOT NULL)")
        createPdfTable(d)
        createExtraTables(d)
        createSegTable(d)
        createChapTable(d)
    }

    override fun onUpgrade(d: SQLiteDatabase, o: Int, n: Int) {
        if (o < 2) createPdfTable(d)
        if (o < 3) {
            try {
                d.execSQL("ALTER TABLE log ADD COLUMN score INTEGER NOT NULL DEFAULT 50")
            } catch (e: Exception) {
                // column already there
            }
            createExtraTables(d)
        }
        if (o < 4) {
            for (sql in listOf(
                "ALTER TABLE daily ADD COLUMN goal_min INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE daily ADD COLUMN hit_ms INTEGER NOT NULL DEFAULT 0"
            )) {
                try {
                    d.execSQL(sql)
                } catch (e: Exception) {
                    // column already there
                }
            }
            createSegTable(d)
        }
        if (o < 5) createChapTable(d)
    }

    // ---- chapter tags --------------------------------------------------------

    @Synchronized
    fun chapAll(): List<Pair<String, ChapTag>> {
        val out = ArrayList<Pair<String, ChapTag>>()
        readableDatabase.rawQuery("SELECT key, cls, subject, chapter, conf, src FROM chaptag", null).use { c ->
            while (c.moveToNext()) {
                out.add(c.getString(0) to ChapTag(c.getInt(1), c.getString(2), c.getString(3), c.getInt(4), c.getString(5)))
            }
        }
        return out
    }

    @Synchronized
    fun chapPut(key: String, t: ChapTag) {
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO chaptag(key, cls, subject, chapter, conf, src, ts) VALUES(?,?,?,?,?,?,?)",
            arrayOf<Any>(key, t.cls, t.subject, t.chapter, t.conf, t.src, System.currentTimeMillis())
        )
    }

    @Synchronized
    fun chapClear() {
        writableDatabase.execSQL("DELETE FROM chaptag")
    }

    // ---- backup ------------------------------------------------------------

    @Synchronized
    fun dump(): JSONObject {
        val out = JSONObject()
        for (t in BACKUP_TABLES) {
            val arr = JSONArray()
            readableDatabase.rawQuery("SELECT * FROM $t", null).use { c ->
                val names = c.columnNames
                while (c.moveToNext()) {
                    val row = JSONObject()
                    for (i in names.indices) {
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_INTEGER -> row.put(names[i], c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> row.put(names[i], c.getDouble(i))
                            Cursor.FIELD_TYPE_STRING -> row.put(names[i], c.getString(i))
                            else -> {}
                        }
                    }
                    arr.put(row)
                }
            }
            out.put(t, arr)
        }
        return out
    }

    /** Replaces the data in every backup table with the given dump (all or nothing). */
    @Synchronized
    fun restore(j: JSONObject) {
        val d = writableDatabase
        d.beginTransaction()
        try {
            for (t in BACKUP_TABLES) {
                val arr = j.optJSONArray(t) ?: continue
                d.execSQL("DELETE FROM $t")
                for (i in 0 until arr.length()) {
                    val row = arr.getJSONObject(i)
                    val cv = ContentValues()
                    for (k in row.keys()) {
                        when (val v = row.get(k)) {
                            is Int -> cv.put(k, v.toLong())
                            is Long -> cv.put(k, v)
                            is Double -> cv.put(k, v)
                            is String -> cv.put(k, v)
                            else -> {}
                        }
                    }
                    d.insertWithOnConflict(t, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    // ---- time totals -----------------------------------------------------

    @Synchronized
    fun addSeconds(day: String, study: Int, other: Int, goalMin: Int) {
        val d = writableDatabase
        d.execSQL("INSERT OR IGNORE INTO daily(day, study_sec, other_sec) VALUES(?, 0, 0)", arrayOf<Any>(day))
        d.execSQL(
            "UPDATE daily SET study_sec = study_sec + ?, other_sec = other_sec + ? WHERE day = ?",
            arrayOf<Any>(study, other, day)
        )
        refreshHit(day, goalMin)
    }

    /** Records when the day's goal was first reached (and forgets it if the goal is no longer reached). */
    private fun refreshHit(day: String, goalMin: Int) {
        val d = writableDatabase
        var sec = 0
        var hit = 0L
        d.rawQuery("SELECT study_sec, hit_ms FROM daily WHERE day = ?", arrayOf(day)).use { c ->
            if (c.moveToFirst()) {
                sec = c.getInt(0)
                hit = c.getLong(1)
            }
        }
        val reached = sec >= maxOf(goalMin, 1) * 60
        val newHit = when {
            reached && hit == 0L -> System.currentTimeMillis()
            !reached -> 0L
            else -> hit
        }
        d.execSQL(
            "UPDATE daily SET goal_min = ?, hit_ms = ? WHERE day = ?",
            arrayOf<Any>(goalMin, newHit, day)
        )
    }

    @Synchronized
    fun allDaily(): Map<String, DayRow> {
        val out = HashMap<String, DayRow>()
        readableDatabase.rawQuery("SELECT day, study_sec, other_sec, goal_min, hit_ms FROM daily", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = DayRow(c.getInt(1), c.getInt(2), c.getInt(3), c.getLong(4))
        }
        return out
    }

    // ---- study segments (for insights) ------------------------------------

    /** One-time repair: moves time that build 10 filed under a shifted day back to its calendar day. */
    @Synchronized
    fun repairDayKeys(goalMin: Int) {
        val d = writableDatabase
        val zone = java.time.ZoneId.systemDefault()
        val moves = ArrayList<Triple<Long, String, String>>()
        d.rawQuery("SELECT id, day, start_ms, end_ms FROM seg", null).use { c ->
            while (c.moveToNext()) {
                val cal = java.time.Instant.ofEpochMilli(c.getLong(2)).atZone(zone).toLocalDate().toString()
                if (cal != c.getString(1)) {
                    val sec = ((c.getLong(3) - c.getLong(2)) / 1000L).coerceAtLeast(0)
                    moves.add(Triple(sec, c.getString(1), cal))
                    d.execSQL("UPDATE seg SET day = ? WHERE id = ?", arrayOf<Any>(cal, c.getLong(0)))
                }
            }
        }
        val touched = HashSet<String>()
        for ((sec, from, to) in moves) {
            d.execSQL("INSERT OR IGNORE INTO daily(day, study_sec, other_sec) VALUES(?, 0, 0)", arrayOf<Any>(to))
            d.execSQL("UPDATE daily SET study_sec = MAX(study_sec - ?, 0) WHERE day = ?", arrayOf<Any>(sec, from))
            d.execSQL("UPDATE daily SET study_sec = study_sec + ? WHERE day = ?", arrayOf<Any>(sec, to))
            touched.add(from); touched.add(to)
        }
        for (day in touched) refreshHit(day, goalMin)
    }

    @Synchronized
    fun totalStudySec(): Long = readableDatabase.rawQuery("SELECT IFNULL(SUM(study_sec), 0) FROM daily", null).use {
        if (it.moveToFirst()) it.getLong(0) else 0L
    }

    /** Earliest recorded study start, or null when nothing is recorded. */
    @Synchronized
    fun firstStudyMs(): Long? = readableDatabase.rawQuery("SELECT MIN(start_ms) FROM seg", null).use {
        if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
    }

    /** Extends the running segment, or starts a new one when mode/label changed or there was a gap. */
    @Synchronized
    fun segTouch(day: String, now: Long, secs: Int, mode: String, label: String, channel: String, subject: String) {
        val d = writableDatabase
        var id = -1L
        d.rawQuery("SELECT id, end_ms, mode, label FROM seg ORDER BY id DESC LIMIT 1", null).use { c ->
            if (c.moveToFirst() && c.getString(2) == mode && c.getString(3) == label && now - c.getLong(1) <= 45_000L) {
                id = c.getLong(0)
            }
        }
        if (id >= 0) {
            d.execSQL("UPDATE seg SET end_ms = ? WHERE id = ?", arrayOf<Any>(now, id))
        } else {
            d.execSQL(
                "INSERT INTO seg(day, start_ms, end_ms, mode, label, channel, subject) VALUES(?,?,?,?,?,?,?)",
                arrayOf<Any>(day, now - secs * 1000L, now, mode, label, channel, subject)
            )
            val old = java.time.LocalDate.parse(day).minusDays(120).toString()
            d.execSQL("DELETE FROM seg WHERE day < ?", arrayOf<Any>(old))
        }
    }

    @Synchronized
    fun segs(fromDay: String): List<Seg> {
        val out = ArrayList<Seg>()
        readableDatabase.rawQuery(
            "SELECT day, start_ms, end_ms, mode, label, channel, subject FROM seg WHERE day >= ? ORDER BY start_ms",
            arrayOf(fromDay)
        ).use { c ->
            while (c.moveToNext()) {
                out.add(Seg(c.getString(0), c.getLong(1), c.getLong(2), c.getString(3), c.getString(4), c.getString(5), c.getString(6)))
            }
        }
        return out
    }

    // ---- distraction budgets (bucket: "yt" or "web") --------------------

    @Synchronized
    fun addUsage(day: String, bucket: String, sec: Int) {
        val d = writableDatabase
        d.execSQL("INSERT OR IGNORE INTO usage(day, bucket, sec) VALUES(?, ?, 0)", arrayOf<Any>(day, bucket))
        d.execSQL("UPDATE usage SET sec = sec + ? WHERE day = ? AND bucket = ?", arrayOf<Any>(sec, day, bucket))
    }

    @Synchronized
    fun usage(day: String, bucket: String): Int {
        readableDatabase.rawQuery("SELECT sec FROM usage WHERE day = ? AND bucket = ?", arrayOf(day, bucket)).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    // ---- activity log ----------------------------------------------------

    @Synchronized
    fun addLog(
        day: String, kind: String, pkg: String, title: String,
        verdict: String, tier: String, sec: Int, score: Int
    ) {
        val d = writableDatabase
        d.execSQL(
            "INSERT OR IGNORE INTO log(day, kind, pkg, title, verdict, tier, seconds, last_ts, score) " +
                "VALUES(?,?,?,?,?,?,0,0,?)",
            arrayOf<Any>(day, kind, pkg, title, verdict, tier, score)
        )
        d.execSQL(
            "UPDATE log SET seconds = seconds + ?, last_ts = ?, tier = ?, score = ? " +
                "WHERE day = ? AND kind = ? AND title = ? AND verdict = ?",
            arrayOf<Any>(sec, System.currentTimeMillis(), tier, score, day, kind, title, verdict)
        )
    }

    @Synchronized
    fun logs(day: String): List<LogRow> {
        val out = ArrayList<LogRow>()
        readableDatabase.rawQuery(
            "SELECT id, kind, pkg, title, verdict, tier, seconds, score FROM log WHERE day = ? ORDER BY last_ts DESC",
            arrayOf(day)
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    LogRow(
                        c.getLong(0), c.getString(1), c.getString(2), c.getString(3),
                        c.getString(4) == "STUDY", c.getString(5), c.getInt(6), c.getInt(7)
                    )
                )
            }
        }
        return out
    }

    /** Removes entries and takes their time out of the day. Used-up entertainment time stays used. */
    @Synchronized
    fun deleteLogs(ids: Collection<Long>, goalMin: Int) {
        val d = writableDatabase
        val days = HashSet<String>()
        for (id in ids) {
            d.rawQuery("SELECT day, kind, title, verdict, seconds FROM log WHERE id = ?", arrayOf(id.toString())).use { c ->
                if (c.moveToFirst()) {
                    val day = c.getString(0)
                    val column = if (c.getString(3) == "STUDY") "study_sec" else "other_sec"
                    d.execSQL("UPDATE daily SET $column = MAX($column - ?, 0) WHERE day = ?", arrayOf<Any>(c.getInt(4), day))
                    if (column == "study_sec") {
                        d.execSQL(
                            "DELETE FROM seg WHERE day = ? AND mode = ? AND label = ?",
                            arrayOf<Any>(day, c.getString(1), c.getString(2))
                        )
                    }
                    days.add(day)
                }
            }
            d.execSQL("DELETE FROM log WHERE id = ?", arrayOf<Any>(id))
        }
        for (day in days) refreshHit(day, goalMin)
    }

    /** User says an entry was actually (not) studying: move its time and rewrite the row. */
    @Synchronized
    fun correct(id: Long, newVerdict: String, goalMin: Int) {
        val d = writableDatabase
        var day = ""
        var kind = ""
        var pkg = ""
        var title = ""
        var verdict = ""
        var sec = 0
        var lastTs = 0L
        var found = false
        d.rawQuery("SELECT day, kind, pkg, title, verdict, seconds, last_ts FROM log WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) {
                found = true
                day = c.getString(0)
                kind = c.getString(1)
                pkg = c.getString(2)
                title = c.getString(3)
                verdict = c.getString(4)
                sec = c.getInt(5)
                lastTs = c.getLong(6)
            }
        }
        if (!found || verdict == newVerdict) return
        d.execSQL("DELETE FROM log WHERE id = ?", arrayOf<Any>(id))
        val shift = if (newVerdict == "STUDY") sec else -sec
        addSeconds(day, shift, -shift, goalMin)
        // keep the insights in step with the correction
        if (newVerdict == "STUDY") {
            val end = if (lastTs > 0) lastTs else System.currentTimeMillis()
            d.execSQL(
                "INSERT INTO seg(day, start_ms, end_ms, mode, label, channel, subject) VALUES(?,?,?,?,?,?,?)",
                arrayOf<Any>(day, end - sec * 1000L, end, kind, title, "", Subjects.of(title) ?: "")
            )
        } else {
            d.execSQL("DELETE FROM seg WHERE day = ? AND mode = ? AND label = ?", arrayOf<Any>(day, kind, title))
        }
        addLog(day, kind, pkg, title, newVerdict, "you", sec, if (newVerdict == "STUDY") 97 else 3)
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

    // ---- channel look-ups (web search cache) -----------------------------

    /** (score, timestamp); score -1 means "looked it up, found nothing". */
    @Synchronized
    fun chanGet(key: String): Pair<Int, Long>? {
        readableDatabase.rawQuery("SELECT score, ts FROM chan WHERE name_key = ?", arrayOf(key)).use { c ->
            return if (c.moveToFirst()) c.getInt(0) to c.getLong(1) else null
        }
    }

    @Synchronized
    fun chanPut(key: String, score: Int) {
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO chan(name_key, score, ts) VALUES(?,?,?)",
            arrayOf<Any>(key, score, System.currentTimeMillis())
        )
    }

    // ---- PDF index (what each PDF's content looked like) -----------------

    @Synchronized
    fun pdfPut(nameKey: String, name: String, verdict: String, tier: String) {
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO pdf(name_key, name, verdict, tier, ts) VALUES(?,?,?,?,?)",
            arrayOf<Any>(nameKey, name, verdict, tier, System.currentTimeMillis())
        )
    }

    /** Exact match first, then an indexed name contained in the given (longer) title. Returns (verdict, tier). */
    @Synchronized
    fun pdfFind(nameKey: String): Pair<String, String>? {
        readableDatabase.rawQuery("SELECT verdict, tier FROM pdf WHERE name_key = ?", arrayOf(nameKey)).use { c ->
            if (c.moveToFirst()) return c.getString(0) to c.getString(1)
        }
        readableDatabase.rawQuery(
            "SELECT verdict, tier FROM pdf WHERE length(name_key) >= 6 AND ? LIKE '%' || name_key || '%' LIMIT 1",
            arrayOf(nameKey)
        ).use { c ->
            if (c.moveToFirst()) return c.getString(0) to c.getString(1)
        }
        return null
    }

    @Synchronized
    fun pdfHas(nameKey: String): Boolean {
        readableDatabase.rawQuery("SELECT 1 FROM pdf WHERE name_key = ?", arrayOf(nameKey)).use { c ->
            return c.moveToFirst()
        }
    }

    @Synchronized
    fun pdfCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM pdf", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    companion object {
        private val BACKUP_TABLES = listOf("daily", "log", "nb", "override", "pdf", "usage", "chan", "seg", "chaptag")
    }
}
