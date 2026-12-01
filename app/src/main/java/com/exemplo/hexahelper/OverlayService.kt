package com.exemplo.hexahelper

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import androidx.core.app.ServiceCompat

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private var button: Button? = null
    private var hintView: HintView? = null
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private val handler = Handler(Looper.getMainLooper())

    private var hintsOn = false
    private var busy = false
    private var lastFrame: Bitmap? = null
    private var lastFrameTime = 0L
    private var w = 0
    private var h = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || projection != null) return START_NOT_STICKY
        ServiceCompat.startForeground(
            this, 1, buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        )
        startCapture(intent)
        addOverlays()
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun startCapture(intent: Intent) {
        val code = intent.getIntExtra("code", 0)
        val data = intent.getParcelableExtra<Intent>("data") ?: run { stopSelf(); return }
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = mpm.getMediaProjection(code, data)
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, handler)
        projection = mp

        val metrics = DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(metrics)
        w = metrics.widthPixels
        h = metrics.heightPixels

        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        r.setOnImageAvailableListener({ rd ->
            val image = rd.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val now = SystemClock.uptimeMillis()
                if (now - lastFrameTime > 400) {
                    lastFrame = toBitmap(image)
                    lastFrameTime = now
                }
            } finally {
                image.close()
            }
        }, handler)
        reader = r
        display = mp.createVirtualDisplay(
            "hexahelper", w, h, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null
        )
    }

    private fun toBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val rowPadding = plane.rowStride - plane.pixelStride * w
        val wide = Bitmap.createBitmap(w + rowPadding / plane.pixelStride, h, Bitmap.Config.ARGB_8888)
        wide.copyPixelsFromBuffer(plane.buffer)
        return Bitmap.createBitmap(wide, 0, 0, w, h)
    }

    private fun addOverlays() {
        val hv = HintView(this)
        wm.addView(
            hv,
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
        )
        hintView = hv

        val b = Button(this).apply {
            text = "Dicas: OFF"
            setOnClickListener { toggle() }
            setOnLongClickListener { stopSelf(); true }
        }
        wm.addView(
            b,
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                y = 200
            }
        )
        button = b
    }

    private fun toggle() {
        hintsOn = !hintsOn
        button?.text = if (hintsOn) "Dicas: ON" else "Dicas: OFF"
        if (hintsOn) {
            handler.post(loop)
        } else {
            handler.removeCallbacks(loop)
            hintView?.show(null)
        }
    }

    private val loop = object : Runnable {
        override fun run() {
            if (!hintsOn) return
            analyze()
            handler.postDelayed(this, 10000)
        }
    }

    private fun analyze() {
        val frame = lastFrame ?: return
        if (busy) return
        busy = true
        val key = getSharedPreferences("hexahelper", MODE_PRIVATE).getString("api_key", "") ?: ""
        Thread {
            val hint = BoardAnalyzer.analyze(frame, key)
            handler.post {
                busy = false
                if (hintsOn) hintView?.show(hint)
            }
        }.start()
    }

    private fun buildNotification(): Notification {
        val channelId = "hexahelper"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channelId, "HexaHelper", NotificationManager.IMPORTANCE_LOW)
        )
        return Notification.Builder(this, channelId)
            .setContentTitle("HexaHelper ativo")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        hintView?.let { wm.removeView(it) }
        button?.let { wm.removeView(it) }
        display?.release()
        reader?.close()
        projection?.stop()
        super.onDestroy()
    }
}
