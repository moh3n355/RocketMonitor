package com.moh3n.rocketmonitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val p = Cfg.prefs(context)
        if (p.getBoolean("enabled", false) && p.getBoolean("boot", true) &&
            Settings.canDrawOverlays(context)
        ) {
            context.startForegroundService(Intent(context, OverlayService::class.java))
        }
    }
}
