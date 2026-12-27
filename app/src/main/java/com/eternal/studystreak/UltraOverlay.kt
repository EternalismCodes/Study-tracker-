package com.eternal.studystreak

import android.accessibilityservice.AccessibilityService
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout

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
        add(phase)
    }

    private fun build(phase: UltraPhase, g: Glass): LinearLayout {
        val box = g.column()
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.setPadding(g.dp(24), g.dp(28), g.dp(24), g.dp(24))

        fun wide(top: Int) = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = g.dp(top) }

        box.addView(g.dot(), LinearLayout.LayoutParams(g.dp(14), g.dp(14)).apply { bottomMargin = g.dp(18) })

        fun text(s: String, size: Float, title: Boolean) {
            val t = g.text(s, size, if (title) g.ink else g.muted, bold = title)
            t.gravity = Gravity.CENTER
            box.addView(t, wide(if (title) 0 else 8))
        }

        fun button(label: String, primary: Boolean, action: () -> Unit) {
            box.addView(g.button(label, primary, onClick = action), wide(if (primary) 22 else 10))
        }

        when {
            phase == UltraPhase.NUDGE && noting -> {
                text("What were you thinking about?", 22f, true)
                val input = g.input("Write it down and let it go")
                box.addView(input, wide(18))
                button("Save and study", true) {
                    noting = false
                    Ultra.addNote(input.text.toString())
                    render()
                }
            }
            phase == UltraPhase.NUDGE -> {
                text("Back to studying", 28f, true)
                text("You looked away for a while.", 15f, false)
                button("Okay", true) {
                    Ultra.okay()
                    render()
                }
                button("Note what I was thinking", false) {
                    noting = true
                    shown = null
                    render()
                }
            }
            phase == UltraPhase.ASK_PRESENT -> {
                text("Are you there?", 30f, true)
                button("Yes", true) {
                    Ultra.present(true)
                    render()
                }
                button("No, end the session", false) {
                    Ultra.present(false)
                    render()
                }
            }
            else -> {
                text("Place the camera so it can see your face", 22f, true)
                text("Sit on a chair with the phone in front of you. This closes by itself once you are visible.", 15f, false)
            }
        }
        return box
    }

    private fun add(phase: UltraPhase) {
        val g = Glass(service)
        val card = build(phase, g)
        card.background = g.pane(32, 0.82f)
        val screen = g.column()
        screen.gravity = Gravity.CENTER
        screen.setPadding(g.dp(22), g.dp(22), g.dp(22), g.dp(22))
        screen.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        // the note box needs the keyboard, so the window must take focus
        val lp = Overlays.params(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            if (noting) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        )
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        screen.background = g.sheet(Overlays.blur(service, lp, 30))
        if (Overlays.show(service, screen, lp, 0)) {
            view = screen
            shown = phase
            g.stagger(card)
        }
    }

    fun hide() {
        val v = view ?: return
        view = null
        shown = null
        Overlays.hide(service, v, 0)
    }
}
