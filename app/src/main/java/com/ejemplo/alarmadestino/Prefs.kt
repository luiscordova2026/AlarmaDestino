package com.ejemplo.alarmadestino

import android.content.Context

/** Guarda el destino para sobrevivir a reinicios del teléfono o de la app. */
object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("alarma_destino", Context.MODE_PRIVATE)

    fun guardarDestino(c: Context, lat: Double, lon: Double, radio: Float, nombre: String) {
        p(c).edit()
            .putLong("lat", lat.toRawBits())
            .putLong("lon", lon.toRawBits())
            .putFloat("radio", radio)
            .putString("nombre", nombre)
            .apply()
    }

    fun tieneDestino(c: Context) = p(c).contains("lat")
    fun lat(c: Context) = Double.fromBits(p(c).getLong("lat", 0))
    fun lon(c: Context) = Double.fromBits(p(c).getLong("lon", 0))
    fun radio(c: Context) = p(c).getFloat("radio", 800f)
    fun nombre(c: Context) = p(c).getString("nombre", "tu destino") ?: "tu destino"

    fun activa(c: Context) = p(c).getBoolean("activa", false)
    fun setActiva(c: Context, valor: Boolean) = p(c).edit().putBoolean("activa", valor).apply()
}
