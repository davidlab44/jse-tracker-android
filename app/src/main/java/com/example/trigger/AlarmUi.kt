package com.example.trigger

import android.media.MediaPlayer
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// 🔥 estado global
object AlarmStateHolder {
    var alarmData by mutableStateOf<String?>(null)
}

@Composable
fun AlarmApp() {

    val alarmData = AlarmStateHolder.alarmData

    Box(modifier = Modifier.fillMaxSize()) {

        Text(
            text = "Esperando eventos...",
            modifier = Modifier.align(Alignment.Center)
        )

        alarmData?.let {
            AlarmScreen(
                data = it,
                onConfirm = {
                    AlarmStateHolder.alarmData = null
                }
            )
        }
    }
}

@Composable
fun AlarmScreen(data: String, onConfirm: () -> Unit) {

    val context = LocalContext.current

    DisposableEffect(data) {

        Log.d("ALARM_UI", "🔊 Iniciando alarma")

        val mediaPlayer = MediaPlayer.create(
            context,
            android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI
        )
        mediaPlayer.isLooping = true
        mediaPlayer.start()

        val vibrator = context.getSystemService(Vibrator::class.java)

        vibrator?.let {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                it.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 500), 0))
            } else {
                it.vibrate(longArrayOf(0, 500, 500), 0)
            }
        }

        onDispose {
            Log.d("ALARM_UI", "🛑 Deteniendo alarma")
            mediaPlayer.stop()
            mediaPlayer.release()
            vibrator?.cancel()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {

            Text(text = data, color = Color.White)

            Spacer(modifier = Modifier.height(20.dp))

            Button(onClick = onConfirm) {
                Text("CONFIRMAR")
            }
        }
    }
}
