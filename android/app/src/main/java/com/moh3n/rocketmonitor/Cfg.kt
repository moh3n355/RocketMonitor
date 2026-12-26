package com.moh3n.rocketmonitor

import android.content.Context
import android.content.SharedPreferences

object Cfg {
    fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    private val hostRe = Regex("^[A-Za-z0-9][A-Za-z0-9.:-]{0,252}$")

    fun validHost(s: String) = hostRe.matches(s)
}
