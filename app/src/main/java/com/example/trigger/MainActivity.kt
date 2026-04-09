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
        val serviceIntent = Intent(this, AlertService::class.java)
        ContextCompat.startForegroundService(this, serviceIntent)
        intent?.getStringExtra("data")?.let {
            Log.d(TAG, "🚨 DATA onCreate: $it")
            AlarmStateHolder.alarmData = it
        }
        setContent {
            AlarmApp()
        }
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