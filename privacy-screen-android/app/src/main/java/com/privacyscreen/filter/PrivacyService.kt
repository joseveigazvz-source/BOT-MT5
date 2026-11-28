package com.privacyscreen.filter

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.TileService
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService

/**
 * Servicio en primer plano que mantiene el filtro dibujado encima de todas las apps
 * y, si está activado, el modo guardián con la cámara frontal.
 */
class PrivacyService : LifecycleService(), SharedPreferences.OnSharedPreferenceChangeListener {

    companion object {
        private const val TAG = "PrivacyService"
        private const val CHANNEL_ID = "privacy_filter"
        private const val NOTIF_ID = 42

        @Volatile
        var isRunning = false
            private set

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, PrivacyService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PrivacyService::class.java))
        }

        fun refreshTile(context: Context) {
            try {
                TileService.requestListeningState(context, ComponentName(context, PrivacyTileService::class.java))
            } catch (_: Exception) { }
        }
    }

    private lateinit var prefs: SharedPreferences
    private lateinit var windowManager: WindowManager
    private var filterView: PrivacyFilterView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var guard: FaceGuard? = null
    private var cameraTypeActive = false

    private val passThroughFlags =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

    private val blockingFlags =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs.get(this)
        windowManager = getSystemService(WindowManager::class.java)
        createChannel()
        isRunning = true
        prefs.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (!Settings.canDrawOverlays(this)) {
            goForeground(false)
            stopSelf()
            return START_NOT_STICKY
        }
        goForeground(wantsGuard())
        attachOverlay()
        applySettings()
        updateGuard()
        prefs.edit().putBoolean(Prefs.KEY_RUNNING, true).apply()
        refreshTile(this)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        guard?.stop()
        guard = null
        filterView?.let { try { windowManager.removeView(it) } catch (_: Exception) { } }
        filterView = null
        isRunning = false
        prefs.edit().putBoolean(Prefs.KEY_RUNNING, false).apply()
        refreshTile(this)
        super.onDestroy()
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
        when (key) {
            Prefs.KEY_INTENSITY, Prefs.KEY_PATTERN, Prefs.KEY_DENSITY -> applySettings()
            Prefs.KEY_GUARD, Prefs.KEY_GUARD_EMPTY -> updateGuard()
        }
    }

    // ---------- Capa superpuesta ----------

    /**
     * Android 12+ solo deja pasar los toques a través de una capa si su opacidad es <= 0.8.
     * Por eso la ventana se limita a ese valor mientras el filtro es "transparente al tacto".
     */
    private fun passThroughAlpha(): Float {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val max = getSystemService(InputManager::class.java)?.maximumObscuringOpacityForTouch ?: 0.8f
            (max - 0.01f).coerceIn(0.1f, 1f)
        } else {
            0.9f
        }
    }

    private fun attachOverlay() {
        if (filterView != null) return
        val view = PrivacyFilterView(this)
        view.setOnClickListener {
            if (view.blackout) {
                guard?.snooze(10_000L)
                setBlackout(false, "")
            }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            passThroughFlags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = passThroughAlpha()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        try {
            windowManager.addView(view, lp)
            filterView = view
            layoutParams = lp
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo mostrar el filtro", e)
            stopSelf()
        }
    }

    private fun applySettings() {
        val view = filterView ?: return
        view.intensity = prefs.getInt(Prefs.KEY_INTENSITY, Prefs.DEFAULT_INTENSITY) / 100f
        view.pattern = prefs.getInt(Prefs.KEY_PATTERN, Prefs.DEFAULT_PATTERN)
        view.period = prefs.getInt(Prefs.KEY_DENSITY, Prefs.DEFAULT_DENSITY)
    }

    private fun setBlackout(on: Boolean, message: String) {
        val view = filterView ?: return
        val lp = layoutParams ?: return
        view.blackoutMessage = message
        if (view.blackout == on) return
        view.blackout = on
        if (on) {
            lp.flags = blockingFlags   // captura los toques para poder "tocar para continuar"
            lp.alpha = 1f              // negro total
        } else {
            lp.flags = passThroughFlags
            lp.alpha = passThroughAlpha()
        }
        try { windowManager.updateViewLayout(view, lp) } catch (_: Exception) { }
    }

    // ---------- Modo guardián ----------

    private fun hasCamera() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun wantsGuard() = prefs.getBoolean(Prefs.KEY_GUARD, false) && hasCamera()

    private fun updateGuard() {
        if (filterView == null) return
        val want = wantsGuard()
        if (want && guard == null) {
            if (!cameraTypeActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (!goForeground(true)) {
                    Toast.makeText(this, "Abre la app para activar el modo guardián", Toast.LENGTH_LONG).show()
                    return
                }
            }
            guard = FaceGuard(this, this) { on, msg -> setBlackout(on, msg) }.also { it.start() }
        } else if (!want && guard != null) {
            guard?.stop()
            guard = null
            setBlackout(false, "")
            goForeground(false)
        }
        guard?.hideWhenEmpty = prefs.getBoolean(Prefs.KEY_GUARD_EMPTY, false)
    }

    // ---------- Primer plano / notificación ----------

    /** @return true si se ha podido incluir el uso de la cámara. */
    private fun goForeground(camera: Boolean): Boolean {
        fun typeFor(cam: Boolean): Int {
            var type = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
            if (cam && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            return type
        }
        if (camera) {
            try {
                ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(true), typeFor(true))
                cameraTypeActive = true
                return true
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo usar la cámara en segundo plano", e)
            }
        }
        ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(false), typeFor(false))
        cameraTypeActive = false
        return false
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, "Filtro de privacidad", NotificationManager.IMPORTANCE_LOW)
        channel.setShowBadge(false)
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(guardOn: Boolean) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("Filtro de privacidad activo")
            .setContentText(if (guardOn) "Modo guardián vigilando la cámara frontal" else "Toca para ajustar el filtro")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0, Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            )
            .addAction(
                0, "Desactivar",
                PendingIntent.getBroadcast(
                    this, 1, Intent(this, StopReceiver::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            )
            .build()
}
