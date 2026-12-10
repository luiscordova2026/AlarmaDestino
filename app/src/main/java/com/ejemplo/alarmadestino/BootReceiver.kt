package com.ejemplo.alarmadestino

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Android borra las zonas al reiniciar: si había una alarma activa, se vuelve a registrar. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Prefs.activa(context) && Prefs.tieneDestino(context)) {
            val pendiente = goAsync()
            GeofenceHelper.activar(context) { ok, _ ->
                if (!ok) GeofenceHelper.avisarCancelada(context,
                    "No se pudo reactivar tras reiniciar. ¿Está encendida la ubicación? Abre la app y actívala de nuevo.")
                pendiente.finish()
            }
        }
    }
}
