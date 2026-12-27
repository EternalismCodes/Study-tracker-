package com.eternal.studystreak

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * The quiet helper that runs inside the accessibility service.
 *  - Notices when you go back over part of a lecture and reads that part off the screen.
 *  - Offers help for a few seconds when you pause a lecture or stay on a page longer than usual; you mark
 *    the part or type the question, and the answer comes up over what you were reading.
 *  - Now and then shows how you are doing against your best same weekday.
 * Nothing it shows stays on screen.
 */
class Coach(
    private val service: AccessibilityService,
    private val handler: Handler,
    private val frontPkg: () -> String?
) {
    private val recognizer by lazy { TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()) }

    private var pill: View? = null
    private var panel: View? = null
    private var panelText: TextView? = null
    private var sheet: StuckSheet? = null

    private val verdicts = ConcurrentHashMap<String, Boolean>()

    // the lecture being watched
    private var title = ""
    private var channel = ""
    private var lastPos = -1.0
    private var lastAt = 0L
    private var wasPlaying = false
    private var pausedAt = 0L
    private var offeredPause = false

    private class Capture(val title: String, val channel: String, var from: Int, var to: Int) {
        var replays = 1
        var shots = 0
        var lastShot = 0L
        val lines = LinkedHashSet<String>()
        val since = SystemClock.elapsedRealtime()
    }

    private var capture: Capture? = null

    // the page being read
    private var thumb: IntArray? = null
    private var pageSince = 0L
    private var lastLook = 0L
    private var offeredPage = false
    private var pageKey = ""

    private var lastOffer = 0L
    private var lastGhost = SystemClock.elapsedRealtime()

    private val tick = object : Runnable {
        override fun run() {
            try {
                step()
            } catch (e: Exception) {
                // one odd screen must not stop the coach
            }
            handler.postDelayed(this, 2000L)
        }
    }

    fun start() {
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, 4000L)
    }

    fun stop() {
        handler.removeCallbacks(tick)
        removePill()
        closePanel()
        sheet?.close()
    }

    private fun step() {
        val p = Store.prefs
        val awake = service.getSystemService(PowerManager::class.java).isInteractive
        if (!p.trackingOn || !awake) {
            removePill()
            finishCapture()
            thumb = null
            sheet?.close()
            closePanel()
            return
        }
        // our own cards would end up in the pictures
        if (sheet != null || panel != null) return
        val front = frontPkg()
        watchLecture(front)
        watchPage(front)
        ghost()
    }

    // ---- lectures ------------------------------------------------------------

    private fun study(key: String, label: String, who: String?): Boolean? {
        verdicts[key]?.let { return it }
        Store.scope.launch {
            verdicts[key] = counts(Classifier.classify(label, channel = who), Store.prefs)
        }
        return null
    }

    private fun watchLecture(front: String?) {
        val controller = Known.youtube.firstNotNullOfOrNull { MediaControl.controllers[it] }
        val state = controller?.playbackState
        val meta = controller?.metadata
        val name = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        if (controller == null || state == null || name.isBlank()) {
            finishCapture()
            lastPos = -1.0
            return
        }
        val pkg = controller.packageName
        val who = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val now = SystemClock.elapsedRealtime()
        val playing = state.state == PlaybackState.STATE_PLAYING
        var pos = state.position / 1000.0
        if (playing) pos += (now - state.lastPositionUpdateTime) / 1000.0 * state.playbackSpeed

        if (name != title) {
            finishCapture()
            title = name
            channel = who
            lastPos = pos
            lastAt = now
            wasPlaying = playing
            offeredPause = true // nothing to be stuck on in a video that has not started
            return
        }
        val isStudy = study("v:$name", "$name $who", who) == true

        if (lastPos >= 0 && isStudy) {
            val expected = lastPos + if (wasPlaying) (now - lastAt) / 1000.0 * state.playbackSpeed else 0.0
            val back = expected - pos
            // a real rewind: not a restart from the top, not a jump across the whole video
            if (back in 7.0..600.0 && pos > 5.0) {
                val c = capture
                if (c != null && pos <= c.to + 15 && expected >= c.from - 15) {
                    c.from = minOf(c.from, pos.toInt())
                    c.to = maxOf(c.to, expected.toInt())
                    // several ten-second taps in a row are one rewind
                    if (now - c.since > 6000) c.replays++
                } else {
                    finishCapture()
                    capture = Capture(name, who, pos.toInt(), expected.toInt())
                }
            }
        }

        capture?.let { c ->
            val inside = pos >= c.from - 2 && pos <= c.to + 3
            if (inside && playing && front == pkg && c.shots < 12 && now - c.lastShot >= 5000) {
                c.lastShot = now
                c.shots++
                readScreen { text, _ -> text.lines().filter { it.trim().length > 2 }.forEach { c.lines.add(it.trim()) } }
            }
            if (pos > c.to + 6 || now - c.since > 15 * 60_000L) finishCapture()
        }

        // paused on a lecture: maybe stuck
        if (playing) {
            pausedAt = 0L
            offeredPause = false
        } else if (state.state == PlaybackState.STATE_PAUSED && isStudy && front == pkg) {
            if (pausedAt == 0L) pausedAt = now
            if (!offeredPause && now - pausedAt in 8_000L..90_000L) {
                offeredPause = offer(name, "at " + Revisit.clock(pos.toInt()))
            }
        }
        if (playing && front == pkg) removePill(onlyOffer = true)

        lastPos = pos
        lastAt = now
        wasPlaying = playing
    }

    private fun finishCapture() {
        val c = capture ?: return
        capture = null
        if (c.to - c.from < 5) return
        // the screen reader may still be working on the last picture
        handler.postDelayed({
            val screen = c.lines.joinToString("\n")
            Store.scope.launch {
                val spot = Revisit.addSpot(c.title, c.channel, c.from, c.to, c.replays, screen)
                Revisit.summarise(spot)
            }
        }, 2500L)
    }

    // ---- pages ---------------------------------------------------------------

    private fun watchPage(front: String?) {
        val p = Store.prefs
        val reading = front != null && Build.VERSION.SDK_INT >= 30 &&
            (PdfSeen.recent(front) || (front in p.pdfViewers && front !in Known.mixedViewers))
        if (!reading) {
            thumb = null
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastLook < 8000) return
        lastLook = now
        val name = PdfSeen.title(front!!) ?: "PDF"
        if (study("p:$name", name, null) == false) return
        shoot { bitmap ->
            val small = shrink(bitmap)
            val before = thumb
            thumb = small
            val moved = before == null || before.indices.count { abs(before[it] - small[it]) > 24 } > small.size * 0.06
            if (moved || name != pageKey) {
                if (before != null && name == pageKey) remember(name, ((now - pageSince) / 1000).toInt())
                pageKey = name
                pageSince = now
                offeredPage = false
                removePill(onlyOffer = true)
            } else {
                val held = (now - pageSince) / 1000
                // left open and untouched for a very long time is a break, not a hard page
                if (!offeredPage && held >= patience(name) && held < 900) offeredPage = offer(name, "on this page")
            }
        }
    }

    /** A rough grey picture of the middle of the screen, enough to tell whether the page moved. */
    private fun shrink(b: Bitmap): IntArray {
        val cut = Bitmap.createBitmap(b, 0, b.height * 8 / 100, b.width, b.height * 76 / 100)
        val s = Bitmap.createScaledBitmap(cut, 36, 60, true)
        val px = IntArray(36 * 60)
        s.getPixels(px, 0, 36, 0, 0, 36, 60)
        for (i in px.indices) px[i] = (Color.red(px[i]) * 3 + Color.green(px[i]) * 6 + Color.blue(px[i])) / 10
        return px
    }

    private fun dwells(): JSONObject = try {
        JSONObject(Store.prefs.dwell)
    } catch (e: Exception) {
        JSONObject()
    }

    private fun remember(name: String, sec: Int) {
        if (sec !in 16..900) return
        val all = dwells()
        val list = all.optString(name).split(",").filter { it.isNotBlank() } + sec.toString()
        all.put(name, list.takeLast(30).joinToString(","))
        while (all.length() > 20) all.remove(all.keys().next())
        Store.prefs.dwell = all.toString()
    }

    /** How long on one page before it looks like trouble: well past your own usual for this file. */
    private fun patience(name: String): Long {
        val list = dwells().optString(name).split(",").mapNotNull { it.toIntOrNull() }.sorted()
        if (list.size < 5) return 180L
        return (list[list.size / 2] * 1.8).toLong().coerceIn(75L, 360L)
    }

    // ---- the screen ----------------------------------------------------------

    private fun shoot(failed: () -> Unit = {}, done: (Bitmap) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) return failed()
        try {
            service.takeScreenshot(Display.DEFAULT_DISPLAY, service.mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    val buffer = result.hardwareBuffer
                    val copy = try {
                        Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                    } finally {
                        buffer.close()
                    }
                    blocked = false
                    if (copy != null) done(copy) else failed()
                }

                override fun onFailure(errorCode: Int) = failed()
            })
        } catch (e: Exception) {
            // the screenshot permission is only picked up after the service is switched off and on
            blocked = true
            failed()
        }
    }

    private fun readScreen(done: (String, Bitmap) -> Unit) {
        shoot { bitmap -> ocr(bitmap) { done(it, bitmap) } }
    }

    private fun ocr(bitmap: Bitmap, done: (String) -> Unit) {
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { done(it.text) }
            .addOnFailureListener { done("") }
    }

    // ---- doubts --------------------------------------------------------------

    private fun offer(name: String, where: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        // at most one offer every few minutes, and never over another card
        if (now - lastOffer < 4 * 60_000L || panel != null || sheet != null) return false
        lastOffer = now
        show("Stuck? Tap for help", touchable = true, ms = 10_000L) { askAbout(name, where) }
        return true
    }

    /** Freeze the screen first, so the picture has none of our cards in it, then ask where the trouble is. */
    private fun askAbout(name: String, where: String) {
        removePill()
        val front = frontPkg()
        val visible = front?.let { WindowState.allTexts(it).joinToString("\n") }.orEmpty()
        // give the pill a moment to leave the picture
        handler.postDelayed({
            var opened = false
            fun open(shot: Bitmap?) {
                if (opened) return
                opened = true
                openSheet(name, where, visible, shot)
            }
            shoot(failed = { open(null) }) { open(it) }
            handler.postDelayed({ open(null) }, 2500L)
        }, 350L)
    }

    private fun openSheet(name: String, where: String, visible: String, shot: Bitmap?) {
        if (!Store.prefs.trackingOn) return
        closePanel()
        val s = StuckSheet(service, shot, onAsk = { marked, question ->
            answer(name, where, visible, shot, marked, question)
        }, onClose = { sheet = null })
        if (s.open()) sheet = s
    }

    private fun answer(name: String, where: String, visible: String, shot: Bitmap?, marked: Bitmap?, question: String) {
        openPanel("Reading the part you marked...") { openSheet(name, where, visible, shot) }
        val mine = panelText
        val id = System.currentTimeMillis()
        fun solve(part: String, page: String) {
            if (marked != null && part.isBlank() && question.isBlank()) {
                // the answer engine reads text only, so a bare diagram needs words
                say("I couldn't read any text in that box. Tap Ask again and type a few words about it.", mine)
                return
            }
            val rest = page.ifBlank { visible }
            val screen = if (part.isBlank()) rest else
                "THE PART THE STUDENT IS STUCK ON:\n${part.take(1600)}\n\nREST OF THE PAGE, FOR CONTEXT:\n$rest"
            val image = (marked ?: shot)?.let { save(it, id, if (marked == null) 2 else 1) }.orEmpty()
            val d = Doubt(id, name, where, screen.take(3000), question, "", "solving", image)
            say("Working it out...\nIt's saved under Revisit, so you can close this.", mine)
            Store.scope.launch {
                val done = Revisit.solve(d)
                handler.post { reveal(done.answer, mine) }
            }
        }
        fun page(part: String) {
            if (shot == null) solve(part, "") else ocr(shot) { solve(part, it) }
        }
        if (marked == null) page("") else ocr(marked) { page(it) }
    }

    private fun save(b: Bitmap, id: Long, shrinkBy: Int): String = try {
        val dir = File(service.filesDir, "doubts").apply { mkdirs() }
        val f = File(dir, "$id.jpg")
        val half = Bitmap.createScaledBitmap(b, maxOf(1, b.width / shrinkBy), maxOf(1, b.height / shrinkBy), true)
        f.outputStream().use { half.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        f.absolutePath
    } catch (e: Exception) {
        ""
    }

    // ---- ghost ---------------------------------------------------------------

    private fun ghost() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastGhost < 10 * 60_000L || pill != null || panel != null || sheet != null) return
        if (Engine.live.value.status != "studying") return
        lastGhost = now
        Store.scope.launch {
            val line = Ghost.line() ?: return@launch
            handler.post { if (pill == null && panel == null) show(line, touchable = false, ms = 6000L) {} }
        }
    }

    // ---- overlays ------------------------------------------------------------

    private var offerShown = false
    private var pillToken = 0

    private fun show(text: String, touchable: Boolean, ms: Long, onTap: () -> Unit) {
        removePill()
        val g = Glass(service)
        val label = g.text(text, 14f, bold = true)
        label.setPadding(g.dp(11), 0, 0, 0)
        label.maxWidth = service.resources.displayMetrics.widthPixels * 7 / 10
        val line = g.row(g.dot(if (touchable) g.accent else g.apricot), label)
        (line.getChildAt(0).layoutParams as LinearLayout.LayoutParams).apply {
            width = g.dp(9)
            height = g.dp(9)
        }
        val v = g.column()
        v.setPadding(g.dp(20), g.dp(15), g.dp(20), g.dp(if (touchable) 9 else 15))
        v.background = g.pane(26)
        v.addView(line)
        if (touchable) {
            val drain = g.drain(ms)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, g.dp(3))
            lp.topMargin = g.dp(9)
            v.addView(drain, lp)
            v.setOnClickListener { onTap() }
        }
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val params = Overlays.params(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, flags,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, g.dp(64)
        )
        if (!Overlays.show(service, v, params, 18)) return
        pill = v
        offerShown = touchable
        val token = ++pillToken
        handler.postDelayed({ if (token == pillToken) removePill() }, ms)
    }

    private fun removePill(onlyOffer: Boolean = false) {
        val v = pill ?: return
        if (onlyOffer && !offerShown) return
        pill = null
        Overlays.hide(service, v, 12)
    }

    private fun openPanel(first: String, again: () -> Unit) {
        closePanel()
        val g = Glass(service)
        val body = g.text(first, 15f)
        val scroll = object : ScrollView(service) {
            override fun onMeasure(w: Int, h: Int) =
                super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(g.dp(300), View.MeasureSpec.AT_MOST))
        }.apply { addView(body) }
        val title = g.text("Your doubt", 12f, g.muted, bold = true)
        title.setPadding(g.dp(9), 0, 0, 0)
        val head = g.row(g.dot(), title)
        (head.getChildAt(0).layoutParams as LinearLayout.LayoutParams).apply {
            width = g.dp(8)
            height = g.dp(8)
        }
        head.setPadding(g.dp(2), 0, 0, g.dp(10))
        val askAgain = g.button("Ask again", false) {
            closePanel()
            again()
        }
        val close = g.button("Close", true) { closePanel() }
        val buttons = g.row(askAgain, close)
        buttons.gravity = Gravity.END
        buttons.setPadding(0, g.dp(12), 0, 0)
        (close.layoutParams as LinearLayout.LayoutParams).marginStart = g.dp(8)
        val box = g.column().apply {
            setPadding(g.dp(18), g.dp(16), g.dp(18), g.dp(14))
            background = g.pane(28, 0.93f)
            addView(head)
            addView(scroll)
            addView(buttons, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        val params = Overlays.params(
            service.resources.displayMetrics.widthPixels * 94 / 100, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, g.dp(24)
        )
        if (!Overlays.show(service, box, params, 40)) return
        panel = box
        panelText = body
        g.stagger(box)
    }

    /** [into] stops a slow reply from writing over a newer question. */
    private fun say(text: String, into: TextView?) {
        if (into != null && into === panelText) into.text = text
    }

    private fun reveal(text: String, into: TextView?) {
        if (into == null || into !== panelText) return
        say(text, into)
        into.alpha = 0f
        into.translationY = 18f
        into.animate().alpha(1f).translationY(0f).setStartDelay(0).setDuration(320).start()
    }

    private fun closePanel() {
        val v = panel ?: return
        panel = null
        panelText = null
        Overlays.hide(service, v, 30)
    }

    companion object {
        /** True when the last screenshot was refused, so the app can say what to do about it. */
        @Volatile var blocked = false
    }
}
