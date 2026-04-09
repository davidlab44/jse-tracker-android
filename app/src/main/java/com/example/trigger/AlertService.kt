package com.example.trigger

import android.app.*
import android.content.Intent
import android.media.MediaPlayer
import android.os.*
import android.util.Log
import org.eclipse.paho.client.mqttv3.*
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.util.concurrent.Executors
import android.provider.Settings

class AlertService : Service() {

    private val TAG = "ALERT_SERVICE"
    private lateinit var overlayManager: OverlayManager
    private lateinit var mqttClient: MqttAsyncClient
    private val executor = Executors.newSingleThreadExecutor()

    private val brokerUrl = "wss://bids.axap.org/mqtt"
    private val topic = "/n074/y004/sale_order/#"
    private val clientId = "android-trigger-client"

    private var lastMessageTime = System.currentTimeMillis()

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "🔥 Service creado")

        overlayManager = OverlayManager(this)

        startForegroundService()
        connectMQTT()
        startWatchdog()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {

        if (intent?.action == "STOP_ALARM") {
            stopAlarm()
        }

        return START_STICKY
    }

    // -------------------------------
    // 🔥 FOREGROUND
    // -------------------------------
    private fun startForegroundService() {
        val channelId = "alert_channel"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "MQTT Service",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }

        val notification = Notification.Builder(this, channelId)
            .setContentTitle("MQTT activo")
            .setContentText("Escuchando eventos...")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()

        startForeground(1, notification)
    }

    // -------------------------------
    // 🔥 MQTT
    // -------------------------------
    private fun connectMQTT() {
        executor.execute {
            try {
                Log.d(TAG, "🔌 Inicializando MQTT WSS...")

                mqttClient = MqttAsyncClient(
                    brokerUrl,
                    clientId,
                    MemoryPersistence()
                )

                val options = MqttConnectOptions().apply {
                    isCleanSession = false
                    isAutomaticReconnect = true
                    keepAliveInterval = 15
                    connectionTimeout = 10
                    userName = "tcn2"
                    password = "12345".toCharArray()
                }

                mqttClient.setCallback(object : MqttCallbackExtended {

                    override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                        Log.d(TAG, "✅ Conectado. reconnect=$reconnect")

                        try {
                            mqttClient.subscribe(topic, 1)
                            Log.d(TAG, "📡 Suscrito a $topic")
                        } catch (e: Exception) {
                            Log.e(TAG, "❌ Error suscripción", e)
                        }
                    }

                    override fun connectionLost(cause: Throwable?) {
                        Log.e(TAG, "💀 Conexión perdida", cause)
                    }

                    override fun messageArrived(topic: String?, message: MqttMessage?) {
                        val payload = message?.toString() ?: ""

                        Log.d(TAG, "📩 Mensaje recibido")
                        Log.d(TAG, "📩 Topic: $topic")
                        Log.d(TAG, "📩 Payload: $payload")

                        lastMessageTime = System.currentTimeMillis()

                        Handler(Looper.getMainLooper()).post {
                            triggerAlarm(payload)
                        }
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                })

                Log.d(TAG, "🚀 Conectando a broker...")

                mqttClient.connect(options, null, object : IMqttActionListener {
                    override fun onSuccess(asyncActionToken: IMqttToken?) {
                        Log.d(TAG, "🎉 Conexión exitosa")
                    }

                    override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                        Log.e(TAG, "❌ Fallo conexión", exception)
                    }
                })

            } catch (e: Exception) {
                Log.e(TAG, "❌ Error MQTT", e)
            }
        }
    }

    // -------------------------------
    // 🔥 WATCHDOG
    // -------------------------------
    private fun startWatchdog() {
        executor.execute {
            while (true) {
                Thread.sleep(20000)

                val diff = System.currentTimeMillis() - lastMessageTime
                Log.d(TAG, "🧠 Watchdog diff=${diff}ms")

                if (diff > 30000) {
                    Log.e(TAG, "⚠️ conexión zombie → reconectar")

                    try {
                        if (::mqttClient.isInitialized && mqttClient.isConnected) {
                            mqttClient.disconnect()
                        }
                    } catch (_: Exception) {}

                    connectMQTT()
                }
            }
        }
    }

    // -------------------------------
    // 🔥 TRIGGER
    // -------------------------------
    private fun triggerAlarm(data: String) {
        Log.d(TAG, "🚨 TRIGGER ACTIVADO")

        AlarmStateHolder.alarmData = data

        if (!Settings.canDrawOverlays(this)) {
            Log.e(TAG, "❌ SIN PERMISO OVERLAY")
            showFullScreenNotification(data)
            triggerSoundAndVibration()
            return
        }

        overlayManager.showOverlay(data)
        triggerSoundAndVibration()
    }

    // -------------------------------
    // 🔊 SONIDO + VIBRACIÓN
    // -------------------------------
    private fun triggerSoundAndVibration() {
        Log.d(TAG, "🔊 SONIDO + VIBRACIÓN")

        vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator

        val pattern = longArrayOf(0, 500, 300, 500)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            vibrator?.vibrate(pattern, 0)
        }

        mediaPlayer?.release()

        mediaPlayer = MediaPlayer.create(
            this,
            android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI
        )

        mediaPlayer?.isLooping = true
        mediaPlayer?.start()
    }

    // -------------------------------
    // 🛑 STOP ALARM
    // -------------------------------
    private fun stopAlarm() {
        Log.d(TAG, "🛑 STOP ALARM")

        // 🔇 detener sonido
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null

        // 📳 detener vibración
        vibrator?.cancel()

        // 🚨 cerrar overlay si aplica
        overlayManager.removeOverlay()

        // 🔕 cancelar notificación
        val manager = getSystemService(NotificationManager::class.java)
        manager.cancel(999)
    }

    // -------------------------------
    // 🔥 FULL SCREEN NOTIFICATION
    // -------------------------------
    private fun showFullScreenNotification(data: String) {

        val channelId = "alarm_channel"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Alarm Channel",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("data", data)
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AlertService::class.java).apply {
            action = "STOP_ALARM"
        }

        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(this, channelId)
            .setContentTitle("🚨 NUEVO EVENTO")
            .setContentText("Abrir ahora")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setPriority(Notification.PRIORITY_HIGH)
            .setCategory(Notification.CATEGORY_CALL)
            .setFullScreenIntent(pendingIntent, true)
            .addAction(
                android.R.drawable.ic_media_pause,
                "Detener",
                stopPendingIntent
            )
            .build()

        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(999, notification)
    }

    override fun onDestroy() {
        super.onDestroy()

        Log.e(TAG, "🛑 Service destruido")

        stopAlarm()

        try {
            if (::mqttClient.isInitialized) {
                mqttClient.disconnect()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error desconectando", e)
        }
    }
}






