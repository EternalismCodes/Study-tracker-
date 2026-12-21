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
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.content.IntentFilter
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.withTimeoutOrNull
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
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
                this, NOTIF_ID, buildNotification("Tracking your study time..."),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            )
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (screenReceiver == null) {
            val r = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    Wake.ch.trySend(Unit)
                }
            }
            registerReceiver(r, IntentFilter(Intent.ACTION_SCREEN_ON))
            screenReceiver = r
        }
        if (job?.isActive != true) {
            job = scope.launch {
                val power = getSystemService(PowerManager::class.java)
                var last = SystemClock.elapsedRealtime()
                var lastNotifAt = 0L
                var lastNotifText = ""
                while (isActive) {
                    // Screen off and nothing playing: nothing can be studied, so sleep until the screen
                    // turns on or playback starts instead of waking up every 15 seconds.
                    if (!power.isInteractive && !MediaState.anyPlaying()) {
                        Engine.live.value = Live()
                        withTimeoutOrNull(IDLE_MS) { Wake.ch.receive() }
                        last = SystemClock.elapsedRealtime()
                        continue
                    }
                    delay(TICK_MS)
                    val now = SystemClock.elapsedRealtime()
                    val secs = ((now - last) / 1000).toInt().coerceIn(1, 60)
                    last = now
                    try {
                        Engine.tick(applicationContext, secs)
                        if (now - lastNotifAt >= 60_000L) {
                            lastNotifAt = now
                            val text = notificationText()
                            if (text != lastNotifText) {
                                lastNotifText = text
                                getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
                            }
                        }
                    } catch (e: Exception) {
                        // never let one bad tick kill the tracker
                    }
                }
            }
        }
        return START_STICKY
    }

    private var screenReceiver: BroadcastReceiver? = null

    override fun onDestroy() {
        screenReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (e: Exception) {
                // not registered
            }
        }
        screenReceiver = null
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

    private fun notificationText(): String {
        val stats = computeStats(Store.db.allDaily(), Store.prefs.goalMin)
        return "Today ${stats.todayMin}/${Store.prefs.goalMin} min  |  ${stats.streak} day streak"
    }

    companion object {
        private const val CHANNEL = "tracker"
        private const val NOTIF_ID = 1
        private const val TICK_MS = 15_000L
        private const val IDLE_MS = 10 * 60_000L

        fun stop(c: Context) {
            try {
                c.stopService(Intent(c, TrackerService::class.java))
            } catch (e: Exception) {
                // already stopped
            }
        }

        fun start(c: Context) {
            if (!Store.prefs.trackingOn) return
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

/** Lets the guard pause a video that is over its limit. */
object MediaControl {
    val controllers = ConcurrentHashMap<String, MediaController>()

    fun pause(pkg: String?) {
        for ((k, c) in controllers) {
            if (pkg != null && k != pkg) continue
            try {
                if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
            } catch (e: Exception) {
                // session went away
            }
        }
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
        MediaControl.controllers.clear()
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
                MediaControl.controllers[pkg] = c
            }
            push(c)
        }
        val gone = controllers.keys.filter { it !in keep }
        for (pkg in gone) {
            controllers.remove(pkg)?.let { it.first.unregisterCallback(it.second) }
            MediaControl.controllers.remove(pkg)
        }
        MediaState.retain(keep)
    }

    private fun push(c: MediaController) {
        if (!Store.prefs.trackingOn) {
            MediaState.clear()
            return
        }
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
 * Optional "advanced mode".
 *  - reads the visible text of PDF viewers, browsers and the Google app so the classifier can verify
 *    what is open (text is held in memory for seconds, never saved);
 *  - detects the YouTube Shorts player;
 *  - runs the distraction guard: shows the remaining non-study budget and blocks non-study content
 *    once the budget is used up.
 */
class StudyAccessibilityService : AccessibilityService() {
    private var last = 0L
    private var lastFun = 0L
    private var lastBlockAt = 0L
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())

    private var pill: TextView? = null
    private var pillLeft = 0
    private var nextPillAt = 0L
    private var pillLabel = ""
    private var blockView: View? = null

    private var lastPkg = ""
    private var lastShorts = false
    private var lastPage: Pair<String, String>? = null

    private val wm: WindowManager get() = getSystemService(WINDOW_SERVICE) as WindowManager

    private val pillTick = object : Runnable {
        override fun run() {
            val v = pill ?: return
            pillLeft--
            if (pillLeft <= 0) {
                hidePill()
                evaluate()
                return
            }
            v.text = pillText()
            handler.postDelayed(this, 1000)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun pillText(): String {
        val m = pillLeft / 60
        val s = pillLeft % 60
        return "$pillLabel time left  %d:%02d".format(m, s)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ev = event ?: return
        val p = Store.prefs
        if (!p.trackingOn) {
            handler.post {
                hidePill()
                hideBlock()
            }
            return
        }
        if (!p.advanced) return
        val pkg = ev.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (!power.isInteractive) return
        val guardOn = Guard.enabled(p)
        val isPdfApp = pkg in p.pdfViewers || PdfSeen.recent(pkg)
        val isFun = guardOn && p.guardYt && p.guardFun && pkg in Known.entertainment && pkg !in p.studyApps
        val watched = isPdfApp || isFun || pkg in Known.webApps || pkg in Known.youtube
        // any other app is only peeked at when its window changes, to notice a ".pdf" file name
        val probe = !watched && ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            pkg != "com.android.systemui"
        if (!watched && !probe) return
        if (!watched && guardOn) handler.post { hidePill() }
        val now = SystemClock.elapsedRealtime()
        if (isFun) {
            // whole app counts as entertainment: nothing to read, just check the budget now and then
            if (now - lastFun < 3000) return
            lastFun = now
            lastPkg = pkg
            lastShorts = false
            lastPage = null
            evaluate()
            return
        }
        if (now - last < (if (pkg in Known.youtube) 2000 else 1500)) return
        last = now
        try {
            val root = rootInActiveWindow ?: return
            val texts = ArrayList<String>()
            val ids = ArrayList<String>()
            visited = 0
            collect(root, texts, ids, 0)

            if (probe) {
                val t = texts.take(8).firstOrNull { it.contains(".pdf", ignoreCase = true) } ?: return
                PdfSeen.mark(pkg)
                WindowState.set(pkg, t, texts.take(25).joinToString(" ").take(300), texts.toList())
                return
            }

            var shorts = false
            if (pkg in Known.youtube) {
                // the Shorts player has its own view ids; plain "reel"/"shorts" also appears in normal watch pages
                val markers = listOf("reel_player", "reel_watch", "shorts_player", "reel_recycler")
                shorts = ids.any { id -> markers.any { id.contains(it, ignoreCase = true) } }
                if (shorts) ShortsState.mark()
            }

            var page: Pair<String, String>? = null
            if ((isPdfApp || pkg in Known.webApps) && texts.isNotEmpty()) {
                val pdfName = texts.take(10).firstOrNull { it.contains(".pdf", ignoreCase = true) }
                if (isPdfApp && pkg !in p.pdfViewers && pdfName == null) {
                    PdfSeen.clear(pkg) // left the PDF
                } else {
                    val title = if (isPdfApp) pdfName ?: texts.first() else texts.first()
                    val body = texts.take(25).joinToString(" ").take(300)
                    WindowState.set(pkg, title, body, texts.toList())
                    page = title to body
                }
            }

            lastPkg = pkg
            lastShorts = shorts
            lastPage = page
            if (guardOn) evaluate()
        } catch (e: Exception) {
            // window vanished while reading
        }
    }

    private fun evaluate() {
        val pkg = lastPkg
        val shorts = lastShorts
        val page = lastPage
        Store.scope.launch {
            val action = Guard.evaluate(pkg, shorts, page)
            handler.post {
                when (action) {
                    is GuardAction.None -> hidePill()
                    is GuardAction.Budget -> {
                        // strictly one short reminder every 3 minutes, however many videos or Shorts you open
                        val now = SystemClock.elapsedRealtime()
                        if (pill != null) {
                            pillLeft = action.leftSec
                        } else if (now >= nextPillAt) {
                            nextPillAt = now + 180_000L
                            showPill(action.leftSec, action.label)
                        }
                    }
                    is GuardAction.Block -> onBlock(action.reason)
                }
            }
        }
    }

    private var visited = 0

    private fun collect(n: AccessibilityNodeInfo?, out: MutableList<String>, ids: MutableList<String>, depth: Int) {
        if (n == null || depth > 14 || visited > 400) return
        visited++
        val t = n.text?.toString()?.trim()
        if (!t.isNullOrEmpty() && t.length in 2..200 && out.size < 40) out.add(t)
        n.viewIdResourceName?.let { if (ids.size < 120) ids.add(it) }
        for (i in 0 until n.childCount) collect(n.getChild(i), out, ids, depth + 1)
    }

    // ---- overlays ---------------------------------------------------------

    private fun showPill(left: Int, label: String) {
        if (blockView != null) return
        pillLeft = left
        pillLabel = label
        val existing = pill
        if (existing != null) {
            existing.text = pillText()
            return
        }
        val tv = TextView(this)
        tv.textSize = 14f
        tv.setTextColor(Color.WHITE)
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.setPadding(dp(16), dp(8), dp(16), dp(8))
        val bg = GradientDrawable()
        bg.cornerRadius = dp(24).toFloat()
        bg.setColor(0xDD7C3AED.toInt())
        tv.background = bg
        tv.text = pillText()
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        lp.y = dp(56)
        try {
            wm.addView(tv, lp)
            pill = tv
            handler.postDelayed(pillTick, 1000)
            handler.postDelayed(pillAutoHide, 6000)
        } catch (e: Exception) {
            pill = null
        }
    }

    private val pillAutoHide = Runnable { hidePill() }

    private fun hidePill() {
        handler.removeCallbacks(pillTick)
        handler.removeCallbacks(pillAutoHide)
        pill?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
                // already gone
            }
        }
        pill = null
    }

    /** Over the limit: pause the video, step back once, and tell the user. Never sends them home. */
    private fun onBlock(reason: String) {
        MediaControl.pause(lastPkg)
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockAt < 12_000L) return
        lastBlockAt = now
        performGlobalAction(GLOBAL_ACTION_BACK)
        showBlock(reason)
    }

    private fun closeIt() {
        performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_BACK) }, 450)
        hideBlock()
    }

    private val blockAutoHide = Runnable { hideBlock() }

    private fun showBlock(reason: String) {
        if (blockView != null) return
        hidePill()
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(20), dp(16), dp(20), dp(12))
        val bg = GradientDrawable()
        bg.cornerRadius = dp(24).toFloat()
        bg.setColor(0xF21B1035.toInt())
        card.background = bg

        val title = TextView(this)
        title.text = "Limit reached"
        title.textSize = 20f
        title.setTextColor(0xFFFFD23F.toInt())
        title.typeface = Typeface.DEFAULT_BOLD

        val msg = TextView(this)
        msg.text = "$reason Study content still works. Please close this video."
        msg.textSize = 14f
        msg.setTextColor(Color.WHITE)
        msg.setPadding(0, dp(6), 0, dp(8))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.END
        val close = Button(this)
        close.text = "Close it"
        close.setOnClickListener { closeIt() }
        val ok = Button(this)
        ok.text = "OK"
        ok.setOnClickListener { hideBlock() }
        row.addView(ok)
        row.addView(close)

        card.addView(title)
        card.addView(msg)
        card.addView(row)

        val lp = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.92f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lp.y = dp(96)
        try {
            wm.addView(card, lp)
            blockView = card
            handler.postDelayed(blockAutoHide, 10_000)
        } catch (e: Exception) {
            blockView = null
        }
    }

    private fun hideBlock() {
        handler.removeCallbacks(blockAutoHide)
        blockView?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
                // already gone
            }
        }
        blockView = null
    }

    override fun onInterrupt() {
        hidePill()
        hideBlock()
    }

    override fun onDestroy() {
        hidePill()
        hideBlock()
        super.onDestroy()
    }
}
