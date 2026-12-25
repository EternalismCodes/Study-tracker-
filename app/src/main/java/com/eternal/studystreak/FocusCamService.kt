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
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.view.Display
import android.view.Surface
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Attention check during a focus session: at random moments it looks at ONE front-camera frame, on the phone,
 * and throws it away. Nothing is saved or sent. Looking away three times in a row (now, +5 s, +2 s) costs XP.
 */
class FocusCamService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null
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
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Focus camera check", NotificationManager.IMPORTANCE_LOW))
            val n: Notification = Notification.Builder(this, CHANNEL)
                .setContentTitle("Focus camera check is on")
                .setContentText("One frame at random moments, checked on your phone and discarded.")
                .setSmallIcon(applicationInfo.icon)
                .setOngoing(true)
                .build()
            val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0
            ServiceCompat.startForeground(this, NOTIF_ID, n, type)
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (loop?.isActive != true) loop = scope.launch { run() }
        return START_NOT_STICKY
    }

    private suspend fun run() {
        while (Focus.active() && Store.prefs.focusCamera && Store.prefs.trackingOn) {
            var wait = Random.nextLong(45_000L, 300_000L)
            // wake now and then so the service ends soon after the session does
            while (wait > 0 && Focus.active() && Store.prefs.focusCamera) {
                delay(minOf(wait, 5_000L))
                wait -= 5_000L
            }
            if (!Focus.studyingNow()) continue
            if (look() != true) continue
            delay(5_000L)
            if (!Focus.studyingNow() || look() != true) continue
            delay(2_000L)
            if (!Focus.studyingNow() || look() != true) continue
            Xp.penalty(PENALTY_XP)
            Attention.alert?.invoke(PENALTY_XP)
        }
        stopSelf()
    }

    /** true = looking away, false = attentive, null = could not tell (camera busy, too dark). */
    private suspend fun look(): Boolean? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            withTimeoutOrNull(8_000L) { captureAndJudge() }
        } catch (e: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun captureAndJudge(): Boolean? {
        val cm = getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
        } ?: return null
        val chars = cm.getCameraCharacteristics(id)
        val size = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(ImageFormat.YUV_420_888)
            ?.minByOrNull { kotlin.math.abs(it.width * it.height - 640 * 480) } ?: return null
        val thread = HandlerThread("focus-cam").apply { start() }
        val handler = Handler(thread.looper)
        val reader = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 3)
        val frame = CompletableDeferred<Image?>()
        var device: CameraDevice? = null
        var image: Image? = null
        try {
            var count = 0
            reader.setOnImageAvailableListener({ r ->
                val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                // skip the first frames while exposure settles
                if (++count < 8 || !frame.complete(img)) img.close()
            }, handler)
            cm.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    device = camera
                    try {
                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(listOf(reader.surface), object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(session: CameraCaptureSession) {
                                try {
                                    val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                                    req.addTarget(reader.surface)
                                    req.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                                    session.setRepeatingRequest(req.build(), null, handler)
                                } catch (e: Exception) {
                                    frame.complete(null)
                                }
                            }

                            override fun onConfigureFailed(session: CameraCaptureSession) {
                                frame.complete(null)
                            }
                        }, handler)
                    } catch (e: Exception) {
                        frame.complete(null)
                    }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    frame.complete(null)
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    frame.complete(null)
                }
            }, handler)
            val img = frame.await() ?: return null
            image = img
            if (brightness(img) < 35) return null
            return judge(img, rotation(chars))
        } finally {
            image?.close()
            device?.close()
            reader.close()
            thread.quitSafely()
        }
    }

    private fun brightness(img: Image): Int {
        val y = img.planes[0].buffer.duplicate()
        var sum = 0L
        var n = 0
        var i = 0
        while (i < y.limit()) {
            sum += y.get(i).toInt() and 0xFF
            n++
            i += 97
        }
        return if (n == 0) 0 else (sum / n).toInt()
    }

    private fun rotation(chars: CameraCharacteristics): Int {
        val sensor = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 270
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val degrees = when (display?.rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        return (sensor + degrees) % 360
    }

    private fun judge(img: Image, first: Int): Boolean {
        // if no face at the expected angle, try the others before calling it "not there"
        var face: Face? = null
        for (turn in intArrayOf(0, 180, 90, 270)) {
            val input = InputImage.fromMediaImage(img, (first + turn) % 360)
            face = Tasks.await(detector.process(input), 3, TimeUnit.SECONDS)
                .maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
            if (face != null) break
        }
        val f = face ?: return true
        val left = f.leftEyeOpenProbability
        val right = f.rightEyeOpenProbability
        val eyesHidden = left != null && right != null && left < 0.15f && right < 0.15f
        // looking down at the screen or a book is normal, so downward tilt gets more slack
        return eyesHidden || kotlin.math.abs(f.headEulerAngleY) > 35f ||
            f.headEulerAngleX > 28f || f.headEulerAngleX < -40f
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "focus_cam"
        private const val NOTIF_ID = 42
        const val PENALTY_XP = 10

        /** Android only lets a camera service start while the app is on screen. */
        fun start(c: Context) {
            if (!Store.prefs.focusCamera || !Focus.active() || Store.prefs.focusUltra != 0) return
            if (ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
            try {
                ContextCompat.startForegroundService(c, Intent(c, FocusCamService::class.java))
            } catch (e: Exception) {
                // the app left the screen; it starts the next time StudyStreak is opened
            }
        }
    }
}

/** Set by the accessibility service, which can draw over other apps. */
object Attention {
    @Volatile var alert: ((Int) -> Unit)? = null
}
