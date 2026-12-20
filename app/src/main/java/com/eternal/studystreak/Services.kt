package com.eternal.studystreak

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that samples what you are doing every 15 seconds.
 * It keeps running while the app is closed or in the background.
 */
class TrackerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        try {
            ServiceCompat.startForeground(
                this, NOTIF_ID, buildNotification("Tracking your study time…"),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            )
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (job?.isActive != true) {
            job = scope.launch {
                var last = SystemClock.elapsedRealtime()
                while (isActive) {
                    delay(TICK_MS)
                    val now = SystemClock.elapsedRealtime()
                    val secs = ((now - last) / 1000).toInt().coerceIn(1, 60)
                    last = now
                    try {
                        Engine.tick(applicationContext, secs)
                        refreshNotification()
                    } catch (e: Exception) {
                        // never let one bad tick kill the tracker
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Study tracking", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("StudyStreak")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    private fun refreshNotification() {
        val stats = computeStats(Store.db.allDaily(), Store.prefs.goalMin)
        val text = "Today ${stats.todayMin}/${Store.prefs.goalMin} min · 🔥 ${stats.streak} day streak"
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
    }

    companion object {
        private const val CHANNEL = "tracker"
        private const val NOTIF_ID = 1
        private const val TICK_MS = 15_000L

        fun start(c: Context) {
            try {
                ContextCompat.startForegroundService(c, Intent(c, TrackerService::class.java))
            } catch (e: Exception) {
                // not allowed to start right now; will retry on next app open or boot
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        TrackerService.start(context)
    }
}

/**
 * Reads the title / artist / play state of active media sessions (YouTube etc).
 * Works with the screen off and the app closed. Needs "Notification access".
 */
class MediaListener : NotificationListenerService() {
    private var msm: MediaSessionManager? = null
    private val controllers = HashMap<String, Pair<MediaController, MediaController.Callback>>()
    private val cn by lazy { ComponentName(this, MediaListener::class.java) }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        refresh(list ?: emptyList())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            val m = getSystemService(MediaSessionManager::class.java)
            msm = m
            m.addOnActiveSessionsChangedListener(sessionsListener, cn)
            refresh(m.getActiveSessions(cn))
        } catch (e: SecurityException) {
            // access revoked
        }
    }

    override fun onListenerDisconnected() {
        try {
            msm?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (e: Exception) {
            // ignore
        }
        controllers.values.forEach { it.first.unregisterCallback(it.second) }
        controllers.clear()
        MediaState.clear()
        try {
            requestRebind(cn)
        } catch (e: Exception) {
            // ignore
        }
        super.onListenerDisconnected()
    }

    private fun refresh(list: List<MediaController>) {
        val keep = HashSet<String>()
        for (c in list) {
            val pkg = c.packageName
            keep.add(pkg)
            val existing = controllers[pkg]
            if (existing == null || existing.first.sessionToken != c.sessionToken) {
                existing?.let { it.first.unregisterCallback(it.second) }
                val cb = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) = push(c)
                    override fun onPlaybackStateChanged(state: PlaybackState?) = push(c)
                }
                c.registerCallback(cb)
                controllers[pkg] = c to cb
            }
            push(c)
        }
        val gone = controllers.keys.filter { it !in keep }
        for (pkg in gone) controllers.remove(pkg)?.let { it.first.unregisterCallback(it.second) }
        MediaState.retain(keep)
    }

    private fun push(c: MediaController) {
        val md = c.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: ""
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_AUTHOR)
            ?: ""
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        MediaState.put(MediaState.Info(c.packageName, title, artist, playing))
    }
}

/**
 * Optional "advanced mode". Reads the visible text of PDF viewers and browsers so the
 * classifier can verify what is open. Text is only held in memory for a few seconds.
 */
class StudyAccessibilityService : AccessibilityService() {
    private var last = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ev = event ?: return
        val p = Store.prefs
        if (!p.advanced) return
        val pkg = ev.packageName?.toString() ?: return
        if (pkg !in p.pdfViewers && pkg !in Known.browsers) return
        val now = SystemClock.elapsedRealtime()
        if (now - last < 1500) return
        last = now
        try {
            val root = rootInActiveWindow ?: return
            val texts = ArrayList<String>()
            collect(root, texts, 0)
            if (texts.isEmpty()) return
            val title = if (pkg in p.pdfViewers) {
                texts.firstOrNull { it.contains(".pdf", ignoreCase = true) } ?: texts.first()
            } else {
                texts.first()
            }
            WindowState.set(pkg, title, texts.take(25).joinToString(" ").take(300))
        } catch (e: Exception) {
            // window vanished while reading
        }
    }

    private fun collect(n: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (n == null || depth > 12 || out.size > 40) return
        val t = n.text?.toString()?.trim()
        if (!t.isNullOrEmpty() && t.length in 2..200) out.add(t)
        for (i in 0 until n.childCount) collect(n.getChild(i), out, depth + 1)
    }

    override fun onInterrupt() {}
}
