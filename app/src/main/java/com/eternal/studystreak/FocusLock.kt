package com.eternal.studystreak

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import android.widget.Toast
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
    private var overlay: TextView? = null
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
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    fun stop() {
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

    /** Returns true while a session needs second-by-second attention. */
    private fun step(): Boolean {
        val bonus = Focus.finishIfDone()
        if (bonus != null) {
            hide()
            toast(if (bonus > 0) "Focus session complete. +$bonus XP" else "Focus time is up. Study more of it next time to earn the bonus.")
        }
        val state = Focus.state()
        val p = Store.prefs
        if (state != null && !p.trackingOn) Focus.quit()
        if (state == null || !state.work || !p.trackingOn ||
            !service.getSystemService(PowerManager::class.java).isInteractive
        ) {
            hide()
            return state != null
        }
        val pkg = frontPkg()
        if (pkg == null || pkg in alwaysOpen) {
            hide()
            return true
        }
        val youtube = pkg in Known.youtube
        val reader = pkg in p.pdfViewers
        if (!youtube && !reader && pkg !in p.studyApps) {
            hide()
            goHome("Focus session: only your study apps are open now.")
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

    private fun goHome(message: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastHome < 2000L) return
        lastHome = now
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        toast(message)
    }

    private fun toast(message: String) = Toast.makeText(service, message, Toast.LENGTH_LONG).show()

    private fun show(text: String) {
        overlay?.let {
            it.text = text
            return
        }
        val d = service.resources.displayMetrics.density
        val t = TextView(service)
        t.text = text
        t.textSize = 15f
        t.typeface = Typeface.DEFAULT_BOLD
        t.setTextColor(Color.WHITE)
        t.setPadding((18 * d).toInt(), (9 * d).toInt(), (18 * d).toInt(), (9 * d).toInt())
        val bg = GradientDrawable()
        bg.cornerRadius = 24 * d
        bg.setColor(0xEE140F2B.toInt())
        bg.setStroke((1 * d).toInt(), 0xFF8B5CF6.toInt())
        t.background = bg
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        lp.y = (44 * d).toInt()
        try {
            service.getSystemService(WindowManager::class.java).addView(t, lp)
            overlay = t
        } catch (e: Exception) {
            overlay = null
        }
    }

    private fun hide() {
        val v: View = overlay ?: return
        overlay = null
        try {
            service.getSystemService(WindowManager::class.java).removeView(v)
        } catch (e: Exception) {
            // already gone
        }
    }
}
