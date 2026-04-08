package com.example.trigger

import android.app.*
import android.content.Intent
import android.os.IBinder

class AlertService : Service() {

    private var running = true

    override fun onCreate() {
        super.onCreate()
        startForeground(1, createNotification())
        startListener()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startListener() {
        Thread {
            while (running) {
                Thread.sleep(15000)

                val json = """{"evento":"TEST","lat":4.6,"lng":-74.08}"""
                triggerAlarm(json)
            }
        }.start()
    }

    private fun triggerAlarm(data: String) {
        val intent = Intent(this, AlarmActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        intent.putExtra("data", data)
        startActivity(intent)
    }

    private fun createNotification(): Notification {
        val channelId = "alert_channel"

        val manager = getSystemService(NotificationManager::class.java)

        val channel = NotificationChannel(
            channelId,
            "Servicio Tracker",
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)

        return Notification.Builder(this, channelId)
            .setContentTitle("Tracker activo")
            .setContentText("Escuchando eventos...")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
    }
}
