package com.moh3n.rocketmonitor

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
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

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        refresh()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun notificationsOk() =
        getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    private fun refresh() {
        val ok = notificationsOk()
        val on = prefs.getBoolean("enabled", false) && ok
        updating = true
        showSwitch.isChecked = on
        updating = false
        status.text = if (ok) "Notifications: allowed" else "Notifications: blocked. Allow them to see the ping."
        if (on) startForegroundService(Intent(this, PingService::class.java))
    }

    private fun enable() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        prefs.edit().putBoolean("enabled", true).apply()
        startForegroundService(Intent(this, PingService::class.java))
    }

    private fun disable() {
        prefs.edit().putBoolean("enabled", false).apply()
        stopService(Intent(this, PingService::class.java))
    }

    private fun openAppSettings() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        )
    }

    private fun openAutostart() {
        try {
            startActivity(
                Intent().setComponent(
                    ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                )
            )
        } catch (_: Exception) {
            Toast.makeText(this, "Open the app settings and allow Autostart", Toast.LENGTH_LONG).show()
            openAppSettings()
        }
    }

    private fun openNotificationSettings() {
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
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

        showSwitch = Switch(this).apply {
            text = "Show ping"
            setPadding(0, dp(12), 0, dp(8))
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

        slider(root, "Update every", "interval", 1, 10, 2, " s")
        field(root, "Ping target (IP or host)", "host", "8.8.8.8", false) { Cfg.validHost(it) }
        field(root, "Good below (ms)", "t1", "100", true) { it.toIntOrNull() in 1..5000 }
        field(root, "Medium below (ms)", "t2", "300", true) { it.toIntOrNull() in 1..5000 }

        root.addView(TextView(this).apply {
            text = "Keep running"
            textSize = 18f
            setPadding(0, dp(28), 0, dp(4))
        })
        root.addView(Button(this).apply {
            text = "1. Autostart: allow"
            setOnClickListener { openAutostart() }
        })
        root.addView(Button(this).apply {
            text = "2. Battery: open app settings"
            setOnClickListener { openAppSettings() }
        })
        root.addView(Button(this).apply {
            text = "3. Notification settings"
            setOnClickListener { openNotificationSettings() }
        })
        root.addView(TextView(this).apply {
            text = "In app settings choose Battery saver > No restrictions. " +
                "In notification settings make sure the status bar icon is allowed. " +
                "If Xiaomi stops the app, add the RocketMonitor tile to quick settings to turn it back on."
            textSize = 12f
            setPadding(0, dp(12), 0, 0)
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
