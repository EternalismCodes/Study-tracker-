package com.eternal.studystreak

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A stretch of a lecture you went back to, with what was on screen there and a summary of it. */
data class HardSpot(
    val id: Long, val title: String, val channel: String, val from: Int, val to: Int,
    val replays: Int, val screen: String, val summary: String, val last: Long
)

/** Something you were stuck on: the spot, what was on screen, and the worked answer. */
data class Doubt(
    val id: Long, val title: String, val where: String, val screen: String,
    val question: String, val answer: String, val state: String, val image: String
)

/** Hard parts and doubts, kept on the phone. */
object Revisit {
    private const val MAX = 60

    fun spots(): List<HardSpot> = read(Store.prefs.hardSpots) {
        HardSpot(
            it.getLong("id"), it.getString("title"), it.optString("channel"), it.getInt("from"), it.getInt("to"),
            it.optInt("replays", 1), it.optString("screen"), it.optString("summary"), it.optLong("last")
        )
    }.sortedByDescending { it.last }

    fun doubts(): List<Doubt> = read(Store.prefs.doubts) {
        Doubt(
            it.getLong("id"), it.getString("title"), it.optString("where"), it.optString("screen"),
            it.optString("question"), it.optString("answer"), it.optString("state"), it.optString("image")
        )
    }.sortedByDescending { it.id }

    private fun <T> read(json: String, make: (JSONObject) -> T): List<T> = try {
        val a = JSONArray(json)
        (0 until a.length()).map { make(a.getJSONObject(it)) }
    } catch (e: Exception) {
        emptyList()
    }

    /** Merges a new rewind into the spot it overlaps, or starts a new one. Returns the stored spot. */
    @Synchronized
    fun addSpot(title: String, channel: String, from: Int, to: Int, replays: Int, screen: String): HardSpot {
        val all = spots().toMutableList()
        val old = all.firstOrNull { it.title == title && from <= it.to + 15 && to >= it.from - 15 }
        val now = System.currentTimeMillis()
        val merged = if (old == null) {
            HardSpot(now, title, channel, from, to, replays, screen.take(3000), "", now)
        } else {
            all.remove(old)
            val lines = (old.screen.lines() + screen.lines()).filter { it.isNotBlank() }.distinct()
            old.copy(
                from = minOf(from, old.from), to = maxOf(to, old.to), replays = old.replays + replays,
                screen = lines.joinToString("\n").take(3000), last = now
            )
        }
        all.add(0, merged)
        saveSpots(all.take(MAX))
        return merged
    }

    @Synchronized
    fun setSummary(id: Long, summary: String) = saveSpots(spots().map { if (it.id == id) it.copy(summary = summary) else it })

    @Synchronized
    fun removeSpot(id: Long) = saveSpots(spots().filter { it.id != id })

    private fun saveSpots(list: List<HardSpot>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("id", it.id).put("title", it.title).put("channel", it.channel).put("from", it.from)
                    .put("to", it.to).put("replays", it.replays).put("screen", it.screen).put("summary", it.summary)
                    .put("last", it.last)
            )
        }
        Store.prefs.hardSpots = a.toString()
        Store.bump()
    }

    @Synchronized
    fun putDoubt(d: Doubt) {
        val all = doubts().filter { it.id != d.id }.toMutableList()
        all.add(0, d)
        val sorted = all.sortedByDescending { it.id }
        sorted.drop(MAX).forEach { if (it.image.isNotBlank()) File(it.image).delete() }
        saveDoubts(sorted.take(MAX))
    }

    @Synchronized
    fun removeDoubt(id: Long) {
        doubts().firstOrNull { it.id == id }?.let { if (it.image.isNotBlank()) File(it.image).delete() }
        saveDoubts(doubts().filter { it.id != id })
    }

    private fun saveDoubts(list: List<Doubt>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("id", it.id).put("title", it.title).put("where", it.where).put("screen", it.screen)
                    .put("question", it.question).put("answer", it.answer).put("state", it.state).put("image", it.image)
            )
        }
        Store.prefs.doubts = a.toString()
        Store.bump()
    }

    fun clock(sec: Int): String =
        if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60)

    /** Asks the AI about a doubt, works out its arithmetic here, and saves the result. */
    suspend fun solve(d: Doubt): Doubt {
        putDoubt(d.copy(state = "solving", answer = ""))
        val done = if (!Ai.ready()) {
            d.copy(state = "failed", answer = "Add an AI key in Settings to get answers. The spot is saved.")
        } else if (d.screen.isBlank() && d.question.isBlank()) {
            d.copy(state = "failed", answer = "Nothing readable was on screen. Type your question and ask again.")
        } else {
            val (reply, problem) = Ai.solveDoubt(d.title, d.screen, d.question, Store.prefs.myClass)
            when {
                reply == null -> d.copy(state = "failed", answer = "Could not get an answer: $problem")
                !reply.inScope -> d.copy(state = "teacher", answer = "This goes beyond your NCERT level. Ask your teacher. ${reply.answer}")
                else -> d.copy(state = "done", answer = reply.answer)
            }
        }
        putDoubt(done)
        return done
    }

    /** Writes the summary for a hard spot from the text that was on screen there. */
    suspend fun summarise(spot: HardSpot) {
        // too little text would only invite the model to make things up
        if (!Ai.ready() || spot.screen.length < 40) return
        Ai.explainPart(spot.title, spot.channel, "${clock(spot.from)} to ${clock(spot.to)}", spot.screen)
            ?.let { setSummary(spot.id, it) }
    }
}
