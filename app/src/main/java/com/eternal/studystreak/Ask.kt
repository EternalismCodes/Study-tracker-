package com.eternal.studystreak

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** Something the engine could not decide (even with AI, or with AI off), so the user is asked. */
data class Question(val id: Int, val kind: String, val shown: String, val learn: String)

object Ask {
    private const val CHANNEL = "ask"
    private const val MAX_PENDING = 8
    private const val MIN_GAP_MS = 45_000L

    val pending = MutableStateFlow<List<Question>>(emptyList())

    private val seen = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var lastNotify = 0L

    /** Called by the engine when the verdict stayed UNKNOWN. Asks once per distinct item. */
    fun maybe(ctx: Context, h: Hit) {
        if (h.result.verdict != Verdict.UNKNOWN) return
        val key = h.kind + "|" + Classifier.norm(h.learnText).take(160)
        if (key.length < 8 || !seen.add(key)) return
        val q = Question(key.hashCode() and 0x7fffffff, h.kind, h.title, h.learnText)
        pending.value = (pending.value + q).takeLast(MAX_PENDING)
        notify(ctx, q)
    }

    private fun notify(ctx: Context, q: Question) {
        val now = System.currentTimeMillis()
        if (now - lastNotify < MIN_GAP_MS) return
        lastNotify = now
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Is this studying?", NotificationManager.IMPORTANCE_DEFAULT)
                )
            }
            fun action(study: Boolean): PendingIntent {
                val i = Intent(ctx, AskReceiver::class.java)
                    .putExtra("id", q.id)
                    .putExtra("kind", q.kind)
                    .putExtra("shown", q.shown)
                    .putExtra("learn", q.learn.take(1500))
                    .putExtra("study", study)
                return PendingIntent.getBroadcast(
                    ctx, q.id * 2 + (if (study) 1 else 0), i,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            }
            val open = PendingIntent.getActivity(
                ctx, 7, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("Is this studying?")
                .setContentText(q.shown.take(120))
                .setStyle(NotificationCompat.BigTextStyle().bigText(q.shown.take(240)))
                .setAutoCancel(true)
                .setContentIntent(open)
                .addAction(0, "Study", action(true))
                .addAction(0, "Not study", action(false))
                .build()
            nm.notify(2000 + (q.id % 1000), n)
        } catch (e: Exception) {
            // notifications blocked: the question still shows on the Home screen
        }
    }

    /** Records the answer, teaches the classifier and moves any time already booked for it. */
    fun answer(ctx: Context, q: Question, study: Boolean) {
        pending.value = pending.value.filter { it.id != q.id }
        if (q.kind == "PDF") PdfIndex.setVerdict(q.shown, study) else Classifier.learn(q.learn, study)
        val want = if (study) "STUDY" else "NOT_STUDY"
        val db = Store.db
        for (day in listOf(LocalDate.now().toString(), LocalDate.now().minusDays(1).toString())) {
            for (r in db.logs(day)) {
                if (r.title == q.shown && r.kind == q.kind && r.tier != "you") {
                    db.correct(r.id, want, Store.prefs.goalMin)
                }
            }
        }
        try {
            ctx.getSystemService(NotificationManager::class.java).cancel(2000 + (q.id % 1000))
        } catch (e: Exception) {
            // nothing to cancel
        }
        Store.bump()
    }

    fun dismiss(q: Question) {
        pending.value = pending.value.filter { it.id != q.id }
    }
}

class AskReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val q = Question(
            intent.getIntExtra("id", 0),
            intent.getStringExtra("kind") ?: return,
            intent.getStringExtra("shown") ?: return,
            intent.getStringExtra("learn") ?: return
        )
        Ask.answer(context, q, intent.getBooleanExtra("study", false))
    }
}
