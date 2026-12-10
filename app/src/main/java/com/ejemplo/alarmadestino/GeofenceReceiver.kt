package com.ejemplo.alarmadestino

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent

/** El sistema despierta este receptor solo cuando entras en la zona. */
class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val evento = GeofencingEvent.fromIntent(intent) ?: return

        if (evento.hasError()) {
            Log.w("AlarmaDestino", "Error de geovallado: " +
                GeofenceStatusCodes.getStatusCodeString(evento.errorCode))
            // Ej.: ubicación apagada. Play Services ya borró la zona: no seguir mostrándola activa
            GeofenceHelper.desactivar(context)
            GeofenceHelper.avisarCancelada(context,
                "Se apagó la ubicación del teléfono. Enciéndela y vuelve a activar la alarma.")
            return
        }

        if (evento.geofenceTransition == Geofence.GEOFENCE_TRANSITION_ENTER) {
            // Alarma de un solo uso: se apaga la zona y suena
            GeofenceHelper.desactivar(context)
            AlarmService.iniciar(context)
        }
    }
}
