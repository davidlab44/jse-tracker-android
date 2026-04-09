/*
package com.example.trigger

import android.app.*
import android.content.Intent
import android.os.*
import android.util.Log
import org.eclipse.paho.client.mqttv3.*
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.util.concurrent.Executors
*/




package com.example.trigger

import android.app.*
import android.content.Intent
import android.os.*
import android.util.Log
import org.eclipse.paho.client.mqttv3.*
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.util.concurrent.Executors

class AlertService : Service() {

    private val TAG = "ALERT_SERVICE"

    private lateinit var mqttClient: MqttAsyncClient
    private val executor = Executors.newSingleThreadExecutor()

    private val brokerUrl = "wss://bids.axap.org/mqtt"
    private val topic = "/n074/y004/sale_order/#"
    private val clientId = "android-trigger-client"

    private var lastMessageTime = System.currentTimeMillis()

    override fun onCreate() {
        super.onCreate()

        Log.d(TAG, "🔥 Service creado")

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

    // -------------------------------
    // 🚀 MQTT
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

    // -------------------------------
    // 🚨 TRIGGER
    // -------------------------------
    private fun triggerAlarm(data: String) {

        Log.d(TAG, "🚨 TRIGGER ACTIVADO")

        // 🔥 actualizar estado global
        AlarmStateHolder.alarmData = data

        // 🔥 traer app al frente SI está en background
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("data", data)
        }

        startActivity(intent)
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
}