package com.eternal.studystreak

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import android.widget.LinearLayout
import kotlinx.coroutines.launch

/**
 * Enforces a running focus session from the accessibility service: only study apps, YouTube and PDF readers
 * open, and picking what to study is on a clock. Calls, alarms, keyboards and Settings always work.
 */
class FocusLock(
    private val service: AccessibilityService,
    private val handler: Handler,
    private val frontPkg: () -> String?,
    private val shortsUp: () -> Boolean,
    private val viewerUi: () -> Boolean,
    private val closeShorts: (String) -> Unit
) {
    private var overlay: View? = null
    private val system by lazy { SystemApps(service) }
    private val ultra = UltraOverlay(service)
    private var lastHome = 0L
    private var lastShortsClose = 0L
    private var studyUntil = 0L
    private val verdicts = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    private val tick = object : Runnable {
        override fun run() {
            val busy = try {
                step()
            } catch (e: Exception) {
                false
            }
            handler.postDelayed(this, if (busy) 1000L else 3000L)
        }
    }

    fun start() {
        Attention.alert = { xp -> handler.post { fullScreenAlert(xp) } }
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    fun stop() {
        Attention.alert = null
        ultra.hide()
        handler.removeCallbacks(tick)
        hide()
    }

    private val alwaysOpen: Set<String> by lazy {
        val s = HashSet<String>()
        s.addAll(
            listOf(
                service.packageName, "android", "com.android.systemui", "com.android.settings",
                "com.android.phone", "com.android.server.telecom", "com.android.incallui",
                "com.google.android.dialer", "com.android.dialer", "com.android.emergency",
                "com.google.android.deskclock", "com.android.deskclock",
                "com.android.permissioncontroller", "com.google.android.permissioncontroller"
            )
        )
        val home = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
        service.packageManager.queryIntentActivities(home, 0).forEach { s.add(it.activityInfo.packageName) }
        service.getSystemService(InputMethodManager::class.java).enabledInputMethodList.forEach { s.add(it.packageName) }
        service.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { s.add(it) }
        s
    }

    /** Calls, alarms, keyboards and permission prompts: the clock waits but nothing is charged. */
    private val freePause: Set<String> by lazy {
        val s = HashSet(
            listOf(
                "com.android.phone", "com.android.server.telecom", "com.android.incallui",
                "com.google.android.dialer", "com.android.dialer", "com.android.emergency",
                "com.google.android.deskclock", "com.android.deskclock",
                "com.android.permissioncontroller", "com.google.android.permissioncontroller"
            )
        )
        service.getSystemService(InputMethodManager::class.java).enabledInputMethodList.forEach { s.add(it.packageName) }
        service.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { s.add(it) }
        s
    }

    /** Returns true while a session needs second-by-second attention. */
    private fun step(): Boolean {
        val p = Store.prefs
        if (Focus.state() != null && !p.trackingOn) Focus.quit()
        ultra.render()
        // paper books: no app is locked, and the camera service runs the clock
        if (p.focusUltra == Ultra.PAPER && Focus.state() != null) {
            hide()
            return true
        }
        // while an ultra question is up nothing is enforced and the clock waits (the note box takes focus)
        if (p.focusUltra == Ultra.SCREEN && Ultra.alerting && Focus.state() != null) {
            Focus.beat(Beat.HOLD)
            hide()
            return true
        }
        val awake = service.getSystemService(PowerManager::class.java).isInteractive
        val pkg = if (awake) frontPkg() else null
        val p0 = pkg
        // the "Open with" sheet and file pickers are on the way to your PDF
        val passing = p0 != null && (p0 in freePause || p0 in system.pickers)
        val allowed = p0 != null && (p0 in Known.youtube || p0 in p.studyApps || p0 in p.pdfViewers ||
            p0 in Known.pdfViewers || p0 in fileApps ||
            ((p0 in Known.mixedViewers || p0 in system.pdfApps) && (PdfSeen.recent(p0) || viewerUi())))
        val kind = when {
            !awake -> Beat.IDLE
            p0 == null || passing -> Beat.HOLD
            allowed -> Beat.RUN
            else -> Beat.IDLE // StudyStreak, the home screen, settings or a closed app
        }
        Focus.beat(kind)
        val bonus = Focus.finishIfDone()
        if (bonus != null) {
            hide()
            toast(if (bonus > 0) "Focus session complete. +$bonus XP" else "Focus time is up. Study more of it next time to earn the bonus.")
        }
        if (bonus != null) openReward()
        val state = Focus.state()
        Focus.setStudying(state?.work == true && kind == Beat.RUN)
        if (state == null || !state.work || !awake || pkg == null || passing) {
            hide()
            return state != null
        }
        if (pkg in alwaysOpen) {
            show("Focus paused. Open what you are studying.")
            return true
        }
        val youtube = pkg in Known.youtube
        // file apps like Drive are always reachable (you pick there); chat and mail apps only while a PDF is up
        val pdfUp = PdfSeen.recent(pkg) || viewerUi()
        val reader = pkg in p.pdfViewers || pkg in Known.pdfViewers || pkg in fileApps ||
            pkg in system.pdfApps || (pkg in Known.mixedViewers && pdfUp)
        if (!youtube && !reader && pkg !in p.studyApps) {
            // the phone's own tools stay open; the clock does not count them as study
            if (system.harmless(pkg)) {
                show("Focus paused. Open what you are studying.")
                return true
            }
            hide()
            goHome("Focus session: only your study apps are open now.")
            return true
        }
        if (!youtube && pdfUp && pkg !in p.studyApps && notStudyPdf(pkg)) {
            hide()
            closePdf()
            return true
        }
        if (chosen(pkg, youtube)) {
            hide()
            return true
        }
        val left = p.focusPickLeft - 1
        if (left <= 0) {
            p.focusPickLeft = 20
            hide()
            goHome("Choosing time is used up. Open something you already know you need.")
        } else {
            p.focusPickLeft = left
            show((if (youtube) "Choose your video  " else "Open your PDF  ") + "%d:%02d".format(left / 60, left % 60))
        }
        return true
    }

    private fun chosen(pkg: String, youtube: Boolean): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (youtube) {
            if (shortsUp()) {
                if (now - lastShortsClose > 2500L) {
                    lastShortsClose = now
                    MediaControl.pause(pkg)
                    closeShorts(pkg)
                }
                return false
            }
            val m = MediaState.playingVideo()
            if (m != null) {
                val key = "${m.title} ${m.artist}"
                val study = verdicts[key]
                if (study == null) {
                    Store.scope.launch {
                        verdicts[key] = counts(Classifier.classify(key, channel = m.artist), Store.prefs)
                    }
                    return true
                }
                if (study) {
                    // pausing to take notes should not restart the choosing clock straight away
                    studyUntil = now + 180_000L
                    return true
                }
                MediaControl.pause(pkg)
                return false
            }
            return now < studyUntil
        }
        if (pkg in Store.prefs.studyApps) return true
        return PdfSeen.recent(pkg) || viewerUi()
    }

    private val fileApps = setOf(
        "com.google.android.apps.docs", "com.google.android.apps.nbu.files", "com.mi.android.globalFileexplorer",
        "com.sec.android.app.myfiles", "com.dropbox.android", "com.microsoft.office.officehubrow"
    )
    private val pdfVerdicts = java.util.concurrent.ConcurrentHashMap<String, Verdict>()
    private val pdfCheckedAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private var lastPdfClose = 0L

    /**
     * Checks the open PDF by its saved content verdict, else its name and visible text. It is re-checked every
     * few seconds because reading the file takes a while. Only a clear "not study" closes it.
     */
    private fun notStudyPdf(pkg: String): Boolean {
        val w = WindowState.recent(pkg) ?: return false
        val key = w.first
        val now = SystemClock.elapsedRealtime()
        if (now - (pdfCheckedAt[key] ?: 0L) > 5000L) {
            pdfCheckedAt[key] = now
            Store.scope.launch {
                pdfVerdicts[key] = if (PdfIndex.mayClose(service, w.first)) Verdict.NOT_STUDY else Verdict.UNKNOWN
            }
        }
        return pdfVerdicts[key] == Verdict.NOT_STUDY
    }

    private fun closePdf() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPdfClose < 3000L) return
        lastPdfClose = now
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        toast("This PDF does not look like study material.")
    }

    private fun goHome(message: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastHome < 2000L) return
        lastHome = now
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        toast(message)
    }

    /** Brings StudyStreak forward so the finished session gets its moment. */
    private fun openReward() {
        try {
            service.startActivity(
                android.content.Intent(service, MainActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            // it shows the next time the app is opened
        }
    }

    private fun fullScreenAlert(xp: Int) {
        MediaControl.pause(null)
        val g = Glass(service)
        val box = g.column()
        box.gravity = Gravity.CENTER
        box.setPadding(g.dp(28), g.dp(28), g.dp(28), g.dp(28))
        val card = g.column()
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.setPadding(g.dp(26), g.dp(30), g.dp(26), g.dp(30))
        card.background = g.pane(32, 0.80f, g.coral)
        card.addView(g.dot(g.coral), LinearLayout.LayoutParams(g.dp(16), g.dp(16)))
        val head = g.text("Eyes back on your study", 24f, bold = true)
        head.gravity = Gravity.CENTER
        head.setPadding(0, g.dp(18), 0, g.dp(4))
        card.addView(head)
        card.addView(g.text("-$xp XP", 56f, g.coral, bold = true).apply { gravity = Gravity.CENTER })
        val drainLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, g.dp(3))
        drainLp.topMargin = g.dp(20)
        card.addView(g.drain(5000, g.coral), drainLp)
        box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val lp = Overlays.params(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        )
        box.background = g.sheet(Overlays.blur(service, lp, 30), g.coral)
        if (!Overlays.show(service, box, lp, 0)) return
        g.stagger(card)
        val sound = try {
            RingtoneManager.getRingtone(service, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))?.apply {
                audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                play()
            }
        } catch (e: Exception) {
            null
        }
        handler.postDelayed({
            sound?.stop()
            Overlays.hide(service, box, 0)
        }, 5000L)
    }

    private fun toast(message: String) = Overlays.say(service, message)

    private var chipText: TextView? = null

    private fun show(text: String) {
        if (overlay != null) {
            chipText?.text = text
            return
        }
        val g = Glass(service)
        val t = g.text(text, 15f, bold = true)
        t.fontFeatureSettings = "tnum"
        t.setPadding(g.dp(9), 0, 0, 0)
        val box = g.row(g.dot(), t)
        (box.getChildAt(0).layoutParams as LinearLayout.LayoutParams).apply {
            width = g.dp(8)
            height = g.dp(8)
        }
        box.setPadding(g.dp(18), g.dp(10), g.dp(18), g.dp(10))
        box.background = g.pane(24, 0.86f)
        val lp = Overlays.params(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL, g.dp(44)
        )
        if (Overlays.show(service, box, lp, -14)) {
            overlay = box
            chipText = t
        }
    }

    private fun hide() {
        val v: View = overlay ?: return
        overlay = null
        chipText = null
        Overlays.hide(service, v, -10)
    }
}
