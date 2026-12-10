package com.ejemplo.alarmadestino

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Hace sonar la alarma (sonido de alarma del sistema + vibración) hasta que
 * el usuario la detenga. Solo existe mientras suena: no corre en segundo plano.
 */
class AlarmService : Service() {

    companion object {
        private const val CANAL = "alarma_destino"
        private const val NOTIF_ID = 1
        private const val ACCION_DETENER = "detener"
        private const val DURACION_MAXIMA_MS = 5 * 60 * 1000L // se apaga sola a los 5 min

        /** true mientras suena; la pantalla principal lo usa para reabrir la pantalla de alarma. */
        @Volatile var sonando = false
            private set

        fun iniciar(ctx: Context) =
            ContextCompat.startForegroundService(ctx, Intent(ctx, AlarmService::class.java))

        fun detener(ctx: Context) {
            sonando = false // ya, no al destruirse: si no, MainActivity.onResume reabriría la alarma
            ctx.startService(Intent(ctx, AlarmService::class.java).setAction(ACCION_DETENER))
        }
    }

    private var reproductor: MediaPlayer? = null
    private var vibrador: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACCION_DETENER) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notificacion = crearNotificacion()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notificacion, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notificacion)
        }

        if (!sonando) {
            sonando = true
            // Si la app está a la vista Android lo permite; si no, lo ignora y queda la notificación
            startActivity(Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            sonar()
            vibrar()
            handler.postDelayed({ stopSelf() }, DURACION_MAXIMA_MS)
        }
        return START_NOT_STICKY
    }

    private fun crearNotificacion(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        val canal = NotificationChannel(CANAL, "Alarma de destino", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Suena al llegar a tu destino"
            setSound(null, null)        // el sonido lo pone el servicio
            enableVibration(false)      // la vibración también
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(canal)

        val abrirAlarma = PendingIntent.getActivity(
            this, 0,
            Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val detener = PendingIntent.getService(
            this, 1,
            Intent(this, AlarmService::class.java).setAction(ACCION_DETENER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("¡Estás llegando a tu destino!")
            .setContentText(Prefs.nombre(this))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(abrirAlarma, true) // pantalla completa aunque esté bloqueado
            .setContentIntent(abrirAlarma)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Detener", detener)
            .setOngoing(true)
            .build()
    }

    private fun sonar() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        try {
            reproductor = MediaPlayer().apply {
                // USAGE_ALARM: suena con el volumen de alarma, también en "No molestar"
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmService, uri)
                setWakeMode(this@AlarmService, PowerManager.PARTIAL_WAKE_LOCK)
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            reproductor = null
        }
    }

    private fun vibrar() {
        vibrador = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        // vibra 0,8 s, pausa 0,6 s, y repite
        vibrador?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0))
    }

    override fun onDestroy() {
        sonando = false
        handler.removeCallbacksAndMessages(null)
        reproductor?.run { try { stop() } catch (_: Exception) {}; release() }
        reproductor = null
        vibrador?.cancel()
        // Cierra la pantalla de alarma si sigue abierta
        sendBroadcast(Intent(AlarmActivity.ACCION_CERRAR).setPackage(packageName))
        super.onDestroy()
    }
}
