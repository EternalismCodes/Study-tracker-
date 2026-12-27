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
                this, NOTIF_ID, buildNotification("StudyStreak", "Tracking your study time..."),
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
                        Bets.settle()
                        if (now - lastNotifAt >= 60_000L) {
                            lastNotifAt = now
                            StudyWidget.refresh(applicationContext)
                            Backup.ifDue(applicationContext)
                            val text = notificationText()
                            val title = notificationTitle()
                            if (title + text != lastNotifText) {
                                lastNotifText = title + text
                                getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(title, text))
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

    private fun buildNotification(title: String, text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    private fun notificationTitle(): String {
        val t = Chapters.sureNow() ?: return "StudyStreak"
        return "Studying ${t.chapter} (${t.subject}, Class ${t.cls})"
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
            // starts during a pause too, so tracking resumes by itself when the pause ends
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

    fun play(pkg: String) {
        try {
            controllers[pkg]?.transportControls?.play()
        } catch (e: Exception) {
            // session went away
        }
    }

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
        val st = c.playbackState?.state
        val playing = st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
        val dur = ((md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L) / 1000L).toInt().coerceAtLeast(0)
        MediaState.put(MediaState.Info(c.packageName, title, artist, playing, dur))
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

    private var pill: View? = null
    private var pillLeft = 0
    private var pillTime: TextView? = null
    private var pillDot: View? = null

    /** The guard must also act when the screen is quiet (a long video or Short with no UI events). */
    private val guardPoll = object : Runnable {
        override fun run() {
            val p = Store.prefs
            val pkg = lastPkg
            if (p.trackingOn && Guard.enabled(p) && power.isInteractive &&
                (pkg in Known.youtube || pkg in Known.entertainment || pkg in Known.webApps)
            ) evaluate()
            handler.postDelayed(this, 10_000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.removeCallbacks(guardPoll)
        handler.postDelayed(guardPoll, 10_000)
        focusLock.start()
        coach.start()
    }

    private val coach by lazy { Coach(this, handler) { frontPkg() } }

    private val focusLock by lazy {
        FocusLock(
            this, handler,
            frontPkg = { frontPkg() },
            shortsUp = { lastShorts },
            viewerUi = { winCls.contains("pdf", ignoreCase = true) || winCls.contains("viewer", ignoreCase = true) },
            closeShorts = { closeOffender(it, 0) }
        )
    }
    private var nextPillAt = 0L
    private var pillLabel = ""
    private var blockView: View? = null

    private var lastPkg = ""
    private var lastShorts = false
    private var lastPage: Pair<String, String>? = null

    private val wm: WindowManager get() = getSystemService(WINDOW_SERVICE) as WindowManager

    private val pillTick = object : Runnable {
        override fun run() {
            if (pill == null) return
            pillLeft--
            if (pillLeft <= 0) {
                hidePill()
                evaluate()
                return
            }
            updatePill()
            handler.postDelayed(this, 1000)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun timeText(): String = "%d:%02d".format(pillLeft / 60, pillLeft % 60)

    private fun accent(): Int = when {
        pillLeft <= 60 -> 0xFFE3968B.toInt()
        pillLeft <= 180 -> 0xFFFFA63D.toInt()
        else -> 0xFF5E9E92.toInt()
    }

    private fun updatePill() {
        pillTime?.text = timeText()
        (pillDot?.background as? GradientDrawable)?.setColor(accent())
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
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
        val isPdfApp = (pkg in p.pdfViewers && pkg !in Known.mixedViewers) || PdfSeen.recent(pkg)
        val isFun = guardOn && p.guardYt && p.guardFun && pkg in Known.entertainment && pkg !in p.studyApps
        val watched = isPdfApp || isFun || pkg in Known.webApps || pkg in Known.youtube
        // any other app is only peeked at when its window changes, to notice a ".pdf" file name
        // Drive-like apps load the file after the window opens, so they are also probed on content changes
        if (ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) winCls = ev.className?.toString() ?: ""
        val mixed = pkg in Known.mixedViewers
        val probe = !watched && pkg != "com.android.systemui" &&
            (ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                (mixed && ev.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED))
        if (!watched && !probe) {
            if (ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                lastPkg = pkg
                lastShorts = false
                lastPage = null
            }
            return
        }
        if (!watched && guardOn) handler.post { hidePill() }
        val now = SystemClock.elapsedRealtime()
        if (isFun) {
            // whole app counts as entertainment: nothing to read, just check the budget now and then
            if (now - lastFun < (if (armed(pkg)) 350L else 3000L)) return
            lastFun = now
            lastPkg = pkg
            lastShorts = false
            lastPage = null
            evaluate()
            return
        }
        if (now - last < (if (armed(pkg)) 250L else if (pkg in Known.youtube) 2000L else 1500L)) return
        last = now
        try {
            val root = rootInActiveWindow ?: return
            val texts = ArrayList<String>()
            val ids = ArrayList<String>()
            visited = 0
            collect(root, texts, ids, 0)

            if (probe) {
                val named = texts.take(if (mixed) 16 else 8).firstOrNull { it.contains(".pdf", ignoreCase = true) }
                val viewerUi = mixed && (winCls.contains("pdf", ignoreCase = true) || ids.any { it.contains("pdf", ignoreCase = true) })
                val t = named ?: (if (viewerUi) texts.firstOrNull { it.length > 3 } else null) ?: return
                PdfSeen.mark(pkg, t)
                WindowState.set(pkg, t, texts.take(25).joinToString(" ").take(300), texts.toList())
                return
            }

            var shorts = false
            if (pkg in Known.youtube) {
                // the Shorts player has its own view ids; plain "reel"/"shorts" also appears in normal watch pages
                shorts = isShortsScreen(ids)
                if (shorts) ShortsState.mark(pkg)
            }

            var page: Pair<String, String>? = null
            if ((isPdfApp || pkg in Known.webApps) && texts.isNotEmpty()) {
                val pdfName = texts.take(10).firstOrNull { it.contains(".pdf", ignoreCase = true) }
                val mixedApp = pkg in Known.mixedViewers
                val newScreen = ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                val viewerWindow = winCls.contains("pdf", ignoreCase = true)
                var title: String? = texts.first()
                if (isPdfApp) {
                    val remembered = PdfSeen.title(pkg)
                    title = when {
                        pdfName != null -> pdfName
                        // a different screen of Drive or Files without a file name: the PDF was closed
                        mixedApp && newScreen && !viewerWindow -> null
                        // scrolling hides the file name, so keep the one we saw
                        remembered != null -> remembered
                        mixedApp && !viewerWindow -> null
                        else -> texts.first()
                    }
                    if (title == null) PdfSeen.clear(pkg) else PdfSeen.mark(pkg, title)
                }
                if (title != null) {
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

    private var winCls = ""

    /** The full-screen Shorts player. A Shorts shelf on the home feed has only a few "reel" ids, so it does not count. */
    private fun isShortsScreen(ids: List<String>): Boolean {
        val strict = listOf("reel_player", "reel_watch", "shorts_player")
        if (ids.any { id -> strict.any { id.contains(it, ignoreCase = true) } }) return true
        return ids.count { it.contains("reel_", ignoreCase = true) || it.contains("shorts_", ignoreCase = true) } >= 5
    }

    // After a block, this app is watched closely so the next Short or video is stopped almost at once
    private var armedPkg = ""
    private var armedUntil = 0L
    private fun armed(pkg: String) = pkg == armedPkg && SystemClock.elapsedRealtime() < armedUntil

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
                    is GuardAction.Block -> {
                        armedPkg = pkg
                        armedUntil = SystemClock.elapsedRealtime() + 90_000L
                        onBlock(pkg, action)
                    }
                    is GuardAction.Confirm -> onConfirm(pkg, action)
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
        if (pill != null) {
            updatePill()
            return
        }
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(12), dp(6), dp(14), dp(6))
        val bg = GradientDrawable()
        bg.cornerRadius = dp(20).toFloat()
        bg.setColor(0xE60E0A1F.toInt())
        bg.setStroke(dp(1), 0x33FFFFFF)
        row.background = bg

        val dot = View(this)
        val dotBg = GradientDrawable()
        dotBg.shape = GradientDrawable.OVAL
        dotBg.setColor(accent())
        dot.background = dotBg
        row.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)))

        val lbl = TextView(this)
        lbl.text = pillLabel
        lbl.textSize = 12f
        lbl.setTextColor(0xB3FFFFFF.toInt())
        lbl.setPadding(dp(8), 0, dp(10), 0)
        row.addView(lbl)

        val time = TextView(this)
        time.text = timeText()
        time.textSize = 14f
        time.setTextColor(Color.WHITE)
        time.typeface = Typeface.DEFAULT_BOLD
        time.fontFeatureSettings = "tnum"
        row.addView(time)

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
        lp.y = statusBarHeight() + dp(6)
        row.alpha = 0f
        row.translationY = -dp(12).toFloat()
        try {
            wm.addView(row, lp)
            pill = row
            pillTime = time
            pillDot = dot
            row.animate().alpha(1f).translationY(0f).setDuration(220).start()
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
        val v = pill ?: return
        pill = null
        pillTime = null
        pillDot = null
        v.animate().alpha(0f).translationY(-dp(8).toFloat()).setDuration(160).withEndAction {
            try {
                wm.removeView(v)
            } catch (e: Exception) {
                // already gone
            }
        }.start()
    }

    /** Over the limit: pause the video, step back once, and tell the user. Never sends them home. */
    private fun onConfirm(pkg: String, c: GuardAction.Confirm) {
        MediaControl.pause(pkg)
        if (frontPkg() != pkg) return
        showBlock(c.reason, "Watch this?", "Agree", dismissable = false) {
            Guard.confirmed.add(c.key)
            MediaControl.play(pkg)
        }
    }

    private fun onBlock(pkg: String, block: GuardAction.Block) {
        MediaControl.pause(pkg)
        // the answer can arrive after you have already switched apps: never touch another app
        if (frontPkg() != pkg) {
            hideBlock()
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockAt < 2_500L) return
        lastBlockAt = now
        closeOffender(pkg, 0)
        val offer = java.util.UUID.randomUUID().toString()
        val canBuy = block.offerSec > 0 && block.cost <= Xp.balance()
        showBlock(
            block.reason + " Study content still works.", "Limit reached",
            if (canBuy) "Buy ${block.offerSec / 60} min" else null
        ) { Xp.buy(block.offerSec, offer) }
    }

    private fun frontPkg(): String? = try {
        rootInActiveWindow?.packageName?.toString()
    } catch (e: Exception) {
        null
    }

    /** True while the blocked content is still on screen (comments or a menu may have been covering it). */
    private suspend fun stillOffending(pkg: String): Boolean {
        val root = try { rootInActiveWindow } catch (e: Exception) { null } ?: return false
        if (pkg in Known.entertainment) return true
        val texts = ArrayList<String>()
        val ids = ArrayList<String>()
        visited = 0
        collect(root, texts, ids, 0)
        if (isShortsScreen(ids)) return true
        val m = MediaState.playingVideo()
        if (m != null && m.pkg == pkg) {
            val r = Classifier.classify("${m.title} ${m.artist}", channel = m.artist)
            return !counts(r, Store.prefs)
        }
        return false
    }

    /** BACK, then check again: a first BACK may only close the comments. Stops the moment you are in another app. */
    private fun closeOffender(pkg: String, attempt: Int) {
        if (frontPkg() != pkg) return
        Store.scope.launch {
            val again = stillOffending(pkg)
            handler.post {
                // re-check the front app right before acting
                if (again && frontPkg() == pkg) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    if (attempt < 2) handler.postDelayed({ closeOffender(pkg, attempt + 1) }, 380)
                }
            }
        }
    }

    private fun closeIt() {
        val pkg = lastPkg
        hideBlock()
        closeOffender(pkg, 0)
    }

    private val blockAutoHide = Runnable { hideBlock() }

    private fun chip(text: String, filled: Boolean, onClick: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = 14f
        t.typeface = Typeface.DEFAULT_BOLD
        t.setTextColor(if (filled) Color.WHITE else 0xCCFFFFFF.toInt())
        t.setPadding(dp(18), dp(10), dp(18), dp(10))
        t.minHeight = dp(48)
        t.minWidth = dp(56)
        t.gravity = Gravity.CENTER
        if (filled) {
            val bg = GradientDrawable()
            bg.cornerRadius = dp(20).toFloat()
            bg.setColor(0xFF3F7D72.toInt())
            t.background = bg
        }
        t.setOnClickListener { onClick() }
        return t
    }

    private fun showBlock(
        reason: String, heading: String, action: String?, dismissable: Boolean = true, onAction: () -> Unit
    ) {
        if (blockView != null) return
        hidePill()
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(20), dp(18), dp(16), dp(12))
        val bg = GradientDrawable()
        bg.cornerRadius = dp(26).toFloat()
        bg.setColor(0xF20F1C1A.toInt())
        bg.setStroke(dp(1), 0x33FFFFFF)
        card.background = bg

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val dot = View(this)
        val dotBg = GradientDrawable()
        dotBg.shape = GradientDrawable.OVAL
        dotBg.setColor(0xFFE3968B.toInt())
        dot.background = dotBg
        head.addView(dot, LinearLayout.LayoutParams(dp(10), dp(10)))
        val title = TextView(this)
        title.text = heading
        title.textSize = 17f
        title.setTextColor(Color.WHITE)
        title.typeface = Typeface.DEFAULT_BOLD
        title.setPadding(dp(10), 0, 0, 0)
        head.addView(title)

        val msg = TextView(this)
        msg.text = reason
        msg.textSize = 14f
        msg.setLineSpacing(0f, 1.15f)
        msg.setTextColor(0xCCFFFFFF.toInt())
        msg.setPadding(0, dp(8), dp(4), dp(10))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        if (dismissable) row.addView(chip("OK", false) { hideBlock() })
        row.addView(chip("Close it", action == null) { closeIt() })
        if (action != null) row.addView(chip(action, true) { hideBlock(); onAction() })

        card.addView(head)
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
        lp.y = dp(88)
        card.alpha = 0f
        card.translationY = dp(24).toFloat()
        try {
            wm.addView(card, lp)
            blockView = card
            card.animate().alpha(1f).translationY(0f).setDuration(240).start()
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
        focusLock.stop()
        coach.stop()
        hidePill()
        hideBlock()
        super.onDestroy()
    }
}
