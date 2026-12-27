package com.eternal.studystreak

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.MotionEvent
import android.view.TextureView
import android.view.ViewConfiguration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * The island on screen. Swipe sideways to turn it, tap a tile to ask what it is. It draws 30 frames a second
 * while visible and nothing at all otherwise, so it costs no battery in the background.
 */
class IslandSurface(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    val gl = IslandGl(context.assets)
    var onPick: (Tile?) -> Unit = {}
    /** False while something else covers the island. */
    @Volatile var live = true
    private var thread: RenderThread? = null
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var turning = false
    private var velocity = 0.0016f
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(s: SurfaceTexture, width: Int, height: Int) {
        thread = RenderThread(s, width, height).also { it.start() }
    }

    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, width: Int, height: Int) {
        thread?.resize(width, height)
    }

    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean {
        thread?.finish(s)
        thread = null
        return false // the render thread releases it once it has stopped drawing
    }

    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                lastX = e.x
                turning = false
                velocity = 0f
            }
            MotionEvent.ACTION_MOVE -> {
                if (!turning && abs(e.x - downX) > slop && abs(e.x - downX) > abs(e.y - downY)) {
                    turning = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (turning) {
                    velocity = (lastX - e.x) / width * 3.5f
                    gl.yaw += velocity
                }
                lastX = e.x
            }
            MotionEvent.ACTION_UP -> {
                if (!turning && abs(e.x - downX) < slop && abs(e.y - downY) < slop) {
                    performClick()
                    onPick(gl.pick(e.x, e.y))
                }
                turning = false
            }
            MotionEvent.ACTION_CANCEL -> turning = false
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private inner class RenderThread(private val surface: SurfaceTexture, private var w: Int, private var h: Int) {
        private val thread = HandlerThread("island")
        private lateinit var handler: Handler
        private var display = EGL14.EGL_NO_DISPLAY
        private var context = EGL14.EGL_NO_CONTEXT
        private var window = EGL14.EGL_NO_SURFACE
        private var started = 0L

        private val frame = object : Runnable {
            override fun run() {
                if (window == EGL14.EGL_NO_SURFACE) return
                val begin = SystemClock.uptimeMillis()
                if (live && isShown && windowVisibility == VISIBLE) {
                    // a flick carries on and slows into a gentle drift
                    if (!turning) {
                        velocity += (0.0016f - velocity) * 0.05f
                        gl.yaw += velocity
                    }
                    try {
                        gl.resize(w, h)
                        gl.draw((begin - started) / 1000f)
                        EGL14.eglSwapBuffers(display, window)
                    } catch (e: Exception) {
                        return // a broken GPU driver must not take the app down
                    }
                }
                handler.postDelayed(this, maxOf(4L, 33L - (SystemClock.uptimeMillis() - begin)))
            }
        }

        fun start() {
            thread.start()
            handler = Handler(thread.looper)
            handler.post {
                try {
                    setup()
                    gl.create()
                    started = SystemClock.uptimeMillis()
                    frame.run()
                } catch (e: Exception) {
                    android.util.Log.w("StudyStreak", "island could not be drawn", e)
                }
            }
        }

        fun resize(width: Int, height: Int) {
            handler.post {
                w = width
                h = height
            }
        }

        fun finish(s: SurfaceTexture) {
            handler.post {
                handler.removeCallbacksAndMessages(null)
                if (display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window)
                    if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                }
                window = EGL14.EGL_NO_SURFACE
                s.release()
                thread.quitSafely()
            }
        }

        private fun setup() {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1))
            fun config(samples: Int): EGLConfig? {
                val wanted = intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, 0x40, // OpenGL ES 3
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 16,
                    EGL14.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL14.EGL_SAMPLES, samples,
                    EGL14.EGL_NONE
                )
                val out = arrayOfNulls<EGLConfig>(1)
                val n = IntArray(1)
                EGL14.eglChooseConfig(display, wanted, 0, out, 0, 1, n, 0)
                return if (n[0] > 0) out[0] else null
            }
            val chosen = config(4) ?: config(0) ?: error("no usable EGL config")
            context = EGL14.eglCreateContext(
                display, chosen, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0
            )
            window = EGL14.eglCreateWindowSurface(display, chosen, surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(EGL14.eglMakeCurrent(display, window, window, context))
        }
    }
}

