package com.ejemplo.alarmadestino

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices

/**
 * Registra la zona en el sistema. A partir de aquí la app NO usa el GPS:
 * es Google Play Services (que ya está corriendo en el teléfono) quien vigila
 * la zona con la red/celdas/wifi y despierta a la app solo al entrar.
 */
object GeofenceHelper {
    private const val ID_ZONA = "destino"

    private fun pendingIntent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 0,
            Intent(ctx, GeofenceReceiver::class.java),
            // Debe ser MUTABLE: Play Services añade los datos del evento al intent
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

    @SuppressLint("MissingPermission") // los permisos se comprueban antes de llamar
    fun activar(ctx: Context, alTerminar: (ok: Boolean, error: String?) -> Unit = { _, _ -> }) {
        val zona = Geofence.Builder()
            .setRequestId(ID_ZONA)
            .setCircularRegion(Prefs.lat(ctx), Prefs.lon(ctx), Prefs.radio(ctx))
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER)
            // Permite al sistema agrupar comprobaciones: ahorra batería
            .setNotificationResponsiveness(30_000)
            .build()

        val solicitud = GeofencingRequest.Builder()
            // Si ya estás dentro de la zona al activar, suena enseguida
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofence(zona)
            .build()

        LocationServices.getGeofencingClient(ctx)
            .addGeofences(solicitud, pendingIntent(ctx))
            .addOnSuccessListener {
                Prefs.setActiva(ctx, true)
                alTerminar(true, null)
            }
            .addOnFailureListener { e ->
                Prefs.setActiva(ctx, false)
                alTerminar(false, e.message)
            }
    }

    fun desactivar(ctx: Context) {
        Prefs.setActiva(ctx, false)
        LocationServices.getGeofencingClient(ctx).removeGeofences(pendingIntent(ctx))
    }

    /** Avisa que la zona se perdió, para que nadie confíe en una alarma que ya no existe. */
    @SuppressLint("MissingPermission") // sin permiso de notificaciones Android la descarta sin error
    fun avisarCancelada(ctx: Context, motivo: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("avisos", "Avisos", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val abrir = PendingIntent.getActivity(
            ctx, 2, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        nm.notify(2, NotificationCompat.Builder(ctx, "avisos")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Alarma de destino cancelada")
            .setContentText(motivo)
            .setStyle(NotificationCompat.BigTextStyle().bigText(motivo))
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build())
    }
}
