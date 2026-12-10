package com.ejemplo.alarmadestino

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import org.json.JSONArray
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var mapa: MapView
    private lateinit var txtDestino: TextView
    private lateinit var txtRadio: TextView
    private lateinit var txtEstado: TextView
    private lateinit var seekRadio: SeekBar
    private lateinit var btnActivar: MaterialButton
    private lateinit var txtBuscar: EditText

    private var miUbicacion: MyLocationNewOverlay? = null
    private var marcador: Marker? = null
    private var circulo: Polygon? = null

    private var destino: GeoPoint? = null
    private var nombreDestino = "Destino"
    private var radio = 800f
    private var colorBotonOriginal: ColorStateList? = null

    /** true cuando el usuario pulsó "Activar" y estamos pidiendo permisos. */
    private var activacionPendiente = false
    private var notificacionesPreguntadas = false

    // ---------- Permisos ----------

    private val pedirUbicacion = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        if (res[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            mostrarMiUbicacion()
            if (activacionPendiente) activar()
        } else {
            activacionPendiente = false
            toast("Sin permiso de ubicación la alarma no puede funcionar")
        }
    }

    private val pedirUbicacionSegundoPlano = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        if (ok) activar() else {
            activacionPendiente = false
            toast("Elige \"Permitir todo el tiempo\" para que la alarma suene con la app cerrada")
        }
    }

    private val pedirNotificaciones = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        notificacionesPreguntadas = true
        if (!ok) toast("Sin notificaciones no verás la pantalla de alarma, pero sí sonará")
        activar()
    }

    private fun tiene(permiso: String) =
        ContextCompat.checkSelfPermission(this, permiso) == PackageManager.PERMISSION_GRANTED

    // ---------- Ciclo de vida ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // osmdroid necesita un "user agent" propio para usar los mapas de OpenStreetMap
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", MODE_PRIVATE))
        Configuration.getInstance().userAgentValue = packageName
        // Caché de mapas en la carpeta privada de la app (no requiere permiso de almacenamiento)
        Configuration.getInstance().osmdroidBasePath = File(cacheDir, "osmdroid")
        Configuration.getInstance().osmdroidTileCache = File(cacheDir, "osmdroid/tiles")

        setContentView(R.layout.activity_main)
        mapa = findViewById(R.id.map)
        txtDestino = findViewById(R.id.txtDestino)
        txtRadio = findViewById(R.id.txtRadio)
        txtEstado = findViewById(R.id.txtEstado)
        seekRadio = findViewById(R.id.seekRadio)
        btnActivar = findViewById(R.id.btnActivar)
        txtBuscar = findViewById(R.id.txtBuscar)
        colorBotonOriginal = btnActivar.backgroundTintList

        configurarMapa()
        configurarControles()
        restaurarDestinoGuardado()

        if (tiene(Manifest.permission.ACCESS_FINE_LOCATION)) {
            mostrarMiUbicacion()
        } else {
            pedirUbicacion.launch(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ))
        }
    }

    override fun onResume() {
        super.onResume()
        mapa.onResume()
        miUbicacion?.enableMyLocation()   // GPS solo mientras miras el mapa
        actualizarUI()                    // por si la alarma ya sonó
        // Sin notificaciones no hay otra forma de llegar al botón Detener
        if (AlarmService.sonando) startActivity(Intent(this, AlarmActivity::class.java))
    }

    override fun onPause() {
        miUbicacion?.disableMyLocation()  // al salir, el GPS se apaga
        mapa.onPause()
        super.onPause()
    }

    // ---------- Mapa ----------

    private fun configurarMapa() {
        mapa.setTileSource(TileSourceFactory.MAPNIK)
        mapa.setMultiTouchControls(true)
        mapa.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        mapa.controller.setZoom(3.0)
        mapa.controller.setCenter(GeoPoint(0.0, -60.0))

        // Tocar el mapa = elegir destino
        val eventos = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                elegirDestino(p, "Punto en el mapa (%.5f, %.5f)".format(p.latitude, p.longitude))
                return true
            }
            override fun longPressHelper(p: GeoPoint) = false
        })
        mapa.overlays.add(0, eventos)
    }

    private fun mostrarMiUbicacion() {
        if (miUbicacion != null) return
        val overlay = MyLocationNewOverlay(GpsMyLocationProvider(this), mapa)
        overlay.enableMyLocation()
        overlay.runOnFirstFix {
            runOnUiThread {
                if (destino == null) {
                    mapa.controller.setZoom(16.0)
                    overlay.myLocation?.let { mapa.controller.animateTo(it) }
                }
            }
        }
        mapa.overlays.add(overlay)
        miUbicacion = overlay
    }

    private fun elegirDestino(p: GeoPoint, nombre: String) {
        if (Prefs.activa(this)) {
            toast("Desactiva la alarma para cambiar el destino")
            return
        }
        destino = p
        nombreDestino = nombre
        dibujarDestino()
        actualizarUI()
    }

    private fun dibujarDestino() {
        val p = destino ?: return

        if (marcador == null) {
            marcador = Marker(mapa).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                mapa.overlays.add(this)
            }
        }
        marcador!!.position = p
        marcador!!.title = nombreDestino

        if (circulo == null) {
            circulo = Polygon(mapa).apply {
                fillPaint.color = Color.argb(50, 229, 57, 53)
                outlinePaint.color = Color.rgb(229, 57, 53)
                outlinePaint.strokeWidth = 4f
                // Deja pasar los toques para poder mover el destino
                setOnClickListener { _, _, _ -> false }
                mapa.overlays.add(1, this)
            }
        }
        circulo!!.points = Polygon.pointsAsCircle(p, radio.toDouble())
        mapa.invalidate()
    }

    // ---------- Controles ----------

    private fun configurarControles() {
        // 200 m a 3000 m, en pasos de 100 m
        seekRadio.max = 28
        seekRadio.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, progreso: Int, delUsuario: Boolean) {
                radio = 200f + progreso * 100f
                txtRadio.text = "Sonar a ${textoDistancia(radio)} del destino"
                dibujarDestino()
            }
            override fun onStartTrackingTouch(sb: SeekBar) {}
            override fun onStopTrackingTouch(sb: SeekBar) {}
        })
        seekRadio.progress = ((radio - 200f) / 100f).toInt()

        findViewById<ImageButton>(R.id.btnBuscar).setOnClickListener { buscar() }
        txtBuscar.setOnEditorActionListener { _, accion, _ ->
            if (accion == EditorInfo.IME_ACTION_SEARCH) { buscar(); true } else false
        }

        findViewById<FloatingActionButton>(R.id.btnMiUbicacion).setOnClickListener {
            val yo = miUbicacion?.myLocation
            if (yo != null) {
                mapa.controller.setZoom(16.0)
                mapa.controller.animateTo(yo)
            } else toast("Buscando tu ubicación…")
        }

        btnActivar.setOnClickListener {
            if (Prefs.activa(this)) {
                GeofenceHelper.desactivar(this)
                actualizarUI()
            } else {
                activacionPendiente = true
                activar()
            }
        }
    }

    private fun restaurarDestinoGuardado() {
        if (!Prefs.tieneDestino(this)) return
        destino = GeoPoint(Prefs.lat(this), Prefs.lon(this))
        nombreDestino = Prefs.nombre(this)
        radio = Prefs.radio(this)
        seekRadio.progress = ((radio - 200f) / 100f).toInt()
        dibujarDestino()
        mapa.controller.setZoom(15.0)
        mapa.controller.setCenter(destino)
    }

    private fun actualizarUI() {
        val activa = Prefs.activa(this)
        txtDestino.text = if (destino != null) nombreDestino else "Elige un destino: búscalo o toca el mapa"
        btnActivar.isEnabled = destino != null
        seekRadio.isEnabled = !activa

        if (activa) {
            btnActivar.text = "Desactivar alarma"
            btnActivar.backgroundTintList = ColorStateList.valueOf(Color.rgb(229, 57, 53))
            txtEstado.text = "✅ Alarma activa. Puedes cerrar la app y bloquear el teléfono: " +
                "sonará al entrar a ${textoDistancia(radio)} del destino."
        } else {
            btnActivar.text = "Activar alarma"
            btnActivar.backgroundTintList = colorBotonOriginal
            txtEstado.text = "Consejo: en bus o auto usa 800 m o más; el aviso puede tardar 1–2 min en segundo plano."
        }
    }

    // ---------- Activación (pide permisos en orden y registra la zona) ----------

    private fun activar() {
        val p = destino ?: return

        // 1) Ubicación precisa
        if (!tiene(Manifest.permission.ACCESS_FINE_LOCATION)) {
            pedirUbicacion.launch(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ))
            return
        }

        // 2) Ubicación "todo el tiempo" (Android 10+), obligatoria para el geovallado
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            !tiene(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        ) {
            AlertDialog.Builder(this)
                .setTitle("Un permiso más")
                .setMessage(
                    "Para que la alarma suene aunque la app esté cerrada, en la siguiente " +
                        "pantalla elige \"Permitir todo el tiempo\".\n\n" +
                        "La app no rastrea tu recorrido: solo el sistema comprueba, con muy " +
                        "poca batería, si entraste a la zona del destino."
                )
                .setPositiveButton("Continuar") { _, _ ->
                    pedirUbicacionSegundoPlano.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }
                .setNegativeButton("Cancelar") { _, _ -> activacionPendiente = false }
                .show()
            return
        }

        // 3) Notificaciones (Android 13+), para mostrar la pantalla de alarma
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !tiene(Manifest.permission.POST_NOTIFICATIONS) && !notificacionesPreguntadas
        ) {
            pedirNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }

        // 4) Registrar la zona en el sistema
        activacionPendiente = false
        Prefs.guardarDestino(this, p.latitude, p.longitude, radio, nombreDestino)
        GeofenceHelper.activar(this) { ok, error ->
            runOnUiThread {
                if (ok) toast("Alarma activada. ¡Buen viaje!")
                else toast("No se pudo activar: ${error ?: "¿está encendida la ubicación?"}")
                actualizarUI()
            }
        }
    }

    // ---------- Búsqueda de direcciones (Nominatim, gratis) ----------

    private fun buscar() {
        val texto = txtBuscar.text.toString().trim()
        if (texto.isEmpty()) return
        getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(txtBuscar.windowToken, 0)

        // Da prioridad a resultados cercanos a ti si ya se conoce tu ubicación
        val cerca = miUbicacion?.myLocation?.let {
            "&viewbox=${it.longitude - 0.5},${it.latitude + 0.5},${it.longitude + 0.5},${it.latitude - 0.5}"
        } ?: ""

        thread {
            try {
                val url = URL(
                    "https://nominatim.openstreetmap.org/search?format=json&limit=1" +
                        "&accept-language=es$cerca&q=" + URLEncoder.encode(texto, "UTF-8")
                )
                val con = url.openConnection() as HttpURLConnection
                con.setRequestProperty("User-Agent", "AlarmaDestino/1.0 ($packageName)")
                con.connectTimeout = 10_000
                con.readTimeout = 10_000
                val json = con.inputStream.bufferedReader().use { it.readText() }
                val resultados = JSONArray(json)

                runOnUiThread {
                    if (resultados.length() == 0) {
                        toast("No encontré \"$texto\"")
                    } else {
                        val r = resultados.getJSONObject(0)
                        val p = GeoPoint(r.getString("lat").toDouble(), r.getString("lon").toDouble())
                        elegirDestino(p, r.getString("display_name"))
                        mapa.controller.setZoom(15.0)
                        mapa.controller.animateTo(p)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { toast("Error al buscar. Revisa tu conexión.") }
            }
        }
    }

    // ---------- Utilidades ----------

    private fun textoDistancia(m: Float) =
        if (m >= 1000) "%.1f km".format(m / 1000f) else "${m.toInt()} m"

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
