package com.moh3n.rocketmonitor

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var status: TextView
    private lateinit var showSwitch: Switch
    private var updating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Cfg.prefs(this)
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun refresh() {
        val allowed = Settings.canDrawOverlays(this)
        val on = prefs.getBoolean("enabled", false) && allowed
        updating = true
        showSwitch.isChecked = on
        updating = false
        status.text = if (allowed) "Overlay permission: allowed" else "Overlay permission: not allowed yet"
        if (on) startForegroundService(Intent(this, OverlayService::class.java))
    }

    private fun enable() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Allow \"Display over other apps\" first", Toast.LENGTH_LONG).show()
            openOverlaySettings()
            updating = true; showSwitch.isChecked = false; updating = false
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        prefs.edit().putBoolean("enabled", true).apply()
        startForegroundService(Intent(this, OverlayService::class.java))
    }

    private fun disable() {
        prefs.edit().putBoolean("enabled", false).apply()
        stopService(Intent(this, OverlayService::class.java))
    }

    private fun openOverlaySettings() {
        startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        )
    }

    private fun buildUi(): ScrollView {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }
        root.addView(TextView(this).apply { text = "RocketMonitor"; textSize = 24f })
        status = TextView(this).apply { setPadding(0, dp(8), 0, dp(8)) }
        root.addView(status)

        root.addView(Button(this).apply {
            text = "Allow display over other apps"
            setOnClickListener { openOverlaySettings() }
        })

        showSwitch = Switch(this).apply {
            text = "Show ping"
            setPadding(0, dp(16), 0, dp(8))
            setOnCheckedChangeListener { _, on ->
                if (updating) return@setOnCheckedChangeListener
                if (on) enable() else disable()
            }
        }
        root.addView(showSwitch)

        root.addView(Switch(this).apply {
            text = "Start after reboot"
            isChecked = prefs.getBoolean("boot", true)
            setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("boot", on).apply() }
        })

        slider(root, "Horizontal position", "x", 0, 400, 88, " dp")
        slider(root, "Vertical offset", "y", -20, 40, 0, " dp")
        slider(root, "Text size", "size", 10, 24, 14, " sp")
        slider(root, "Update every", "interval", 1, 10, 2, " s")

        field(root, "Ping target (IP or host)", "host", "8.8.8.8", false) { Cfg.validHost(it) }
        field(root, "Green below (ms)", "t1", "100", true) { it.toIntOrNull() in 1..5000 }
        field(root, "Amber below (ms)", "t2", "300", true) { it.toIntOrNull() in 1..5000 }

        root.addView(TextView(this).apply {
            text = "If the number disappears after a while, set battery usage for this app to Unrestricted in system settings."
            textSize = 12f
            setPadding(0, dp(20), 0, 0)
        })
        return ScrollView(this).apply { addView(root) }
    }

    private fun slider(
        parent: LinearLayout, title: String, key: String,
        min: Int, max: Int, def: Int, unit: String
    ) {
        val cur = prefs.getInt(key, def).coerceIn(min, max)
        val label = TextView(this).apply {
            text = "$title: $cur$unit"
            setPadding(0, dp(14), 0, 0)
        }
        val bar = SeekBar(this).apply {
            this.max = max - min
            progress = cur - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = p + min
                    label.text = "$title: $v$unit"
                    if (fromUser) prefs.edit().putInt(key, v).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        parent.addView(label)
        parent.addView(bar)
    }

    private fun field(
        parent: LinearLayout, title: String, key: String, def: String,
        numeric: Boolean, valid: (String) -> Boolean
    ) {
        parent.addView(TextView(this).apply { text = title; setPadding(0, dp(14), 0, 0) })
        val et = EditText(this).apply {
            setSingleLine()
            setText(prefs.getString(key, def))
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER
            else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        et.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val t = s.toString().trim()
                if (valid(t)) {
                    prefs.edit().putString(key, t).apply()
                    et.error = null
                } else {
                    et.error = "Invalid value"
                }
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        parent.addView(et)
    }
}
