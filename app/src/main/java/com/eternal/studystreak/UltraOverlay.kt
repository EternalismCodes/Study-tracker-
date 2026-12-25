package com.eternal.studystreak

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** The ultra focus questions, drawn over whatever app is in front. */
class UltraOverlay(private val service: AccessibilityService) {
    private var view: View? = null
    private var shown: UltraPhase? = null
    private var noting = false

    fun render() {
        val phase = Ultra.phase
        val wanted = Store.prefs.focusUltra != 0 && Focus.active() && Ultra.alerting && !AppVisible.now
        if (!wanted) {
            hide()
            return
        }
        if (phase != UltraPhase.NUDGE) noting = false
        if (phase == shown && view != null) return
        hide()
        add(build(phase), phase)
    }

    private fun build(phase: UltraPhase): View {
        val d = service.resources.displayMetrics.density
        val box = LinearLayout(service)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.setBackgroundColor(0xF50F1C1A.toInt())
        box.setPadding((28 * d).toInt(), (28 * d).toInt(), (28 * d).toInt(), (28 * d).toInt())

        fun text(s: String, size: Float) = TextView(service).apply {
            text = s
            textSize = size
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, (18 * d).toInt())
            box.addView(this)
        }

        fun button(label: String, action: () -> Unit) = Button(service).apply {
            text = label
            isAllCaps = false
            textSize = 16f
            setTextColor(0xFF1C3B35.toInt())
            background = GradientDrawable().apply {
                cornerRadius = 28 * d
                setColor(Color.WHITE)
            }
            setOnClickListener { action() }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (54 * d).toInt())
            lp.topMargin = (10 * d).toInt()
            box.addView(this, lp)
        }

        when {
            phase == UltraPhase.NUDGE && noting -> {
                text("What were you thinking about?", 22f)
                val input = EditText(service)
                input.setTextColor(Color.WHITE)
                input.hint = "Write it down and let it go"
                input.setHintTextColor(0x99FFFFFF.toInt())
                box.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                button("Save and study") {
                    noting = false
                    Ultra.addNote(input.text.toString())
                    render()
                }
            }
            phase == UltraPhase.NUDGE -> {
                text("Back to studying", 30f)
                text("You looked away for a while.", 16f)
                button("Okay") {
                    Ultra.okay()
                    render()
                }
                button("Note what I was thinking") {
                    noting = true
                    shown = null
                    render()
                }
            }
            phase == UltraPhase.ASK_PRESENT -> {
                text("Are you there?", 30f)
                button("Yes") {
                    Ultra.present(true)
                    render()
                }
                button("No, end the session") {
                    Ultra.present(false)
                    render()
                }
            }
            else -> {
                text("Place the camera so it can see your face", 24f)
                text("Sit on a chair with the phone in front of you. This closes by itself once you are visible.", 16f)
            }
        }
        return box
    }

    private fun add(v: View, phase: UltraPhase) {
        // the note box needs the keyboard, so the window must take focus
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            if (noting) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        try {
            service.getSystemService(WindowManager::class.java).addView(v, lp)
            view = v
            shown = phase
        } catch (e: Exception) {
            view = null
        }
    }

    fun hide() {
        val v = view ?: return
        view = null
        shown = null
        try {
            service.getSystemService(WindowManager::class.java).removeView(v)
        } catch (e: Exception) {
            // already gone
        }
    }
}
