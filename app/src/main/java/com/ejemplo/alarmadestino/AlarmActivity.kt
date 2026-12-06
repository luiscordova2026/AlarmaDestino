package com.ejemplo.alarmadestino

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/** Pantalla roja a pantalla completa, visible incluso con el teléfono bloqueado. */
class AlarmActivity : AppCompatActivity() {

    companion object {
        const val ACCION_CERRAR = "com.ejemplo.alarmadestino.CERRAR_ALARMA"
    }

    private val receptorCerrar = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mostrarSobrePantallaBloqueada()
        setContentView(R.layout.activity_alarm)

        findViewById<TextView>(R.id.txtDestinoAlarma).text = Prefs.nombre(this)
        findViewById<Button>(R.id.btnDetener).setOnClickListener {
            AlarmService.detener(this)
            finish()
        }

        ContextCompat.registerReceiver(
            this, receptorCerrar, IntentFilter(ACCION_CERRAR),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun mostrarSobrePantallaBloqueada() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onDestroy() {
        unregisterReceiver(receptorCerrar)
        super.onDestroy()
    }
}
