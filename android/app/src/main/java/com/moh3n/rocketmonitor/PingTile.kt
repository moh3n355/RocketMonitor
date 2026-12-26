package com.moh3n.rocketmonitor

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class PingTile : TileService() {

    override fun onStartListening() {
        update()
    }

    override fun onClick() {
        val p = Cfg.prefs(this)
        val on = !p.getBoolean("enabled", false)
        p.edit().putBoolean("enabled", on).apply()
        val i = Intent(this, PingService::class.java)
        if (on) startForegroundService(i) else stopService(i)
        update()
    }

    private fun update() {
        val t = qsTile ?: return
        t.state = if (Cfg.prefs(this).getBoolean("enabled", false)) Tile.STATE_ACTIVE
        else Tile.STATE_INACTIVE
        t.updateTile()
    }
}
