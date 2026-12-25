package com.eternal.studystreak

import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** What one camera sample showed. */
data class Sight(val present: Boolean, val yaw: Float = 0f, val pitch: Float = 0f, val eyesShut: Boolean = false)

enum class UltraPhase { CALIBRATING, WATCHING, NUDGE, ASK_PRESENT, REPOSITION }

/**
 * Continuous attention watch. It first learns where the head points while studying (at the screen, or down at a
 * book), then raises a reminder after 10 s of looking away and asks "are you there?" after 10 s without a face.
 */
object Ultra {
    const val SCREEN = 1
    const val PAPER = 2

    private const val AWAY_MS = 10_000L
    private const val REMIND_MS = 15_000L
    private const val MAX_REMINDERS = 4

    /** Bumped on every visible change so both the app and the overlay can redraw. */
    val version = MutableStateFlow(0)

    @Volatile var phase = UltraPhase.CALIBRATING
        private set
    @Volatile var attentive = false
        private set

    /** Set by the service; says a line out loud. */
    @Volatile var speak: ((String) -> Unit)? = null

    private var baseYaw = 0f
    private var basePitch = 0f
    private val samples = ArrayList<Sight>()
    private var badSince = 0L
    private var goneSince = 0L
    private var phaseSince = 0L
    private var spokeAt = 0L
    private var reminders = 0
    private var goodSince = 0L

    /** True while a dialog is waiting for the user; study time does not count then. */
    val alerting: Boolean get() = phase == UltraPhase.NUDGE || phase == UltraPhase.ASK_PRESENT || phase == UltraPhase.REPOSITION

    private fun go(p: UltraPhase) {
        phase = p
        phaseSince = System.currentTimeMillis()
        badSince = 0L
        goneSince = 0L
        goodSince = 0L
        version.value++
    }

    @Synchronized
    fun reset() {
        samples.clear()
        attentive = false
        go(UltraPhase.CALIBRATING)
    }

    /** Breaks and phone calls: nothing is judged, timers start over. */
    @Synchronized
    fun rest() {
        badSince = 0L
        goneSince = 0L
        attentive = false
    }

    @Synchronized
    fun feed(s: Sight, mode: Int) {
        val now = System.currentTimeMillis()
        val facing = s.present && kotlin.math.abs(s.yaw - baseYaw) <= 28f &&
            (s.pitch - basePitch) <= 20f && (s.pitch - basePitch) >= -25f && !s.eyesShut
        attentive = false
        when (phase) {
            UltraPhase.CALIBRATING -> {
                if (s.present) samples.add(s) else samples.clear()
                if (samples.size >= 5) {
                    baseYaw = samples.map { it.yaw }.sorted()[samples.size / 2]
                    basePitch = samples.map { it.pitch }.sorted()[samples.size / 2]
                    samples.clear()
                    speak?.invoke("Position saved. Start studying.")
                    go(UltraPhase.WATCHING)
                }
            }
            UltraPhase.WATCHING -> {
                attentive = facing
                if (s.present) goneSince = 0L else if (goneSince == 0L) goneSince = now
                if (facing || !s.present) badSince = 0L else if (badSince == 0L) badSince = now
                if (goneSince != 0L && now - goneSince >= AWAY_MS) askPresent()
                else if (badSince != 0L && now - badSince >= AWAY_MS) {
                    reminders = 1
                    remind(mode)
                    go(UltraPhase.NUDGE)
                }
            }
            UltraPhase.NUDGE -> {
                if (s.present) goneSince = 0L else if (goneSince == 0L) goneSince = now
                if (goneSince != 0L && now - goneSince >= AWAY_MS) askPresent()
                else if (now - spokeAt >= REMIND_MS) {
                    reminders++
                    if (reminders > MAX_REMINDERS) end("No answer to the reminders.") else remind(mode)
                }
            }
            UltraPhase.ASK_PRESENT -> if (now - phaseSince > 60_000L) end("You did not come back.")
            UltraPhase.REPOSITION -> {
                if (!s.present) goodSince = 0L else if (goodSince == 0L) goodSince = now
                if (goodSince != 0L && now - goodSince >= 3_000L) reset()
                else if (now - phaseSince > 120_000L) end("The camera never found you.")
            }
        }
    }

    private fun askPresent() {
        speak?.invoke("Are you there?")
        go(UltraPhase.ASK_PRESENT)
    }

    private fun remind(mode: Int) {
        spokeAt = System.currentTimeMillis()
        MediaControl.pause(null)
        speak?.invoke(if (mode == PAPER) "Get back to your book." else "Get back to studying.")
        version.value++
    }

    @Synchronized
    fun okay() {
        if (phase == UltraPhase.NUDGE) go(UltraPhase.WATCHING)
    }

    @Synchronized
    fun present(yes: Boolean) {
        if (phase != UltraPhase.ASK_PRESENT) return
        if (yes) go(UltraPhase.REPOSITION) else end("You left the session.")
    }

    @Volatile var endedBecause = ""

    private fun end(reason: String) {
        endedBecause = reason
        val lost = Focus.fail()
        speak?.invoke("Session ended. You lost $lost X P.")
        go(UltraPhase.CALIBRATING)
    }

    // ---- thought notes ----

    fun notes(): List<Pair<Long, String>> = try {
        val a = JSONArray(Store.prefs.focusNotes)
        (0 until a.length()).map { a.getJSONObject(it).getLong("t") to a.getJSONObject(it).getString("n") }.reversed()
    } catch (e: Exception) {
        emptyList()
    }

    fun addNote(text: String) {
        val clean = text.trim()
        if (clean.isNotEmpty()) {
            val a = try {
                JSONArray(Store.prefs.focusNotes)
            } catch (e: Exception) {
                JSONArray()
            }
            a.put(JSONObject().put("t", System.currentTimeMillis()).put("n", clean.take(500)))
            while (a.length() > 200) a.remove(0)
            Store.prefs.focusNotes = a.toString()
        }
        okay()
        Store.bump()
    }

    fun deleteNote(time: Long) {
        val a = JSONArray()
        notes().reversed().filter { it.first != time }.forEach { a.put(JSONObject().put("t", it.first).put("n", it.second)) }
        Store.prefs.focusNotes = a.toString()
        Store.bump()
    }
}
