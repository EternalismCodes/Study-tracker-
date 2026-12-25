package com.eternal.studystreak

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** The evening nudge when the goal is not met, with any chapter that is due for revision. */
object Reminders {
    private const val CHANNEL = "remind"
    private const val ID = 77

    /** Sets (or clears) the next alarm. Inexact on purpose: it needs no special permission. */
    fun schedule(c: Context) {
        val p = Store.prefs
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            c, ID, Intent(c, ReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        am.cancel(pi)
        if (!p.remindOn && !p.reviseOn) return
        var at = LocalDate.now().atTime(p.remindHour, 0)
        if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    fun fire(c: Context) {
        val p = Store.prefs
        if (!p.trackingOn) return
        val today = LocalDate.now().toString()
        val left = p.goalMin - (Store.db.allDaily()[today]?.studySec ?: 0) / 60
        val due = if (p.reviseOn) Revision.due() else emptyList()
        val lines = ArrayList<String>()
        if (p.remindOn && left > 0) lines.add("$left min left to reach today's goal and keep your streak.")
        due.firstOrNull()?.let {
            lines.add("Revise ${it.chapter} (${it.subject}) for 10 minutes. You last studied it ${it.daysAgo} days ago.")
        }
        if (lines.isEmpty()) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, ID, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(
            ID,
            NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(if (p.remindOn && left > 0) "Your streak is waiting" else "Time to revise")
                .setContentText(lines.first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val done = goAsync()
        Store.scope.launchSafe {
            try {
                Reminders.fire(context)
                Backup.ifDue(context)
                Reminders.schedule(context)
            } finally {
                done.finish()
            }
        }
    }
}
