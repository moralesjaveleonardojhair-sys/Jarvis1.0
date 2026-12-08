package com.leonardo.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private lateinit var status: TextView

    private fun perms(): Array<String> = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        add(Manifest.permission.CALL_PHONE)
        add(Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    private fun micOk() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.status)
        findViewById<Button>(R.id.btnStart).setOnClickListener {
            if (!micOk()) requestPermissions(perms(), 1)
            else ContextCompat.startForegroundService(this, Intent(this, JarvisService::class.java))
        }
        findViewById<Button>(R.id.btnStop).setOnClickListener { stopService(Intent(this, JarvisService::class.java)) }
        findViewById<Button>(R.id.btnPerms).setOnClickListener { requestPermissions(perms(), 1) }
        findViewById<Button>(R.id.btnOverlay).setOnClickListener {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        findViewById<Button>(R.id.btnNotif).setOnClickListener {
            startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        }
        findViewById<Button>(R.id.btnBattery).setOnClickListener {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    override fun onResume() {
        super.onResume()
        fun mark(ok: Boolean) = if (ok) "listo" else "falta"
        status.text = "Micrófono: ${mark(micOk())}\n" +
            "Abrir apps: ${mark(Settings.canDrawOverlays(this))}\n" +
            "Notificaciones: ${mark(NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName))}"
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, p, r)
        onResume()
    }
}
