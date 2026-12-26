package com.moh3n.rocketmonitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class OverlayService : Service() {

    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private var task: ScheduledFuture<*>? = null
    private var tv: TextView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var lastColor = 0
    private var receiverOn = false

    private val prefs: SharedPreferences by lazy { Cfg.prefs(this) }
    private val wm: WindowManager by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }

    private val prefListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> ui.post { applyConfig() } }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_OFF) stopPolling() else startPolling()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        addOverlay()
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, f, RECEIVER_NOT_EXPORTED)
        else registerReceiver(screenReceiver, f)
        receiverOn = true
        if ((getSystemService(POWER_SERVICE) as PowerManager).isInteractive) startPolling()
    }

    override fun onDestroy() {
        stopPolling()
        worker.shutdownNow()
        try { prefs.unregisterOnSharedPreferenceChangeListener(prefListener) } catch (_: Exception) {}
        if (receiverOn) try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        tv?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        tv = null
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        ui.post { applyConfig() }
    }

    private fun startAsForeground() {
        val ch = "rocket_monitor"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(ch, "RocketMonitor", NotificationManager.IMPORTANCE_MIN)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, ch)
            .setSmallIcon(R.drawable.ic_rocket)
            .setContentTitle("RocketMonitor is running")
            .setContentText("Tap to open settings")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun addOverlay() {
        val t = TextView(this).apply {
            text = "--"
            setTextColor(GRAY)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = false
            setShadowLayer(3f, 0f, 1f, 0xCC000000.toInt())
        }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            statusBarHeight(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        p.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            p.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        tv = t
        lp = p
        applyConfig()
        wm.addView(t, p)
    }

    private fun applyConfig() {
        val t = tv ?: return
        val p = lp ?: return
        p.x = dp(prefs.getInt("x", 88))
        p.y = dp(prefs.getInt("y", 0))
        p.height = statusBarHeight()
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, prefs.getInt("size", 14).toFloat())
        try { wm.updateViewLayout(t, p) } catch (_: Exception) {}
        if (task != null) startPolling()
    }

    private fun startPolling() {
        stopPolling()
        val sec = prefs.getInt("interval", 2).coerceIn(1, 10).toLong()
        task = try {
            worker.scheduleWithFixedDelay({ measure() }, 0, sec, TimeUnit.SECONDS)
        } catch (_: Exception) { null }
    }

    private fun stopPolling() {
        task?.cancel(false)
        task = null
    }

    private fun measure() {
        var host = prefs.getString("host", "8.8.8.8") ?: "8.8.8.8"
        if (!Cfg.validHost(host)) host = "8.8.8.8"
        val ms = pingCmd(host) ?: tcpPing(host)
        ui.post { show(ms) }
    }

    private fun pingCmd(host: String): Int? = try {
        val pr = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "2", host)
            .redirectErrorStream(true).start()
        val out = pr.inputStream.bufferedReader().readText()
        if (!pr.waitFor(4, TimeUnit.SECONDS)) pr.destroy()
        Regex("time[=<]([0-9.]+)").find(out)?.groupValues?.get(1)?.toFloatOrNull()?.roundToInt()
    } catch (_: Exception) { null }

    private fun tcpPing(host: String): Int? = try {
        val start = System.nanoTime()
        Socket().use { it.connect(InetSocketAddress(host, 443), 2000) }
        ((System.nanoTime() - start) / 1_000_000L).toInt()
    } catch (_: Exception) { null }

    private fun show(ms: Int?) {
        val t = tv ?: return
        val green = prefs.getString("t1", "100")?.toIntOrNull() ?: 100
        val amber = prefs.getString("t2", "300")?.toIntOrNull() ?: 300
        val color = when {
            ms == null -> GRAY
            ms < green -> GREEN
            ms < amber -> AMBER
            else -> RED
        }
        t.text = ms?.toString() ?: "--"
        t.setTextColor(color)
        if (color != lastColor) {
            lastColor = color
            t.alpha = 0.25f
            t.animate().alpha(1f).setDuration(350).start()
        }
    }

    companion object {
        private val GREEN = 0xFF3DDC84.toInt()
        private val AMBER = 0xFFFFB300.toInt()
        private val RED = 0xFFFF5252.toInt()
        private val GRAY = 0xFF8A8F98.toInt()
    }
}
