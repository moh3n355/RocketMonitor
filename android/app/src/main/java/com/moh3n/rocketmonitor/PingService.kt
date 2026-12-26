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
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class PingService : Service() {

    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private var task: ScheduledFuture<*>? = null
    private var screenOn = false
    private var deleteOn = false
    private var lastKey = ""
    private var lastNotif: Notification? = null
    private var lastMs: Float? = null
    private var mode = CONNECTING

    private val prefs: SharedPreferences by lazy { Cfg.prefs(this) }
    private val nm: NotificationManager by lazy { getSystemService(NotificationManager::class.java) }
    private val cm: ConnectivityManager by lazy { getSystemService(ConnectivityManager::class.java) }

    private val prefListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            ui.post { update(); if (task != null) startPolling() }
        }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_OFF) stopPolling() else startPolling()
        }
    }

    private val deleteReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            lastNotif?.let { nm.notify(ID, it) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onCreate() {
        super.onCreate()
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "RocketMonitor", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        val n = build()
        lastNotif = n
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID, n)
        }
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        register(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        })
        register(deleteReceiver, IntentFilter(DELETE_ACTION))
        deleteOn = true
        if ((getSystemService(POWER_SERVICE) as PowerManager).isInteractive) startPolling()
    }

    override fun onDestroy() {
        stopPolling()
        worker.shutdownNow()
        try { prefs.unregisterOnSharedPreferenceChangeListener(prefListener) } catch (_: Exception) {}
        if (deleteOn) {
            try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
            try { unregisterReceiver(deleteReceiver) } catch (_: Exception) {}
        }
        super.onDestroy()
    }

    private fun register(r: BroadcastReceiver, f: IntentFilter) {
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, RECEIVER_NOT_EXPORTED)
        else registerReceiver(r, f)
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

    private fun host(): String {
        val h = prefs.getString("host", "8.8.8.8") ?: "8.8.8.8"
        return if (Cfg.validHost(h)) h else "8.8.8.8"
    }

    private fun measure() {
        val h = host()
        val ms = pingCmd(h) ?: tcpPing(h)
        val m = when {
            ms != null -> VALUE
            vpnUp() -> VPN
            else -> OFFLINE
        }
        ui.post { lastMs = ms; mode = m; update() }
    }

    private fun vpnUp(): Boolean {
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun pingCmd(host: String): Float? = try {
        val pr = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "2", host)
            .redirectErrorStream(true).start()
        val out = pr.inputStream.bufferedReader().readText()
        if (!pr.waitFor(4, TimeUnit.SECONDS)) pr.destroy()
        Regex("time[=<]([0-9.]+)").find(out)?.groupValues?.get(1)?.toFloatOrNull()
    } catch (_: Exception) { null }

    private fun tcpPing(host: String): Float? = try {
        val start = System.nanoTime()
        Socket().use { it.connect(InetSocketAddress(host, 443), 2000) }
        (System.nanoTime() - start) / 1_000_000f
    } catch (_: Exception) { null }

    private fun update() {
        val n = build()
        val key = n.extras.getCharSequence(Notification.EXTRA_TITLE) + "|" +
            n.extras.getCharSequence(Notification.EXTRA_TEXT) + "|" + n.color + "|" + iconKey
        if (key == lastKey) return
        lastKey = key
        lastNotif = n
        nm.notify(ID, n)
    }

    private var iconKey = ""

    private fun build(): Notification {
        val green = prefs.getString("t1", "100")?.toIntOrNull() ?: 100
        val amber = prefs.getString("t2", "300")?.toIntOrNull() ?: 300
        val h = host()
        var label = "--"
        var cross = false
        var title = "Checking..."
        var sub = h
        var color = GRAY
        when (mode) {
            OFFLINE -> {
                cross = true
                title = "Offline"
                sub = "No connection to $h"
            }
            VALUE, VPN -> {
                val v = if (mode == VPN) 0.5f else (lastMs ?: 0f)
                label = when {
                    v < 1f -> "<1"
                    v > 999f -> "1k+"
                    else -> v.roundToInt().toString()
                }
                title = if (v < 1f) "<1 ms" else "${v.roundToInt()} ms"
                val q: String
                if (v < green) { q = "Good"; color = GREEN }
                else if (v < amber) { q = "Medium"; color = AMBER }
                else { q = "Bad"; color = RED }
                sub = q + " · " + h + (if (mode == VPN) " · VPN" else "")
            }
        }
        iconKey = if (cross) "x" else label

        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val del = PendingIntent.getBroadcast(
            this, 1, Intent(DELETE_ACTION).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE
        )
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(renderIcon(label, cross))
            .setContentTitle(title)
            .setContentText(sub)
            .setContentIntent(open)
            .setDeleteIntent(del)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setColor(color)
            .setColorized(true)
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return b.build()
    }

    private fun renderIcon(text: String, cross: Boolean): Icon {
        val s = 96
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.WHITE
        if (cross) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 12f
            p.strokeCap = Paint.Cap.ROUND
            c.drawLine(22f, 22f, 74f, 74f, p)
            c.drawLine(74f, 22f, 22f, 74f, p)
        } else {
            p.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            p.textAlign = Paint.Align.CENTER
            var size = 96f
            p.textSize = size
            while (p.measureText(text) > 92f && size > 20f) {
                size -= 2f
                p.textSize = size
            }
            val y = s / 2f - (p.descent() + p.ascent()) / 2f
            c.drawText(text, s / 2f, y, p)
        }
        return Icon.createWithBitmap(bmp)
    }

    companion object {
        private const val ID = 1
        private const val CHANNEL = "rocket_monitor_ping"
        private const val DELETE_ACTION = "com.moh3n.rocketmonitor.DELETED"
        private const val CONNECTING = 0
        private const val VALUE = 1
        private const val VPN = 2
        private const val OFFLINE = 3
        private val GREEN = 0xFF1E8E5A.toInt()
        private val AMBER = 0xFFB7791F.toInt()
        private val RED = 0xFFC62F2F.toInt()
        private val GRAY = 0xFF5F6368.toInt()
    }
}
