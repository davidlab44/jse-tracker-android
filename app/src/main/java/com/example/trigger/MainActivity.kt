package com.example.trigger

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import android.provider.Settings
import android.net.Uri

class MainActivity : ComponentActivity() {

    private val TAG = "MAIN"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.d(TAG, "🟢 onCreate")

        // 🔥 1. DETENER ALARMA SI VENIMOS DE NOTIFICACIÓN / OVERLAY
        val stopIntent = Intent(this, AlertService::class.java).apply {
            action = "STOP_ALARM"
        }
        startService(stopIntent)

        // 🔥 2. ARRANCAR SERVICE SI NO ESTÁ CORRIENDO
        val serviceIntent = Intent(this, AlertService::class.java)
        ContextCompat.startForegroundService(this, serviceIntent)

        // 🔥 3. CAPTURAR DATA
        intent?.getStringExtra("data")?.let {
            Log.d(TAG, "🚨 DATA onCreate: $it")
            AlarmStateHolder.alarmData = it
        }

        // 🔥 4. UI
        setContent {
            AlarmApp()
        }

        // 🔥 5. PERMISOS
        checkOverlayPermission()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        Log.d(TAG, "🟡 onNewIntent")
        intent?.getStringExtra("data")?.let {
            Log.d(TAG, "🚨 DATA onNewIntent: $it")
            AlarmStateHolder.alarmData = it
        }
    }

    fun checkOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }
}