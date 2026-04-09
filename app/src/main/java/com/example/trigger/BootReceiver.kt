package com.example.trigger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {

        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {

            Log.d("BOOT", "🚀 Iniciando AlertService tras reinicio")

            val serviceIntent = Intent(context, AlertService::class.java)
            context.startForegroundService(serviceIntent)
        }
    }
}
