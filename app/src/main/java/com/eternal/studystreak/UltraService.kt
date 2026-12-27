package com.eternal.studystreak

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.view.Display
import android.view.Surface
import android.widget.Toast
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Ultra focus: the front camera stays open for the whole session and one frame a second is checked on the phone,
 * then dropped. Also speaks the reminders and, in paper-book mode, books the study time itself.
 */
class UltraService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null
    private var tts: TextToSpeech? = null
    private var thread: HandlerThread? = null
    private var reader: ImageReader? = null
    private var device: CameraDevice? = null
    private var rotationBase = 270
    private var lastFrame = 0L
    private var session: CameraCaptureSession? = null
    private var request: CaptureRequest? = null
    private var camHandler: Handler? = null
    private var streaming = false
    @Volatile private var sight: Sight? = null
    @Volatile private var sightAt = 0L
    private val detector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setMinFaceSize(0.15f)
                .build()
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Ultra focus", NotificationManager.IMPORTANCE_LOW))
            val n: Notification = Notification.Builder(this, CHANNEL)
                .setContentTitle("Ultra focus is watching")
                .setContentText("Frames are checked on your phone and never saved.")
                .setSmallIcon(applicationInfo.icon)
                .setOngoing(true)
                .build()
            val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0
            ServiceCompat.startForeground(this, NOTIF_ID, n, type)
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (loop?.isActive != true) {
            Ultra.reset()
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.getDefault()
                    Ultra.speak?.invoke(
                        if (Store.prefs.focusUltra == Ultra.PAPER) "Sit on a chair and look at your book."
                        else "Sit on a chair and look at the screen."
                    )
                }
            }
            Ultra.speak = { line -> tts?.speak(line, TextToSpeech.QUEUE_FLUSH, null, "ultra") }
            openCamera()
            loop = scope.launch { watch() }
        }
        return START_NOT_STICKY
    }

    private suspend fun watch() {
        val power = getSystemService(PowerManager::class.java)
        var bookSec = 0
        var lastStep = SystemClock.elapsedRealtime()
        delay(2000L) // let the voice and camera start
        while (scope.isActive && Focus.active() && Store.prefs.focusUltra != 0 && Store.prefs.trackingOn) {
            delay(1000L)
            val now = SystemClock.elapsedRealtime()
            val step = ((now - lastStep) / 1000L).toInt().coerceIn(0, 5)
            lastStep = now
            val mode = Store.prefs.focusUltra
            val working = Focus.working()
            val judged = working && power.isInteractive
            stream(judged)
            val s = sight
            // a camera that stopped delivering frames must not read as "you left"
            if (judged && s != null && now - sightAt < 4000L) Ultra.feed(s, mode) else Ultra.rest()

            if (mode == Ultra.PAPER) {
                val here = AppVisible.now
                Focus.beat(if (!here) Beat.IDLE else if (working && Ultra.attentive) Beat.RUN else Beat.HOLD)
                if (here && working && Ultra.attentive) bookSec += step
                if (bookSec >= 15) {
                    book(bookSec)
                    bookSec = 0
                }
            }
            // on screen mode the focus lock ends the session and shows the reward
            if (mode == Ultra.PAPER) Focus.finishIfDone()
        }
        if (bookSec > 0) book(bookSec)
        val reason = Ultra.endedBecause
        if (reason.isNotBlank()) {
            Handler(mainLooper).post {
                val host = Overlays.host
                val message = "Ultra focus ended: $reason"
                if (host != null) Overlays.say(host, message) else Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        }
        stopSelf()
    }

    /** Paper studying is invisible to the tracker, so it is recorded here. */
    private fun book(secs: Int) {
        val p = Store.prefs
        val db = Store.db
        val day = LocalDate.now().toString()
        val goal = p.goalMin
        val met = (db.allDaily()[day]?.studySec ?: 0) >= goal * 60
        Xp.balance() // opens the wallet before this time is added
        db.addSeconds(day, secs, 0, goal)
        if (met) p.xpBonusSec = p.xpBonusSec + secs
        p.focusStudiedSec = p.focusStudiedSec + secs
        db.addLog(day, "Book", packageName, "Paper book", "STUDY", "camera", secs, 90)
        db.segTouch(day, System.currentTimeMillis(), secs, "Book", "Paper book", "", "")
        Store.bump()
    }

    @SuppressLint("MissingPermission")
    private fun openCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        try {
            val cm = getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
            } ?: return
            val chars = cm.getCameraCharacteristics(id)
            rotationBase = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 270
            val size = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(ImageFormat.YUV_420_888)
                ?.minByOrNull { kotlin.math.abs(it.width * it.height - 480 * 360) } ?: return
            val t = HandlerThread("ultra-cam").apply { start() }
            thread = t
            val handler = Handler(t.looper)
            camHandler = handler
            val r = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2)
            reader = r
            r.setOnImageAvailableListener({ source -> onFrame(source) }, handler)
            cm.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    device = camera
                    try {
                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(listOf(r.surface), object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(configured: CameraCaptureSession) {
                                try {
                                    val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                                    req.addTarget(r.surface)
                                    req.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                                    // the slowest frame rate the sensor offers: a frame a second is all that is read
                                    chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                                        ?.minWithOrNull(compareBy({ it.upper }, { it.lower }))
                                        ?.let { req.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                                    request = req.build()
                                    session = configured
                                    configured.setRepeatingRequest(req.build(), null, handler)
                                    streaming = true
                                } catch (e: Exception) {
                                    // camera taken away
                                }
                            }

                            override fun onConfigureFailed(session: CameraCaptureSession) {}
                        }, handler)
                    } catch (e: Exception) {
                        camera.close()
                    }
                }

                override fun onDisconnected(camera: CameraDevice) = camera.close()

                override fun onError(camera: CameraDevice, error: Int) = camera.close()
            }, handler)
        } catch (e: Exception) {
            // no camera: the session runs without judging
        }
    }

    /** Stops the sensor in breaks and while the screen is off. */
    private fun stream(on: Boolean) {
        val s = session ?: return
        val r = request ?: return
        if (on == streaming) return
        try {
            if (on) s.setRepeatingRequest(r, null, camHandler) else s.stopRepeating()
            streaming = on
        } catch (e: Exception) {
            // camera taken away
        }
    }

    private fun onFrame(source: ImageReader) {
        val img = source.acquireLatestImage() ?: return
        try {
            val now = SystemClock.elapsedRealtime()
            // half the work while everything is fine
            val gap = if (Ultra.phase == UltraPhase.WATCHING && Ultra.attentive) 2000L else 900L
            if (now - lastFrame < gap) return
            lastFrame = now
            val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            val degrees = when (display?.rotation) {
                Surface.ROTATION_90 -> 90
                Surface.ROTATION_180 -> 180
                Surface.ROTATION_270 -> 270
                else -> 0
            }
            val input = InputImage.fromMediaImage(img, (rotationBase + degrees) % 360)
            val face = Tasks.await(detector.process(input), 2, TimeUnit.SECONDS)
                .maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
            sight = if (face == null) Sight(false) else {
                val l = face.leftEyeOpenProbability
                val r = face.rightEyeOpenProbability
                // lids drop when reading a book below the phone, so paper mode needs them almost fully shut
                val limit = if (Store.prefs.focusUltra == Ultra.PAPER) 0.04f else 0.15f
                Sight(true, face.headEulerAngleY, face.headEulerAngleX, l != null && r != null && l < limit && r < limit)
            }
            sightAt = now
        } catch (e: Exception) {
            // one bad frame
        } finally {
            img.close()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        device?.close()
        reader?.close()
        thread?.quitSafely()
        Ultra.speak = null
        val voice = tts
        tts = null
        // let a closing sentence finish
        Handler(mainLooper).postDelayed({ voice?.shutdown() }, 4000L)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "focus_ultra"
        private const val NOTIF_ID = 43

        fun start(c: Context) {
            if (Store.prefs.focusUltra == 0 || !Focus.active()) return
            if (ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
            try {
                ContextCompat.startForegroundService(c, Intent(c, UltraService::class.java))
            } catch (e: Exception) {
                // starts the next time the app is on screen
            }
        }
    }
}
