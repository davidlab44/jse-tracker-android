package com.example.trigger

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.*
import android.widget.TextView

class OverlayManager(private val context: Context) {

    private val TAG = "OverlayManager"

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null

    fun showOverlay(text: String) {

        if (overlayView != null) return

        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val textView = TextView(context).apply {
            this.text = "🚨 ALERTA\n\nPlexa pendiente\n\n$text\n\n(Tocar para cerrar)"
            setTextColor(Color.WHITE)
            textSize = 22f
            setBackgroundColor(Color.parseColor("#CC0000")) // rojo fuerte
            gravity = Gravity.CENTER
        }

        overlayView = textView

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        )

        params.gravity = Gravity.CENTER

        try {
            windowManager?.addView(overlayView, params)
        } catch (e: Exception) {
            Log.e(TAG, "Error agregando overlay", e)
            return
        }

        overlayView?.setOnClickListener {
            Log.d(TAG, "🛑 Overlay tocado → STOP")

            val intent = Intent(context, AlertService::class.java).apply {
                action = "STOP_ALARM"
            }
            context.startService(intent)

            removeOverlay()
        }
    }

    fun removeOverlay() {
        try {
            if (overlayView != null) {
                windowManager?.removeView(overlayView)
                overlayView = null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error removiendo overlay", e)
        }
    }
}