@Composable
fun Island3D(scene: Scene, modifier: Modifier = Modifier, live: Boolean = true, onPick: (Tile?) -> Unit) {
    val pick by rememberUpdatedState(onPick)
    val dark = C.dark
    AndroidView(
        factory = { IslandSurface(it) },
        modifier = modifier.semantics { contentDescription = "Your study island. Swipe to turn it, tap a tile." },
        update = { v ->
            v.gl.scene = scene
            v.gl.dark = dark
            v.live = live
            v.onPick = { pick(it) }
        }
    )
}

/** The chapters as land, newest trouble first. Refreshes when new study time arrives. */
@Composable
fun rememberLands(tick: Long): List<Land> {
    val lands by produceState(emptyList<Land>(), tick / 60_000_000_000L) {
        value = withContext(Dispatchers.IO) { IslandData.lands() }
    }
    return lands
}

fun describe(t: Tile, streak: Int): String {
    val land = t.land
    if (t.centre) return "Your keep. It grows with your streak: $streak day${if (streak == 1) "" else "s"}."
    if (land == null) return "Open land. Study a new chapter to build here."
    val state = when {
        !land.sinking && land.dueIn <= 0 -> "revise today to keep it dry"
        !land.sinking -> "safe for ${land.dueIn} more day${if (land.dueIn == 1) "" else "s"}"
        land.health <= 0.05f -> "under water. Revise it to raise it"
        else -> "sinking. A few minutes of revision raises it"
    }
    return "${land.chapter} (${land.subject}): $state."
}

/** The island full screen, with every chapter listed underneath. */
@Composable
fun IslandPage(tick: Long, streak: Int, onBack: () -> Unit) {
    val lands = rememberLands(tick)
    val scene = remember(lands, streak) { IslandScene.build(lands, streak) }
    var said by remember { mutableStateOf("") }
    LaunchedEffect(said) {
        if (said.isNotEmpty()) {
            kotlinx.coroutines.delay(6000)
            said = ""
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = C.Ink) }
                Spacer(Modifier.width(4.dp))
                Text("Your island", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = C.Ink)
            }
        }
        item {
            Column {
                Island3D(scene, Modifier.fillMaxWidth().aspectRatio(0.9f)) { t -> said = t?.let { describe(it, streak) } ?: "" }
                Text(said.ifEmpty { "Tap a tile to see what lives there." }, fontSize = 13.sp, color = C.Muted)
                Spacer(Modifier.height(4.dp))
            }
        }
        if (lands.isEmpty()) {
            item {
                Pop(Modifier.fillMaxWidth()) {
                    Text("No chapters yet", fontWeight = FontWeight.Bold)
                    Text(
                        if (Store.prefs.myClass == 0) "Set your class in Settings, then study a chapter to raise land."
                        else "Study a chapter for two minutes and it rises here.",
                        fontSize = 13.sp
                    )
                }
            }
        }
        items(lands.sortedBy { it.health * 1000 + it.dueIn }) { l ->
            Pop(Modifier.fillMaxWidth(), color = if (l.sinking) C.Rose else C.Card) {
                Text(l.chapter, fontWeight = FontWeight.Bold)
                Text(
                    "Class ${l.cls} ${l.subject}  |  last studied ${if (l.daysAgo == 0) "today" else "${l.daysAgo} d ago"}  |  " +
                        when {
                            l.health <= 0.05f -> "under water"
                            l.sinking -> "${(l.health * 100).toInt()}% above water"
                            l.dueIn <= 0 -> "revise today"
                            else -> "dry for ${l.dueIn} d"
                        },
                    fontSize = 12.sp
                )
            }
        }
    }
}