/*
package com.example.trigger

import android.app.*
import android.content.Intent
import android.media.MediaPlayer
import android.os.*
import android.util.Log
import org.eclipse.paho.client.mqttv3.*
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.util.concurrent.Executors
import android.provider.Settings
class AlertService : Service() {

    private val TAG = "ALERT_SERVICE"
    private lateinit var overlayManager: OverlayManager
    private lateinit var mqttClient: MqttAsyncClient
    private val executor = Executors.newSingleThreadExecutor()
    private val brokerUrl = "wss://bids.axap.org/mqtt"
    private val topic = "/n074/y004/sale_order/#"
    private val clientId = "android-trigger-client"
    private var lastMessageTime = System.currentTimeMillis()

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "🔥 Service creado")
        // 🔥 INIT OVERLAY
        overlayManager = OverlayManager(this)
        startForegroundService()
        connectMQTT()
        startWatchdog()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // -------------------------------
    // 🔥 FOREGROUND
    // -------------------------------
    private fun startForegroundService() {
        val channelId = "alert_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "MQTT Service",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("MQTT activo")
            .setContentText("Escuchando eventos...")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()

        startForeground(1, notification)
    }

    private fun connectMQTT() {
        executor.execute {
            try {
                Log.d(TAG, "🔌 Inicializando MQTT WSS...")
                mqttClient = MqttAsyncClient(
                    brokerUrl,
                    clientId,
                    MemoryPersistence()
                )
                val options = MqttConnectOptions().apply {
                    isCleanSession = false
                    isAutomaticReconnect = true
                    keepAliveInterval = 15
                    connectionTimeout = 10
                    userName = "tcn2"
                    password = "12345".toCharArray()
                }
                mqttClient.setCallback(object : MqttCallbackExtended {
                    override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                        Log.d(TAG, "✅ Conectado. reconnect=$reconnect")

                        try {
                            mqttClient.subscribe(topic, 1)
                            Log.d(TAG, "📡 Suscrito a $topic")
                        } catch (e: Exception) {
                            Log.e(TAG, "❌ Error suscripción", e)
                        }
                    }
                    override fun connectionLost(cause: Throwable?) {
                        Log.e(TAG, "💀 Conexión perdida", cause)
                    }
                    override fun messageArrived(topic: String?, message: MqttMessage?) {
                        val payload = message?.toString() ?: ""
                        Log.d(TAG, "📩 Mensaje recibido")
                        Log.d(TAG, "📩 Topic: $topic")
                        Log.d(TAG, "📩 Payload: $payload")

                        lastMessageTime = System.currentTimeMillis()

                        // 🔥 IMPORTANTE: ir al MAIN THREAD
                        Handler(Looper.getMainLooper()).post {
                            triggerAlarm(payload)
                        }
                    }
                    override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                })
                Log.d(TAG, "🚀 Conectando a broker...")
                mqttClient.connect(options, null, object : IMqttActionListener {
                    override fun onSuccess(asyncActionToken: IMqttToken?) {
                        Log.d(TAG, "🎉 Conexión exitosa")
                    }

                    override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                        Log.e(TAG, "❌ Fallo conexión", exception)
                    }
                })
            } catch (e: Exception) {
                Log.e(TAG, "❌ Error MQTT", e)
            }
        }
    }

    // -------------------------------
    // 🔥 WATCHDOG
    // -------------------------------
    private fun startWatchdog() {
        executor.execute {
            while (true) {
                Thread.sleep(20000)
                val diff = System.currentTimeMillis() - lastMessageTime
                Log.d(TAG, "🧠 Watchdog diff=${diff}ms")
                if (diff > 30000) {
                    Log.e(TAG, "⚠️ conexión zombie → reconectar")
                    try {
                        if (::mqttClient.isInitialized && mqttClient.isConnected) {
                            mqttClient.disconnect()
                        }
                    } catch (_: Exception) {}
                    connectMQTT()
                }
            }
        }
    }

    private fun triggerAlarm(data: String) {
        Log.d(TAG, "🚨 TRIGGER ACTIVADO")
        AlarmStateHolder.alarmData = data
        // 🔥 VALIDAR PERMISO OVERLAY
        if (!Settings.canDrawOverlays(this)) {
            Log.e(TAG, "❌ SIN PERMISO OVERLAY")
            // fallback
            showFullScreenNotification(data)
            return
        }
        overlayManager.showOverlay(data)
        triggerSoundAndVibration()
    }

    private var mediaPlayer: MediaPlayer? = null

    private fun triggerSoundAndVibration() {
        Log.d(TAG, "🔊 SONIDO + VIBRACIÓN")
        val vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
        val pattern = longArrayOf(0, 500, 300, 500)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createWaveform(pattern, 0) // 🔥 loop infinito
            )
        } else {
            vibrator.vibrate(pattern, 0)
        }
        mediaPlayer?.release()
        mediaPlayer = MediaPlayer.create(
            this,
            android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI
        )
        mediaPlayer?.isLooping = true
        mediaPlayer?.start()
    }

    private fun showFullScreenNotification(data: String) {

        val channelId = "alarm_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Alarm Channel",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("data", data)
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(this, channelId)
            .setContentTitle("🚨 NUEVO EVENTO")
            .setContentText("Abrir ahora")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setPriority(Notification.PRIORITY_HIGH)
            .setCategory(Notification.CATEGORY_CALL)
            .setFullScreenIntent(pendingIntent, true) // 🔥 CLAVE
            .build()

        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(999, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.e(TAG, "🛑 Service destruido")
        try {
            if (::mqttClient.isInitialized) {
                mqttClient.disconnect()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error desconectando", e)
        }
    }
}*/
