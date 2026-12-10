# Modo Familia — Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Objetivo:** que el viajero avise automáticamente a sus familiares al llegar a lugares acordados, y
que el teléfono del familiar haga sonar una alarma si a la hora límite no llegó el aviso, todo en el
plan gratuito de Firebase y sin rastreo.

**Arquitectura:** el viajero registra sus lugares como zonas de geovallado (igual que la alarma de
destino) y, al entrar, un trabajo de WorkManager escribe un evento en Firestore en cuanto hay conexión.
El familiar mantiene un servicio en primer plano (`remoteMessaging`) que escucha esos eventos y
muestra notificaciones; las alertas de no llegada son alarmas exactas de `AlarmManager` que se
deciden con los datos que el teléfono del familiar ya tiene. No hay servidor: las reglas de Firestore
son la única barrera de seguridad.

**Tecnologías:** Kotlin 1.9.24 · AGP 8.5.2 · vistas XML · Firebase BOM 33.x (Auth anónima +
Firestore) · WorkManager 2.9.1 · kotlinx-coroutines-play-services 1.8.1 · ZXing core 3.5.3 (generar
QR) · play-services-code-scanner 16.1.0 (escanear QR sin permiso de cámara) · JUnit 4.13.2 ·
emulador de Firestore + `@firebase/rules-unit-testing` con `node --test` para las reglas.

**Diseño:** `docs/superpowers/specs/2026-12-09-modo-familia-design.md` (aprobado). Quien ejecute este
plan debe leer ambos.

## Restricciones globales

- `minSdk 26`, `compileSdk 34`, `targetSdk 34`; no subirlos en este trabajo.
- Compilar con la JDK 21 del sistema: `export JAVA_HOME="/c/Program Files/Java/jdk-21"`. La JBR de
  Android Studio es Java 25 y Gradle 8.7 falla con ella.
- **Solo plan Spark:** nada de Cloud Functions, TTL de Firestore (requiere facturación), llaves de
  servidor de FCM ni App Check. **Cloud Messaging no se usa:** con la opción A el familiar recibe por
  el listener de Firestore.
- Firebase BOM fijado en la última versión **33.x** (`33.16.0`); la 34 quitó los módulos `-ktx` y
  exige un Kotlin más nuevo.
- Todos los datos se guardan bajo el `uid` de Firebase; nunca bajo un identificador del dispositivo.
- Las coordenadas de los lugares nunca salen del teléfono del viajero.
- No se pide `SEND_SMS`.
- Todo texto visible en español. Los textos fijados por el diseño viven en `familia/Textos.kt` y se
  copian **literalmente** de este plan.
- Estilo del proyecto: vistas XML, `SharedPreferences` con JSON de `org.json`, textos en Kotlin, sin
  Compose, Room, Hilt ni ViewModel.
- La alarma de destino existente debe seguir funcionando igual (se comprueba en cada fase).
- Firmado: las versiones publicadas se compilan con `assembleDebug` y la llave de depuración de
  `~/.android/debug.keystore` (SHA-256 `20a39353…b2cb`), para que se instalen encima de la v1.1.
- Código nuevo en el paquete `com.ejemplo.alarmadestino.familia` (carpeta
  `app/src/main/java/com/ejemplo/alarmadestino/familia/`); pruebas en
  `app/src/test/java/com/ejemplo/alarmadestino/familia/`.

## Comandos

| Qué | Comando (desde la raíz del repo, en Git Bash) | Pasa si |
|---|---|---|
| Pruebas Kotlin | `JAVA_HOME="/c/Program Files/Java/jdk-21" ./gradlew testDebugUnitTest` | `BUILD SUCCESSFUL` |
| Compilar APK | `JAVA_HOME="/c/Program Files/Java/jdk-21" ./gradlew assembleDebug` | existe `app/build/outputs/apk/debug/app-debug.apk` |
| Pruebas de reglas | `cd firestore-tests && npm test` | `# fail 0` |
| Publicar reglas e índices | `npx firebase-tools deploy --only firestore:rules,firestore:indexes` | `Deploy complete!` |
| Fin de fase | `git push origin master` | sin error |

Publicar una versión en GitHub se hace igual que la v1.1: subir `versionCode`/`versionName`, compilar,
comprobar con `apksigner verify --print-certs` que el SHA-256 es `20a39353…b2cb`, etiquetar, hacer
`git push origin master <tag>` y crear la release con el APK `AlarmaDestino-<tag>.apk` y notas en
español.

## Puntos a vigilar en la revisión

1. **Teléfono escrito sin código de país o con espacios y guiones** (`9 1234 5678`, `+56 9 1234-5678`):
   los enlaces de WhatsApp necesitan solo dígitos con código de país. Se rechaza al vincular con un
   mensaje claro → prueba `normalizarTelefono` (Tarea 1.1).
2. **Llegada en el borde de la hora límite, del día anterior o después de medianoche:** solo cuenta
   una llegada de **hoy**, con hora **≤** límite → pruebas `decidirNoLlegada` (Tarea 6.1).
3. **Cambio de horario de verano y zona horaria** al programar la alarma de no llegada → prueba
   `proximoDisparo` con un cambio de horario (Tarea 6.1).
4. **Entrar y salir del borde de una zona, o volver a registrar las zonas** (reinicio, ubicación
   reactivada) estando ya dentro: no debe llegar un aviso duplicado ni falso → prueba
   `debeAvisarLlegada` (Tarea 2.1) y zonas de lugares con `setInitialTrigger(0)` (comprobado en el
   teléfono, Fase 2).
5. **Código de vinculación mal escrito, vencido o ya usado** → prueba `codigoValido` (Tarea 1.1) y
   pruebas de reglas `codigo vencido` / `codigo ya usado` (Tarea 1.2).

## Mapa de archivos

**Nuevos (`familia/`):**
- `Modelo.kt` — tipos de datos compartidos (abajo).
- `Textos.kt` — todos los textos fijados por el diseño (funciones puras).
- `Calculos.kt` — lógica pura: códigos, teléfonos, pausa, aviso duplicado, señal de vida, no llegada.
- `PrefsFamilia.kt` — almacenamiento local (estilo `Prefs`).
- `FamiliaRepo.kt` — todo el acceso a Firebase (Auth y Firestore).
- `Notificaciones.kt` — canales y notificaciones del Modo Familia.
- `FamiliaActivity.kt` + `res/layout/activity_familia.xml` — pantalla del Modo Familia.
- `LugaresActivity.kt` + `res/layout/activity_lugares.xml` — elegir lugares en el mapa.
- `EnviarEventoWorker.kt` — envía un evento cuando hay conexión.
- `MantenimientoWorker.kt` — viajero, cada 6 h: señal de vida, limpieza, revisión de ubicación.
- `EscuchaFamiliaService.kt` — familiar: servicio en primer plano con los listeners.
- `SinSenalWorker.kt` — familiar, cada hora: aviso de 24 h sin señal y limpieza de abandonados.
- `FamiliaReceiver.kt` — receptor de acciones: notificación descartada, fin de pausa, ubicación
  cambiada, alarma de no llegada.
- `ProgramadorNoLlegada.kt` — programa las alarmas exactas.

**Modificados:** `build.gradle.kts`, `app/build.gradle.kts`, `AndroidManifest.xml`,
`GeofenceHelper.kt`, `GeofenceReceiver.kt`, `BootReceiver.kt`, `AlarmService.kt`, `AlarmActivity.kt`,
`activity_alarm.xml`, `MainActivity.kt` (botón de entrada), `activity_main.xml`.

**Firebase y pruebas de reglas:** `firebase.json`, `firestore.rules`, `firestore.indexes.json`,
`firestore-tests/package.json`, `firestore-tests/reglas.test.mjs`, `app/google-services.json` (lo
genera el usuario), `docs/firebase-paso-a-paso.md`.

## Tipos compartidos (`familia/Modelo.kt`)

Toda tarea usa estos nombres. Horas como `Long` en milisegundos desde época, salvo donde se indica.

```kotlin
enum class TipoEvento(val clave: String) {
    LLEGADA("llegada"), PAUSA("pausa"), REANUDACION("reanudacion"),
    UBICACION_APAGADA("ubicacion_apagada"), UBICACION_ACTIVADA("ubicacion_activada"),
    VINCULACION("vinculacion"), DESVINCULACION("desvinculacion");
    companion object { fun de(clave: String): TipoEvento? }
}
data class Evento(
    val viajeroUid: String, val viajeroNombre: String, val tipo: TipoEvento, val horaEvento: Long,
    val lugarId: String? = null, val lugarNombre: String? = null,
    val familiarUid: String? = null, val familiarNombre: String? = null, val pausaHasta: Long? = null,
)
data class Lugar(val id: String, val nombre: String, val lat: Double, val lon: Double, val radio: Float)
data class LugarPublico(val id: String, val nombre: String)
data class FamiliarLocal(val uid: String, val nombre: String, val telefono: String, val principal: Boolean)
data class EstadoViajero(
    val uid: String, val nombre: String, val esMenor: Boolean, val menorPorNombre: String?,
    val pausaHasta: Long?,
    val ultimaSenal: Long?, val bloqueoPausa: Boolean, val bloqueoPorNombre: String?,
    val lugares: List<LugarPublico>,
)
data class Horario(
    val id: String, val viajeroUid: String, val viajeroNombre: String,
    val lugarId: String, val lugarNombre: String,
    val dias: Set<java.time.DayOfWeek>, val horaLimite: java.time.LocalTime,
)
enum class OpcionPausa { UNA_HORA, TRES_HORAS, HASTA_MANANA }
enum class AccionSenal { NADA, AVISAR_SIN_SENAL, AVISAR_VOLVIO }
sealed class ResultadoNoLlegada {
    data class Llego(val horaEvento: Long) : ResultadoNoLlegada()
    object EnPausa : ResultadoNoLlegada()
    object Desvinculado : ResultadoNoLlegada()
    object SinAviso : ResultadoNoLlegada()
}
```

## Forma de los datos en Firestore

- `viajeros/{uid}`: `nombre` (string ≤ 40), `familiares` (lista de uid, ≤ 10), `esMenor` (bool),
  `menorPorNombre` (string o null: quién lo marcó por última vez),
  `bloqueoPausa` (bool), `bloqueoPorNombre` (string o null), `pausaHasta` (timestamp o null),
  `ultimaSenal` (timestamp del servidor), `lugares` (lista de `{id, nombre}`, ≤ 20, nombre ≤ 40).
- `viajeros/{uid}/eventos/{id}`: `tipo`, `viajeroNombre`, `horaEvento` (timestamp, reloj del viajero),
  `horaServidor` (timestamp del servidor), `familiares` (copia de la lista al escribir), y según el
  tipo `lugarId`, `lugarNombre`, `familiarUid`, `familiarNombre`, `pausaHasta`. Inmutables.
- `codigos/{codigo}`: `viajeroUid`, `viajeroNombre`, `expira` (timestamp, creación + 10 min),
  `solicitud` (null o `{familiarUid, familiarNombre, telefono, esMenor}`).
- Índice: grupo de colecciones `eventos`, `familiares` ARRAY_CONTAINS + `horaServidor` ASC.

---

# Fase 0 — Firebase y conexión

Al terminar: la app tiene una pantalla "Modo Familia" que dice "Conectado a Firebase ✓", y en la
consola de Firebase aparece un usuario anónimo. No se publica versión.

### Tarea 0.1: Guía de Firebase y archivos de configuración

**Archivos:**
- Crear: `docs/firebase-paso-a-paso.md`, `firebase.json`, `firestore.rules`, `firestore.indexes.json`

**Interfaces:**
- Produce: `firebase.json` que apunta a `firestore.rules` y `firestore.indexes.json` y define el
  emulador de Firestore en el puerto 8080; `firestore.rules` inicial que **niega todo**; el índice de
  arriba.

- [ ] **Paso 1: Escribir `docs/firebase-paso-a-paso.md`**, en español, para alguien que nunca usó
  Firebase, con capturas descritas en texto ("verás un botón azul que dice…"). Secciones:
  1. Crear el proyecto en https://console.firebase.google.com: nombre `alarma-destino`, desactivar
     Google Analytics, comprobar que abajo a la izquierda dice **Spark** y **no pulsar nunca
     "Actualizar"**.
  2. Registrar la app Android con el paquete exacto `com.ejemplo.alarmadestino` (sin SHA-1);
     descargar `google-services.json` y copiarlo en `app/`. Explicar que puede ir en el repositorio
     público.
  3. Authentication → Comenzar → Método de acceso → **Anónimo** → Habilitar.
  4. Firestore Database → Crear base de datos → ubicación `southamerica-east1` (o la más cercana;
     no se puede cambiar después) → **modo de producción**.
  5. Publicar reglas e índices con `npx firebase-tools login` (una vez; el usuario lo escribe con
     `!` en Claude Code), `npx firebase-tools use --add` (elegir el proyecto, alias `default`) y el
     comando "Publicar reglas e índices" de la tabla. Alternativa sin terminal: pegar
     `firestore.rules` en la pestaña Reglas.
  6. Ver el uso diario: Firestore → pestaña **Uso**; límites del plan Spark (50 000 lecturas,
     20 000 escrituras y 20 000 borrados al día, se reinician a medianoche hora del Pacífico).
  7. Problemas frecuentes: "Missing google-services.json", "PERMISSION_DENIED" (reglas sin publicar),
     "FAILED_PRECONDITION … index" (índice sin crear; abrir el enlace del error).
- [ ] **Paso 2: Crear `firebase.json`, `firestore.rules` (todo denegado) y `firestore.indexes.json`.**
- [ ] **Paso 3: Commit** — `git add docs/firebase-paso-a-paso.md firebase.json firestore.rules firestore.indexes.json && git commit -m "Modo Familia: guía de Firebase y configuración"`

### ⏸ Pausa del usuario: seguir la guía

El usuario sigue las secciones 1–5 de la guía y deja `app/google-services.json` en el repositorio.
No continuar hasta que el archivo exista y `npx firebase-tools use` muestre el proyecto.

### Tarea 0.2: Dependencias, inicio de sesión anónimo y pantalla de entrada

**Archivos:**
- Modificar: `build.gradle.kts` (plugin `com.google.gms.google-services` 4.4.2, `apply false`),
  `app/build.gradle.kts` (plugin, dependencias de "Tecnologías", `testImplementation("junit:junit:4.13.2")`),
  `MainActivity.kt` + `activity_main.xml` (botón "Modo Familia" en el panel inferior),
  `AndroidManifest.xml` (registrar `FamiliaActivity`)
- Crear: `familia/FamiliaRepo.kt`, `familia/FamiliaActivity.kt`, `res/layout/activity_familia.xml`
- Añadir al repo: `app/google-services.json`

**Interfaces:**
- Produce: `object FamiliaRepo { val db: FirebaseFirestore; suspend fun uid(): String }`.
  `uid()` devuelve `FirebaseAuth.currentUser.uid` o hace `signInAnonymously().await()`. Firestore
  con caché persistente (por defecto en Android; no desactivarla).
- Produce: `FamiliaActivity` con un `TextView` de estado (`R.id.txtEstadoFamilia`).

- [ ] **Paso 1: Añadir plugins y dependencias**; `./gradlew assembleDebug` → `BUILD SUCCESSFUL`.
- [ ] **Paso 2: Implementar `FamiliaRepo.uid()`** y, en `FamiliaActivity.onCreate`, llamarla con
  `lifecycleScope` y mostrar `"Conectado a Firebase ✓"` o `"No se pudo conectar: <mensaje>"`.
- [ ] **Paso 3: Botón "Modo Familia"** en `MainActivity` que abre `FamiliaActivity`.
- [ ] **Paso 4: Compilar** → APK generado.
- [ ] **Paso 5: Commit** — `git add -A app build.gradle.kts && git commit -m "Modo Familia: Firebase y sesión anónima"`

### Tarea 0.3: Banco de pruebas de reglas

**Archivos:**
- Crear: `firestore-tests/package.json` (devDependencies `firebase-tools`, `firebase`,
  `@firebase/rules-unit-testing`; script `"test": "firebase emulators:exec --only firestore --project demo-alarma --config ../firebase.json \"node --test\""`),
  `firestore-tests/reglas.test.mjs`
- Modificar: `.gitignore` (`firestore-tests/node_modules/`)

**Interfaces:**
- Produce: en `reglas.test.mjs`, helpers `como(uid)` (contexto autenticado), `anonimo()` (sin
  sesión) y `sembrar(fn)` (escribe datos saltándose las reglas con
  `withSecurityRulesDisabled`), usados por todas las pruebas de reglas posteriores.

- [ ] **Paso 1: Prueba** `sin sesión no se puede leer nada`: `assertFails(anonimo().doc("viajeros/x").get())`.
- [ ] **Paso 2: `npm install` y `npm test`** → pasa (las reglas niegan todo).
- [ ] **Paso 3: Commit** — `git commit -m "Modo Familia: pruebas de reglas con el emulador"`

### ✅ Prueba en tu teléfono (Fase 0)
1. Instalar desde Android Studio (▶ Run) o el APK compilado.
2. Pulsar **Modo Familia** → debe decir "Conectado a Firebase ✓".
3. En la consola de Firebase → Authentication → Usuarios: aparece un usuario **anónimo**.
4. La alarma de destino sigue funcionando como antes.

- [ ] **Fin de fase:** `git push origin master`

---

# Fase 1 — Vinculación (publica v1.2)

Al terminar: dos teléfonos se vinculan con código o QR, el viajero acepta y elige contacto
principal, y cualquiera de los dos puede desvincularse. Las notificaciones de vinculación llegan en la
Fase 2 (cuando exista la escucha); aquí se ven en las listas.

### Tarea 1.1: Modelo, textos y validaciones

**Archivos:**
- Crear: `familia/Modelo.kt` (completo, según "Tipos compartidos"), `familia/Textos.kt`,
  `familia/Calculos.kt`
- Test: `familia/CalculosTest.kt`, `familia/TextosTest.kt`, `familia/Ayudas.kt` (ayudas de prueba:
  `ms(iso)` y `zdt(iso)` interpretan `"2026-12-10T07:52"` en la zona del sistema; `HORA`, `DIA`;
  `FixedRandom(n)`; `llegada(lugarId, iso)` y `estado(pausaHasta)` crean `Evento`/`EstadoViajero`
  de "Ana". En los ejemplos, `"…07:52"` abrevia `"2026-12-10T07:52"`.)

**Interfaces:**
- Produce en `Calculos.kt`:
  `fun generarCodigo(rnd: java.util.Random = java.security.SecureRandom()): String` (6 dígitos,
  con ceros a la izquierda); `fun codigoValido(s: String): Boolean`;
  `fun normalizarTelefono(s: String): String?` (devuelve `+` y solo dígitos, o `null` si no empieza
  por `+` o tiene menos de 8 o más de 15 dígitos).
- Produce en `Textos.kt` (`object Textos`): `hora(ms: Long, zona: ZoneId = ZoneId.systemDefault()): String`
  con formato `H:mm`; `vinculacion(familiar: String, viajero: String)`; `desvinculacion(viajero, familiar)`;
  `desvinculacionMenorDetalle(viajero)`; `consentimiento(familiar, telefono)`;
  `TELEFONO_INVALIDO`. Fases posteriores añaden funciones a este mismo objeto.

- [ ] **Paso 1: Pruebas que fallan**

```kotlin
@Test fun codigoTieneSeisDigitos() { assertEquals("000042", generarCodigo(FixedRandom(42))) } // FixedRandom: nextInt devuelve 42
@Test fun codigoValidoSoloSeisDigitos() {
    assertTrue(codigoValido("012345")); assertFalse(codigoValido("12345"))
    assertFalse(codigoValido("12a456")); assertFalse(codigoValido(" 123456"))
}
@Test fun telefonoSeNormaliza() {
    assertEquals("+56912345678", normalizarTelefono("+56 9 1234-5678"))
    assertNull(normalizarTelefono("9 1234 5678"))   // sin código de país
    assertNull(normalizarTelefono("+56 12"))         // muy corto
}
@Test fun textosDeVinculacion() {
    assertEquals("Mamá ahora recibe las llegadas de Ana", Textos.vinculacion("Mamá", "Ana"))
    assertEquals("Ana se desvinculó de Mamá", Textos.desvinculacion("Ana", "Mamá"))
    assertEquals("Ana se desvinculó; no se pueden verificar sus llegadas", Textos.desvinculacionMenorDetalle("Ana"))
    assertEquals("Mamá (+56912345678) quiere recibir avisos de tus llegadas.", Textos.consentimiento("Mamá", "+56912345678"))
    assertEquals("Escribe el número con código de país, por ejemplo +56 9 1234 5678", Textos.TELEFONO_INVALIDO)
}
@Test fun horaSinCeroInicial() { assertEquals("7:52", Textos.hora(ms("2026-12-10T07:52"))) }
```

- [ ] **Paso 2: Ejecutar pruebas Kotlin** → fallan (no compilan).
- [ ] **Paso 3: Implementar** `Modelo.kt`, las funciones de `Calculos.kt` y `Textos.kt` de arriba.
- [ ] **Paso 4: Ejecutar pruebas Kotlin** → pasan.
- [ ] **Paso 5: Commit** — `git commit -m "Modo Familia: modelo, textos y validaciones"`

### Tarea 1.2: Reglas de vinculación

**Archivos:**
- Modificar: `firestore.rules`
- Test: `firestore-tests/reglas.test.mjs`

**Interfaces:**
- Consume: helpers de la Tarea 0.3.
- Produce: reglas para `viajeros/{uid}`, `codigos/{codigo}` y `viajeros/{uid}/eventos/{id}`
  (tipos `vinculacion` y `desvinculacion`), y la regla de lectura de grupo
  `match /{ruta=**}/eventos/{id}` (`request.auth.uid in resource.data.familiares`).

- [ ] **Paso 1: Pruebas que fallan** (cada una un `test(...)` con `assertSucceeds`/`assertFails`):
  - `viajero crea su documento con esMenor=false, bloqueoPausa=false y familiares=[]` → OK; con
    `esMenor=true` → falla; con otro uid → falla.
  - `nombre de más de 40 caracteres` → falla.
  - `viajero crea código válido 10 min` → OK; `crear un código que ya existe` → falla (es update).
  - `cualquiera autenticado lee un código concreto` → OK; `listar códigos` → falla.
  - `familiar adjunta solicitud con su propio uid` → OK; `codigo vencido` → falla;
    `codigo ya usado` (solicitud no nula) → falla; `solicitud con uid ajeno` → falla.
  - `viajero acepta: añade familiar + evento vinculacion en un lote` → OK; `familiares con más de 10` → falla.
  - `familiar vinculado lee el documento del viajero` → OK; `extraño lo lee` → falla.
  - `viajero no puede cambiar esMenor ni bloqueoPausa` → falla; `familiar vinculado cambia esMenor` → OK.
  - `familiar se quita a sí mismo + crea su evento desvinculacion en un lote` → OK;
    `familiar quita a otro familiar` → falla; `familiar cambia otro campo al quitarse` → falla.
  - `viajero quita a un familiar + evento desvinculacion con la lista anterior` → OK.
  - `familiar recién desvinculado lee su evento desvinculacion` → OK.
  - `nadie modifica un evento` → falla; `horaServidor distinta de request.time` → falla.
- [ ] **Paso 2: `npm test`** → fallan.
- [ ] **Paso 3: Escribir las reglas.** Usar `request.resource.data.diff(resource.data).affectedKeys().hasOnly([...])`
  para limitar campos, `request.time` para `horaServidor` y `expira`, y `get()`/`getAfter()` del
  documento del viajero para comprobar la pertenencia al crear eventos.
- [ ] **Paso 4: `npm test`** → pasan.
- [ ] **Paso 5: Commit** — `git commit -m "Modo Familia: reglas de vinculación"`

### Tarea 1.3: Repositorio y almacenamiento local de la vinculación

**Archivos:**
- Modificar: `familia/FamiliaRepo.kt`
- Crear: `familia/PrefsFamilia.kt`

**Interfaces:**
- Produce en `PrefsFamilia` (`SharedPreferences` `"modo_familia"`, listas como JSON):
  `nombre(c)/setNombre`, `familiares(c): List<FamiliarLocal>`, `guardarFamiliar(c, f)`,
  `quitarFamiliar(c, uid)`, `setPrincipal(c, uid)`, `principal(c): FamiliarLocal?`.
- Produce en `FamiliaRepo` (todas `suspend`, lanzan la excepción de Firestore si fallan):
  - `crearCodigo(nombre: String): String` — asegura `viajeros/{uid}` (crea si no existe con los
    valores iniciales), crea `codigos/{c}`; si ya existe, reintenta con otro código (máx. 5).
  - `escucharSolicitud(codigo: String, alRecibir: (familiarUid, nombre, telefono, esMenor) -> Unit): ListenerRegistration`
  - `aceptar(codigo: String, familiarUid: String, familiarNombre: String)` — lote: `arrayUnion`
    en `familiares`, evento `vinculacion`, borra el código.
  - `rechazar(codigo: String)` — borra el código.
  - `enviarSolicitud(codigo, miNombre, telefono, esMenor)` — lanza `IllegalStateException` con texto
    en español si el código no existe, venció o ya se usó.
  - `escucharSeguidos(alCambiar: (List<EstadoViajero>) -> Unit): ListenerRegistration` —
    `viajeros` con `familiares array-contains uid`.
  - `marcarMenor(viajeroUid: String, esMenor: Boolean, miNombre: String)` — escribe también
    `menorPorNombre`; la lista lo muestra como "Luis (menor, según Mamá)".
  - `desvincularComoViajero(familiar: FamiliarLocal)` y `desvincularComoFamiliar(viajeroUid: String)`
    — lotes del diseño §6.2.
  - `escucharMiDocumento(alCambiar: (familiares: List<String>) -> Unit): ListenerRegistration` —
    el viajero detecta que un familiar se desvinculó y lo quita de `PrefsFamilia`.

- [ ] **Paso 1: Implementar** según las interfaces (sin pruebas unitarias: es acceso a Firebase; lo
  cubren las reglas y la prueba en el teléfono).
- [ ] **Paso 2: Compilar** → OK.
- [ ] **Paso 3: Commit** — `git commit -m "Modo Familia: repositorio de vinculación"`

### Tarea 1.4: Pantalla de vinculación

**Archivos:**
- Modificar: `familia/FamiliaActivity.kt`, `res/layout/activity_familia.xml`

**Interfaces:**
- Consume: Tareas 1.1 y 1.3.

Pantalla (tarjetas de Material, como `activity_main.xml`):

```
Modo Familia                         Tu nombre: Ana  ✎
── Quién recibe mis llegadas ─────────────────────────
  ★ Mamá  +56 9 1234 5678                  [Quitar]
    Papá  +56 9 8765 4321   [Hacer principal] [Quitar]
  [ + Vincular familiar ]
── A quién sigo ──────────────────────────────────────
  Luis (menor)                              [Dejar de seguir]
  [ + Seguir a alguien ]
```

- [ ] **Paso 1: Nombre:** si `PrefsFamilia.nombre` está vacío, diálogo "¿Cómo te llamas?" (1–40
  caracteres) antes de mostrar nada más.
- [ ] **Paso 2: Vincular familiar:** diálogo con el código en letra grande y su QR (ZXing
  `QRCodeWriter` → `Bitmap`), texto "Válido 10 minutos". Al llegar la solicitud, diálogo con
  `Textos.consentimiento`, casilla "Será mi contacto principal" (marcada si no hay ninguno) y botones
  **Aceptar** / **Rechazar**. Al aceptar, guardar `FamiliarLocal` con el teléfono de la solicitud.
- [ ] **Paso 3: Seguir a alguien:** diálogo con campo de código (botón "Escanear QR" con
  `GmsBarcodeScanning`), "Tu nombre" (precargado), "Tu teléfono" (validado con `normalizarTelefono`,
  error `Textos.TELEFONO_INVALIDO`) y casilla "Es menor de edad". Tras enviar: "Esperando a que acepte…";
  cuando aparece en `escucharSeguidos`, llamar a `marcarMenor` con lo marcado y mostrar "Vinculado ✓".
- [ ] **Paso 4: Quitar / Dejar de seguir / Hacer principal** con diálogo de confirmación.
  Si se quita al contacto principal, aviso "Elige un nuevo contacto principal".
- [ ] **Paso 5: Compilar** → OK.
- [ ] **Paso 6: Commit** — `git commit -m "Modo Familia: pantalla de vinculación"`

### ✅ Prueba en tus teléfonos (Fase 1)
Necesitas dos teléfonos Android (o un teléfono y el emulador de Android Studio). Llamaremos **V**
al viajero y **F** al familiar.
1. Publicar reglas (comando de la tabla).
2. En V: Modo Familia → nombre "Ana" → **Vincular familiar** → aparece código y QR.
3. En F: nombre "Mamá" → **Seguir a alguien** → escanear el QR, teléfono `9 1234 5678` → debe pedir
   el código de país; con `+56 9 1234 5678` → enviar.
4. En V aparece "Mamá (+56912345678) quiere recibir avisos de tus llegadas." → Aceptar → Mamá con ★.
5. En F, "Ana" aparece en "A quién sigo".
6. Repetir escribiendo el código a mano. Probar un código inventado → mensaje de error claro.
7. En F, **Dejar de seguir** → Ana desaparece en F y Mamá desaparece en V.
8. Vincular de nuevo y quitar desde V → desaparece en ambos.

- [ ] **Fin de fase:** publicar **v1.2** (versionCode 3) con notas "Modo Familia (vista previa):
  vinculación de familiares" y `git push origin master v1.2`.

---

# Fase 2 — Avisos de llegada

Al terminar: el viajero guarda lugares; al llegar, sus familiares reciben "📍 Ana llegó a Colegio ·
7:52", aunque el viajero no tuviera datos en ese momento. Ambos ven sus notificaciones permanentes.

### Tarea 2.1: Lógica y textos de llegada

**Archivos:** Modificar `Calculos.kt`, `Textos.kt`; Test `CalculosTest.kt`, `TextosTest.kt`

**Interfaces:**
- Produce: `fun debeAvisarLlegada(ultimaMs: Long?, ahoraMs: Long): Boolean` (no repetir el mismo
  lugar en menos de 2 horas); `Textos.llegadaFamiliar(viajero, lugar, horaMs)`,
  `Textos.llegadaViajero(lugar, horaMs)`, `Textos.modoActivo(familiares: List<String>, lugares: Int)`,
  `Textos.ESCUCHANDO`, `Textos.limiteViajero`, `Textos.limiteFamiliar`.

- [ ] **Paso 1: Pruebas que fallan**

```kotlin
@Test fun llegadaRepetidaEnElBordeNoAvisa() {
    assertTrue(debeAvisarLlegada(null, 0))
    assertFalse(debeAvisarLlegada(0, 2 * HORA - 1))
    assertTrue(debeAvisarLlegada(0, 2 * HORA))
}
@Test fun textosDeLlegada() {
    assertEquals("📍 Ana llegó a Colegio · 7:52", Textos.llegadaFamiliar("Ana", "Colegio", ms("…07:52")))
    assertEquals("📍 Llegaste a Colegio (7:52) · Avisando a tu familia…", Textos.llegadaViajero("Colegio", ms("…07:52")))
    assertEquals("Tus llegadas a 2 lugares se avisan a Mamá y Papá", Textos.modoActivo(listOf("Mamá", "Papá"), 2))
    assertEquals("Tus llegadas a 1 lugar se avisan a Mamá", Textos.modoActivo(listOf("Mamá"), 1))
    assertEquals("Recibiendo avisos de familia", Textos.ESCUCHANDO)
    assertEquals("El servicio gratuito alcanzó su límite de hoy. Tus avisos se enviarán en cuanto se renueve (a las 0:00 hora del Pacífico, EE. UU.)", Textos.limiteViajero)
    assertEquals("El servicio gratuito alcanzó su límite de hoy: puede que no recibas avisos hasta que se renueve", Textos.limiteFamiliar)
}
```
  (Con 3 o más nombres: "Mamá, Papá y Abuela".) El título de la notificación del viajero es
  `"Modo familia activo"`.

- [ ] **Paso 2: Ejecutar** → fallan. **Paso 3: Implementar.** **Paso 4: Ejecutar** → pasan.
- [ ] **Paso 5: Commit** — `git commit -m "Modo Familia: lógica y textos de llegada"`

### Tarea 2.2: Reglas de lugares, llegadas y limpieza

**Archivos:** Modificar `firestore.rules`; Test `reglas.test.mjs`

- [ ] **Paso 1: Pruebas que fallan:**
  - `viajero publica hasta 20 lugares {id, nombre≤40}` → OK; `21 lugares` → falla; `lugar con lat` → falla.
  - `viajero actualiza ultimaSenal = request.time` → OK; `ultimaSenal inventada` → falla.
  - `viajero crea evento llegada con lugarId de sus lugares y familiares = su lista actual` → OK;
    `familiares distinta de la lista actual` → falla; `tipo desconocido` → falla;
    `familiar crea un evento llegada` → falla.
  - `familiar consulta grupo eventos con array-contains de su uid` → OK; `sin el filtro` → falla.
  - `viajero borra sus eventos` → OK; `viajero borra códigos propios vencidos` → OK; `otro los borra` → falla.
  - `viajero lista sus códigos (where viajeroUid == uid)` → OK.
- [ ] **Paso 2:** `npm test` → fallan. **Paso 3:** reglas. **Paso 4:** `npm test` → pasan.
- [ ] **Paso 5: Commit** — `git commit -m "Modo Familia: reglas de llegadas"`

### Tarea 2.3: Lugares y geovallado múltiple

**Archivos:**
- Crear: `familia/LugaresActivity.kt`, `res/layout/activity_lugares.xml`
- Modificar: `GeofenceHelper.kt`, `GeofenceReceiver.kt`, `BootReceiver.kt`, `PrefsFamilia.kt`,
  `FamiliaRepo.kt`, `FamiliaActivity.kt` (botón "Mis lugares"), `AndroidManifest.xml`

**Interfaces:**
- Produce en `PrefsFamilia`: `lugares(c): List<Lugar>`, `guardarLugar`, `quitarLugar(c, id)`,
  `ultimaLlegada(c, lugarId): Long?`, `setUltimaLlegada(c, lugarId, ms)`.
- Produce en `FamiliaRepo`: `suspend fun publicarLugares(lugares: List<Lugar>)` (solo `id` y `nombre`).
- Produce en `GeofenceHelper`:
  `fun registrarLugares(ctx: Context, lugares: List<Lugar>)` — una `GeofencingRequest` aparte, con
  `setInitialTrigger(0)` (no avisar si ya está dentro), ids `"lugar:<id>"`, `NEVER_EXPIRE`, `ENTER`;
  `fun quitarLugar(ctx: Context, id: String)`;
  `desactivar(ctx)` pasa a quitar **solo** `"destino"` (`removeGeofences(listOf("destino"))`).
- `GeofenceReceiver`: para cada geocerca disparada, `"destino"` → comportamiento actual;
  `"lugar:<id>"` → si `debeAvisarLlegada`, guardar `ultimaLlegada`, mostrar la notificación del
  viajero (`Textos.llegadaViajero`) y encolar `EnviarEventoWorker` (Tarea 2.4). El error de
  geovallado sigue cancelando solo la alarma de destino.
- `BootReceiver`: además, `registrarLugares` si hay lugares y familiares.

- [ ] **Paso 1: `LugaresActivity`:** mapa osmdroid configurado como en `MainActivity`; tocar el mapa
  → diálogo nombre (1–40) y radio (100 m a 1 km, por defecto 200 m) → guardar, `registrarLugares`
  y `publicarLugares`. Lista con "Quitar". Máximo 20 lugares. Pedir los permisos de ubicación como
  `MainActivity.activar()` (reutilizar el mismo orden y los mismos textos).
- [ ] **Paso 2: Geovallado múltiple** según las interfaces.
- [ ] **Paso 3: Compilar** → OK.
- [ ] **Paso 4: Commit** — `git commit -m "Modo Familia: lugares y geovallado múltiple"`

### Tarea 2.4: Envío de eventos, mantenimiento y notificaciones del viajero

**Archivos:**
- Crear: `familia/EnviarEventoWorker.kt`, `familia/MantenimientoWorker.kt`,
  `familia/Notificaciones.kt`, `familia/FamiliaReceiver.kt`
- Modificar: `FamiliaRepo.kt`, `FamiliaActivity.kt`, `AndroidManifest.xml`

**Interfaces:**
- Produce: `EnviarEventoWorker.encolar(ctx, e: Evento)` — trabajo único `"evento-<uuid>"`, restricción
  `NetworkType.CONNECTED`, datos del `Evento` en `inputData`. `doWork`: `FamiliaRepo.escribirEvento(e)`;
  si la excepción es `FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED` → notificación
  `Textos.limiteViajero` (una vez por día) y `Result.retry()`; si `PERMISSION_DENIED` →
  `Result.failure()` y registro en el log; otro error → `retry()`.
- Produce: `suspend fun FamiliaRepo.escribirEvento(e: Evento)` — lee la lista `familiares` actual,
  y en un lote crea el evento (`horaServidor = serverTimestamp()`) y actualiza `ultimaSenal`.
- Produce: `MantenimientoWorker.programar(ctx)` — periódico de 6 h, `CONNECTED`, nombre único
  `"mantenimiento"`, `KEEP`. `doWork`: `ultimaSenal`, borra sus eventos con `horaServidor` de hace
  más de 30 días (de 100 en 100) y sus códigos vencidos. Se programa al aceptar el primer familiar.
- Produce en `Notificaciones`: canales `"familia_estado"` (baja), `"familia_avisos"` (normal),
  `"familia_alertas"` (alta); `mostrarModoActivo(ctx)` (fija, `setOngoing`, `setDeleteIntent` →
  `FamiliaReceiver` con acción `REMOSTRAR` que la vuelve a mostrar), `ocultarModoActivo(ctx)`,
  `mostrarLlegadaViajero(ctx, lugar: Lugar, horaMs)`, `mostrar(ctx, canal, titulo, texto)`.
- La notificación "Modo familia activo" aparece mientras haya al menos un familiar; se actualiza al
  cambiar familiares o lugares, y al abrir `FamiliaActivity` y `MainActivity`.

- [ ] **Paso 1: Implementar** según las interfaces.
- [ ] **Paso 2: Compilar** → OK.
- [ ] **Paso 3: Commit** — `git commit -m "Modo Familia: envío de avisos y mantenimiento"`

### Tarea 2.5: Escucha del familiar

**Archivos:**
- Crear: `familia/EscuchaFamiliaService.kt`
- Modificar: `PrefsFamilia.kt`, `FamiliaRepo.kt`, `BootReceiver.kt`, `FamiliaActivity.kt`,
  `AndroidManifest.xml` (servicio `foregroundServiceType="remoteMessaging"`, permisos
  `FOREGROUND_SERVICE_REMOTE_MESSAGING` y `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`)

**Interfaces:**
- Produce: `EscuchaFamiliaService.iniciar(ctx)` / `detener(ctx)`. En `onStartCommand`:
  `startForeground` con `Textos.ESCUCHANDO` (canal `familia_estado`), y dos listeners:
  1. `FamiliaRepo.escucharEventos(desde: Long, alRecibir: (Evento) -> Unit)` — grupo `eventos`,
     `familiares array-contains uid`, `horaServidor > desde`, orden ascendente.
  2. `escucharSeguidos` (Tarea 1.3) → guarda cada `EstadoViajero` con `PrefsFamilia.guardarEstado`.
- Al recibir un evento: guardar `PrefsFamilia.setUltimaVista(horaServidor)`; las llegadas se guardan
  con `PrefsFamilia.guardarLlegada(e)` (se conservan 3 días); notificar:
  `LLEGADA` → `familia_avisos` con `Textos.llegadaFamiliar`; `VINCULACION` → `Textos.vinculacion`;
  `DESVINCULACION` → `Textos.desvinculacion`, en `familia_alertas` si el viajero es menor según el
  último `EstadoViajero` guardado. Los demás tipos se agregan en fases posteriores.
- La primera vez, `desde` = ahora (no inundar con avisos viejos).
- Error del listener `RESOURCE_EXHAUSTED` → notificación `Textos.limiteFamiliar` (una vez por día) y
  reintento a los 15 min; otros errores → reintento a los 60 s.
- Se inicia al aparecer el primer seguido, al abrir la app y en `BootReceiver`; se detiene si ya no
  se sigue a nadie. Al seguir al primer viajero, pedir la exclusión de la optimización de batería
  (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) tras un diálogo que explique por qué.

- [ ] **Paso 1: Implementar.** **Paso 2: Compilar.**
- [ ] **Paso 3: Commit** — `git commit -m "Modo Familia: escucha de avisos en el teléfono del familiar"`

### ✅ Prueba en tus teléfonos (Fase 2)
1. Publicar reglas **e índices**; esperar a que el índice diga "Habilitado" en la consola.
2. V y F vinculados (Fase 1). F muestra la notificación fija "Recibiendo avisos de familia", y F
   recibe "Mamá ahora recibe las llegadas de Ana".
3. En V: **Mis lugares** → crear "Prueba" a unos 300 m, radio 200 m. V muestra "Modo familia activo".
   Si V ya está dentro de la zona al crearla, **no** debe llegar ningún aviso.
4. Caminar hasta "Prueba" con V bloqueado → en V "📍 Llegaste a Prueba…" y en F "📍 Ana llegó a
   Prueba · H:mm" (puede tardar 1–2 min).
5. Volver a entrar a la zona antes de 2 horas → no llega un segundo aviso.
6. **Sin conexión:** borrar y crear otra zona, activar el modo avión en V, entrar a la zona →
   aviso local en V; quitar el modo avión → F recibe el aviso con la **hora de llegada**, no la de envío.
7. Reiniciar V → la zona sigue funcionando y no llega un aviso falso al encender.
8. Deslizar para quitar "Modo familia activo" en V → vuelve a aparecer.
9. La alarma de destino sigue funcionando y al sonar **no** borra los lugares.

- [ ] **Fin de fase:** `git push origin master`

---

# Fase 3 — WhatsApp y SMS (publica v1.3)

### Tarea 3.1: Botones en la notificación de llegada

**Archivos:** Modificar `Calculos.kt`, `Textos.kt`, `Notificaciones.kt`; Test `CalculosTest.kt`, `TextosTest.kt`

**Interfaces:**
- Produce: `fun uriWhatsApp(telefono: String, texto: String): String` y
  `fun uriSms(telefono: String): String`; `Textos.mensajeLlegada(lugar, horaMs)`;
  `Textos.SIN_PRINCIPAL`.
- `mostrarLlegadaViajero` añade las acciones **Avisar por WhatsApp** (`ACTION_VIEW` con
  `uriWhatsApp`) y **Avisar por SMS** (`ACTION_SENDTO` con `uriSms` y extra `sms_body`), dirigidas a
  `PrefsFamilia.principal`. Sin contacto principal: sin botones y el texto `Textos.SIN_PRINCIPAL`.

- [ ] **Paso 1: Pruebas que fallan**

```kotlin
@Test fun enlacesDeMensajes() {
    assertEquals("https://wa.me/56912345678?text=Llegu%C3%A9%20a%20Colegio%20a%20las%207%3A52",
        uriWhatsApp("+56912345678", "Llegué a Colegio a las 7:52"))
    assertEquals("smsto:+56912345678", uriSms("+56912345678"))
    assertEquals("Llegué a Colegio a las 7:52", Textos.mensajeLlegada("Colegio", ms("…07:52")))
    assertEquals("Elige un contacto principal en Modo Familia para avisar por WhatsApp o SMS", Textos.SIN_PRINCIPAL)
}
```
  (Codificar con `URLEncoder` y reemplazar `+` por `%20`.)
- [ ] **Paso 2–4:** fallan → implementar → pasan.
- [ ] **Paso 5: Commit** — `git commit -m "Modo Familia: avisar por WhatsApp y SMS"`

### ✅ Prueba en tu teléfono (Fase 3)
1. Llegar a un lugar en V → la notificación trae **Avisar por WhatsApp** y **Avisar por SMS**.
2. WhatsApp abre el chat del contacto principal con "Llegué a … a las …" escrito; SMS abre la app de
   mensajes igual. Ninguno se envía solo.
3. Con un teléfono sin WhatsApp: el botón abre la página de WhatsApp en el navegador (aceptable).
4. Quitar el contacto principal → la notificación no trae botones y muestra el texto de ayuda.

- [ ] **Fin de fase:** publicar **v1.3** (versionCode 4) con notas "Avisos de llegada a la familia,
  WhatsApp y SMS" y `git push origin master v1.3`.

---

# Fase 4 — Pausa y bloqueo para menores

### Tarea 4.1: Cálculo y textos de la pausa

**Archivos:** Modificar `Calculos.kt`, `Textos.kt`; Test correspondientes

**Interfaces:**
- Produce: `fun finPausa(ahora: ZonedDateTime, opcion: OpcionPausa): ZonedDateTime`;
  `Textos.pausa(viajero, hastaMs)`, `Textos.reanudacion(viajero)`, `Textos.bloqueoActivo(familiar)`,
  `Textos.pausaRechazada`.

- [ ] **Paso 1: Pruebas que fallan**

```kotlin
@Test fun hastaMananaEsLasSeisSiguientes() {
    assertEquals(zdt("2026-12-11T06:00"), finPausa(zdt("2026-12-10T15:30"), OpcionPausa.HASTA_MANANA))
    assertEquals(zdt("2026-12-10T06:00"), finPausa(zdt("2026-12-10T02:00"), OpcionPausa.HASTA_MANANA))
    assertEquals(zdt("2026-12-10T16:30"), finPausa(zdt("2026-12-10T15:30"), OpcionPausa.UNA_HORA))
    assertEquals(zdt("2026-12-10T18:30"), finPausa(zdt("2026-12-10T15:30"), OpcionPausa.TRES_HORAS))
}
@Test fun textosDePausa() {
    assertEquals("Ana pausó el Modo Familia hasta las 15:30", Textos.pausa("Ana", ms("…15:30")))
    assertEquals("Ana reactivó el Modo Familia", Textos.reanudacion("Ana"))
    assertEquals("Mamá bloqueó la pausa", Textos.bloqueoActivo("Mamá"))
    assertEquals("Tu familia bloqueó la pausa; el Modo Familia sigue activo", Textos.pausaRechazada)
}
```
- [ ] **Paso 2–4:** fallan → implementar → pasan. **Paso 5: Commit.**

### Tarea 4.2: Reglas de pausa y bloqueo

**Archivos:** Modificar `firestore.rules`; Test `reglas.test.mjs`

- [ ] **Paso 1: Pruebas que fallan:**
  - `viajero sin bloqueo escribe pausaHasta y evento pausa` → OK.
  - `viajero con bloqueo escribe pausaHasta futura` → falla; `… crea evento pausa` → falla.
  - `viajero con bloqueo pone pausaHasta = null y crea evento reanudacion` → OK.
  - `familiar activa bloqueo con su nombre si esMenor` → OK; `si no esMenor` → falla.
  - `viajero desactiva su bloqueo` → falla.
- [ ] **Paso 2–4:** fallan → reglas → pasan. **Paso 5: Commit.**

### Tarea 4.3: Pausa en el teléfono del viajero

**Archivos:** Modificar `PrefsFamilia.kt`, `FamiliaRepo.kt`, `GeofenceReceiver.kt`,
`Notificaciones.kt`, `FamiliaReceiver.kt`, `FamiliaActivity.kt`, `EnviarEventoWorker.kt`

**Interfaces:**
- Produce: `PrefsFamilia.pausaHasta(c): Long?` / `setPausaHasta`;
  `FamiliaRepo.pausar(ctx, opcion)` y `FamiliaRepo.reanudar(ctx)` — guardan localmente, actualizan
  `pausaHasta` en Firestore (la caché lo envía al volver la conexión) y encolan el evento con
  `EnviarEventoWorker`; `pausar` programa con `AlarmManager.setAndAllowWhileIdle` la acción
  `FIN_PAUSA` de `FamiliaReceiver`, que llama a `reanudar`.
- Durante la pausa, `GeofenceReceiver` no avisa llegadas y "Modo familia activo" muestra
  "En pausa hasta las H:mm" con el botón **Reanudar**; fuera de pausa muestra **Pausar**.
- Si se conoce `bloqueoPausa = true`, el botón Pausar no aparece y se muestra
  `Textos.bloqueoActivo(bloqueoPorNombre)`.
- Si `EnviarEventoWorker` recibe `PERMISSION_DENIED` en un evento `PAUSA`: deshacer la pausa local y
  notificar `Textos.pausaRechazada`.

- [ ] **Paso 1: Implementar.** **Paso 2: Compilar.** **Paso 3: Commit.**

### Tarea 4.4: Bloqueo y avisos de pausa en el teléfono del familiar

**Archivos:** Modificar `FamiliaRepo.kt`, `FamiliaActivity.kt`, `EscuchaFamiliaService.kt`

**Interfaces:**
- Produce: `FamiliaRepo.bloquearPausa(viajeroUid, activo: Boolean)` (escribe `bloqueoPorNombre`).
- En "A quién sigo", para menores: interruptor **Bloquear pausa** con "Bloqueado por <nombre>", e
  interruptor **Es menor de edad**.
- La escucha notifica `PAUSA` → `Textos.pausa`, `REANUDACION` → `Textos.reanudacion` (canal
  `familia_avisos`).

- [ ] **Paso 1: Implementar.** **Paso 2: Compilar.** **Paso 3: Commit.**

### ✅ Prueba en tus teléfonos (Fase 4)
1. Publicar reglas.
2. En V: **Pausar 1 hora** → F recibe "Ana pausó el Modo Familia hasta las …". Llegar a un lugar →
   no llega aviso. **Reanudar** → F recibe "Ana reactivó el Modo Familia".
3. Pausar con el modo avión activado en V → F recibe el aviso al volver la conexión.
4. En F, marcar a Ana como menor y **Bloquear pausa** → en V desaparece "Pausar" y aparece
   "Mamá bloqueó la pausa".
5. Pausa que termina sola: pausar 1 hora y esperar → F recibe la reactivación.

- [ ] **Fin de fase:** `git push origin master`

---

# Fase 5 — Ubicación apagada y señal de vida (publica v1.4)

### Tarea 5.1: Lógica y textos de señal de vida y ubicación

**Archivos:** Modificar `Calculos.kt`, `Textos.kt`; Test correspondientes

**Interfaces:**
- Produce: `fun accionSenal(ultimaSenalMs: Long?, ahoraMs: Long, yaAvisado: Boolean): AccionSenal`
  (umbral 24 h; `null` cuenta como sin datos → `NADA`); `fun abandonado(ultimaSenalMs: Long?, ahoraMs: Long): Boolean`
  (más de 90 días); `Textos.ubicacionApagada(v)`, `Textos.ubicacionActivada(v)`,
  `Textos.sinSenal(v)`, `Textos.SIN_SENAL_DETALLE`, `Textos.volvioSenal(v)`.

- [ ] **Paso 1: Pruebas que fallan**

```kotlin
@Test fun senalDeVida() {
    assertEquals(AccionSenal.NADA, accionSenal(0, 24 * HORA - 1, false))
    assertEquals(AccionSenal.AVISAR_SIN_SENAL, accionSenal(0, 24 * HORA, false))
    assertEquals(AccionSenal.NADA, accionSenal(0, 30 * HORA, true))
    assertEquals(AccionSenal.AVISAR_VOLVIO, accionSenal(29 * HORA, 30 * HORA, true))
    assertEquals(AccionSenal.NADA, accionSenal(null, 30 * HORA, false))
    assertTrue(abandonado(0, 90 * DIA + 1)); assertFalse(abandonado(0, 90 * DIA))
}
@Test fun textosDeSenalYUbicacion() {
    assertEquals("Ana apagó la ubicación; no se pueden verificar sus llegadas", Textos.ubicacionApagada("Ana"))
    assertEquals("Ana volvió a activar la ubicación", Textos.ubicacionActivada("Ana"))
    assertEquals("No hay señal de Ana desde hace 24 horas", Textos.sinSenal("Ana"))
    assertEquals("Puede que su teléfono esté apagado, sin conexión o que se haya desinstalado la app", Textos.SIN_SENAL_DETALLE)
    assertEquals("Ana volvió a dar señal", Textos.volvioSenal("Ana"))
}
```
- [ ] **Paso 2–4:** fallan → implementar → pasan. **Paso 5: Commit.**

### Tarea 5.2: Ubicación apagada o sin permiso en el viajero

**Archivos:** Modificar `GeofenceReceiver.kt`, `FamiliaReceiver.kt`, `MantenimientoWorker.kt`,
`PrefsFamilia.kt`, `AndroidManifest.xml` (filtro `android.location.PROVIDERS_CHANGED` en
`FamiliaReceiver`, está exento de la restricción de difusiones implícitas), `firestore.rules`,
`reglas.test.mjs`

**Interfaces:**
- Produce: `PrefsFamilia.ubicacionAvisada(c)` / `setUbicacionAvisada` (evita repetir el aviso).
- Al detectar ubicación no disponible (error de geovallado, `PROVIDERS_CHANGED` con ubicación
  apagada, o `MantenimientoWorker` sin `ACCESS_BACKGROUND_LOCATION` o con ubicación apagada) y si
  hay familiares: si no se avisó, encolar `UBICACION_APAGADA` y marcar el aviso.
- Al volver (ubicación encendida y permiso concedido) con el aviso marcado: `registrarLugares`,
  encolar `UBICACION_ACTIVADA` y desmarcar.
- Reglas: el viajero puede crear eventos de estos dos tipos (prueba de reglas por tipo).

- [ ] **Paso 1: Prueba de reglas que falla** para los dos tipos → **Paso 2:** reglas → pasan.
- [ ] **Paso 3: Implementar.** **Paso 4: Compilar.** **Paso 5: Commit.**

### Tarea 5.3: Sin señal y limpieza de abandonados en el familiar

**Archivos:** Crear `familia/SinSenalWorker.kt`; Modificar `EscuchaFamiliaService.kt`,
`PrefsFamilia.kt`, `FamiliaRepo.kt`, `firestore.rules`, `reglas.test.mjs`

**Interfaces:**
- Produce: `SinSenalWorker.programar(ctx)` — periódico de 1 h, `CONNECTED`, nombre único
  `"sin-senal"`. `doWork`: lee del **servidor** los viajeros seguidos; por cada uno aplica
  `accionSenal` con `PrefsFamilia.sinSenalAvisado(uid)` y notifica `Textos.sinSenal` +
  `SIN_SENAL_DETALLE` (`familia_alertas`) o `Textos.volvioSenal` (`familia_avisos`); si
  `abandonado`, borra sus eventos y luego su documento con `FamiliaRepo.borrarAbandonado(uid)`.
- La escucha notifica `UBICACION_APAGADA` (`familia_alertas`) y `UBICACION_ACTIVADA` (`familia_avisos`).
- Reglas: `familiar borra eventos y documento de un viajero con ultimaSenal de hace más de 90 días` → OK;
  `con 89 días` → falla.

- [ ] **Paso 1: Pruebas de reglas que fallan** → **Paso 2:** reglas → pasan.
- [ ] **Paso 3: Implementar.** **Paso 4: Compilar.** **Paso 5: Commit.**

### ✅ Prueba en tus teléfonos (Fase 5)
1. Publicar reglas.
2. En V, apagar la ubicación → F recibe "Ana apagó la ubicación…". Encenderla → F recibe "Ana volvió a
   activar la ubicación" y los lugares vuelven a funcionar.
3. En V, cambiar el permiso de ubicación a "Solo mientras se usa la app" → como mucho 6 h después, F
   recibe el aviso de ubicación.
4. Apagar V de un día para otro (más de 24 h) → F recibe "No hay señal de Ana desde hace 24 horas";
   al encender V → "Ana volvió a dar señal".

- [ ] **Fin de fase:** publicar **v1.4** (versionCode 5) con notas "Pausa, bloqueo para menores,
  avisos de ubicación y señal de vida" y `git push origin master v1.4`.

---

# Fase 6 — Alertas de no llegada (publica v1.5)

### Tarea 6.1: Lógica de horarios

**Archivos:** Modificar `Calculos.kt`, `Textos.kt`; Test correspondientes

**Interfaces:**
- Produce:
  - `fun proximoDisparo(h: Horario, ahora: ZonedDateTime): ZonedDateTime?` — el siguiente día de
    `h.dias` a `h.horaLimite`, estrictamente después de `ahora`; `null` si `dias` está vacío.
  - `fun decidirNoLlegada(h: Horario, limite: ZonedDateTime, llegadas: List<Evento>, estado: EstadoViajero?, desvinculado: Boolean): ResultadoNoLlegada`
    — orden: (1) una `LLEGADA` de ese viajero y lugar con `horaEvento` entre el inicio de ese día y
    `limite` (inclusive) → `Llego`; (2) `desvinculado` → `Desvinculado`; (3) `estado.pausaHasta > limite`
    → `EnPausa`; (4) → `SinAviso`.
  - `fun llegadaCancelaAlarma(h: Horario, limite: ZonedDateTime, e: Evento): Boolean`.
  - Textos: `noLlegadaTitulo(v, lugar)`, `NO_LLEGADA_DETALLE`, `enPausaSinVerificar(v)`,
    `llegoTarde(v, lugar, horaMs)`, `borrarHorarios(v)`.

- [ ] **Paso 1: Pruebas que fallan**

```kotlin
val h = Horario("h", "ana", "Ana", "col", "Colegio", setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY), LocalTime.of(7, 55))
@Test fun proximoDisparoSaltaFinDeSemana() {
    assertEquals(zdt("2026-12-14T07:55"), proximoDisparo(h, zdt("2026-12-11T08:00"))) // vie → lun
    assertEquals(zdt("2026-12-11T07:55"), proximoDisparo(h, zdt("2026-12-11T07:54")))
    assertNull(proximoDisparo(h.copy(dias = emptySet()), zdt("2026-12-11T07:54")))
}
@Test fun proximoDisparoConCambioDeHorario() {  // America/Santiago, 2026-09-06 00:00 → 01:00
    val z = ZoneId.of("America/Santiago")
    val h0 = h.copy(dias = DayOfWeek.values().toSet(), horaLimite = LocalTime.of(7, 55))
    assertEquals(ZonedDateTime.of(2026, 9, 6, 7, 55, 0, 0, z), proximoDisparo(h0, ZonedDateTime.of(2026, 9, 5, 22, 0, 0, 0, z)))
}
@Test fun soloCuentaLlegadaDeHoyHastaElLimite() {
    val lim = zdt("2026-12-10T07:55")
    assertEquals(ResultadoNoLlegada.Llego(ms("2026-12-10T07:55")), decidirNoLlegada(h, lim, listOf(llegada("col", "2026-12-10T07:55")), null, false))
    assertEquals(ResultadoNoLlegada.SinAviso, decidirNoLlegada(h, lim, listOf(llegada("col", "2026-12-10T07:56")), null, false))
    assertEquals(ResultadoNoLlegada.SinAviso, decidirNoLlegada(h, lim, listOf(llegada("col", "2026-12-09T07:50")), null, false))
    assertEquals(ResultadoNoLlegada.SinAviso, decidirNoLlegada(h, lim, listOf(llegada("casa", "2026-12-10T07:50")), null, false))
}
@Test fun pausaYDesvinculacion() {
    val lim = zdt("2026-12-10T07:55")
    assertEquals(ResultadoNoLlegada.EnPausa, decidirNoLlegada(h, lim, emptyList(), estado(pausaHasta = ms("2026-12-10T09:00")), false))
    assertEquals(ResultadoNoLlegada.SinAviso, decidirNoLlegada(h, lim, emptyList(), estado(pausaHasta = ms("2026-12-10T07:00")), false))
    assertEquals(ResultadoNoLlegada.Desvinculado, decidirNoLlegada(h, lim, emptyList(), estado(pausaHasta = ms("2026-12-10T09:00")), true))
}
@Test fun llegadaTardiaCancelaSoloSiEsAntesDelLimite() {
    val lim = zdt("2026-12-10T07:55")
    assertTrue(llegadaCancelaAlarma(h, lim, llegada("col", "2026-12-10T07:52")))
    assertFalse(llegadaCancelaAlarma(h, lim, llegada("col", "2026-12-10T08:10")))
}
@Test fun textosDeNoLlegada() {
    assertEquals("No ha llegado aviso de Ana en Colegio", Textos.noLlegadaTitulo("Ana", "Colegio"))
    assertEquals("Puede que no haya llegado o que su teléfono no tenga conexión", Textos.NO_LLEGADA_DETALLE)
    assertEquals("Ana tiene el Modo Familia en pausa; no se puede verificar su llegada", Textos.enPausaSinVerificar("Ana"))
    assertEquals("✅ Ana llegó a Colegio (7:52)", Textos.llegoTarde("Ana", "Colegio", ms("…07:52")))
    assertEquals("Borrar horarios de Ana", Textos.borrarHorarios("Ana"))
}
```
- [ ] **Paso 2–4:** fallan → implementar → pasan. **Paso 5: Commit.**

### Tarea 6.2: Horarios y programación de alarmas

**Archivos:** Crear `familia/ProgramadorNoLlegada.kt`; Modificar `PrefsFamilia.kt`,
`FamiliaActivity.kt`, `BootReceiver.kt` (más acciones `TIME_SET`, `TIMEZONE_CHANGED`),
`AndroidManifest.xml` (`USE_EXACT_ALARM`; `SCHEDULE_EXACT_ALARM` con `maxSdkVersion="32"`)

**Interfaces:**
- Produce: `PrefsFamilia.horarios(c)`, `guardarHorario`, `quitarHorario(c, id)`,
  `quitarHorariosDe(c, viajeroUid)`, `desvinculado(c, uid)` / `setDesvinculado`.
- Produce: `ProgramadorNoLlegada.reprogramarTodo(ctx)` y `programar(ctx, h: Horario)` —
  `AlarmManager.setAlarmClock` en `proximoDisparo`, `PendingIntent` a `FamiliaReceiver` con acción
  `NO_LLEGADA`, extra `horarioId`, `requestCode = h.id.hashCode()`; `cancelar(ctx, h)`.
- En "A quién sigo", botón **Horarios** por viajero: lista y diálogo para crear (lugar de
  `EstadoViajero.lugares`, días L M X J V S D, hora con `TimePickerDialog`).
- Al recibir una `DESVINCULACION` de un viajero: si era menor → `setDesvinculado(uid)` y los horarios
  se conservan; si era adulto → `quitarHorariosDe` y notificación "Se borraron los horarios de <v>"
  (decisión mía: el diseño no fija qué pasa con los adultos).

- [ ] **Paso 1: Implementar.** **Paso 2: Compilar.** **Paso 3: Commit.**

### Tarea 6.3: Comprobación a la hora límite y alarma

**Archivos:** Modificar `FamiliaReceiver.kt`, `FamiliaRepo.kt`, `EscuchaFamiliaService.kt`,
`AlarmService.kt`, `AlarmActivity.kt`, `res/layout/activity_alarm.xml`

**Interfaces:**
- Produce: `AlarmService.iniciar(ctx, titulo: String = "¡Estás llegando a tu destino!", detalle: String = Prefs.nombre(ctx), horarioId: String? = null, borrarDeUid: String? = null, borrarDeNombre: String? = null)`
  y `AlarmService.horarioSonando: String?`. La alarma de destino sigue llamando a `iniciar(ctx)` y
  se ve igual que hoy.
- `AlarmActivity` muestra el título y el detalle recibidos y, si llega `borrarDeUid`, el botón
  `Textos.borrarHorarios(nombre)` que llama a `quitarHorariosDe`, cancela sus alarmas y detiene la
  alarma.
- Produce: `suspend fun FamiliaRepo.llegadasDeHoy(viajeroUid: String, desde: Long): List<Evento>` —
  intenta el servidor con un tiempo límite de 20 s; si falla, la caché.
- `FamiliaReceiver` con `NO_LLEGADA` (usar `goAsync`): buscar el horario; combinar
  `llegadasDeHoy` con `PrefsFamilia` (llegadas locales); `decidirNoLlegada` y:
  `SinAviso` → `AlarmService.iniciar` con `noLlegadaTitulo` / `NO_LLEGADA_DETALLE`;
  `Desvinculado` → alarma con `noLlegadaTitulo` / `desvinculacionMenorDetalle` y botón de borrar;
  `EnPausa` → notificación suave `enPausaSinVerificar`; `Llego` → nada. Siempre reprogramar el
  siguiente disparo.
- En la escucha, al recibir una `LLEGADA`: si `AlarmService.horarioSonando` corresponde y
  `llegadaCancelaAlarma` → `AlarmService.detener` y notificación `Textos.llegoTarde`.

- [ ] **Paso 1: Implementar.** **Paso 2: Compilar y ejecutar todas las pruebas Kotlin** → pasan.
- [ ] **Paso 3: Commit.**

### ✅ Prueba en tus teléfonos (Fase 6)
1. En F, horario para Ana en "Prueba", hoy, con la hora límite dentro de 5 minutos. No ir → a la hora
   suena la alarma roja "No ha llegado aviso de Ana en Prueba".
2. Repetir yendo antes de la hora → no suena.
3. Repetir con V en modo avión, entrar a la zona antes de la hora y quitar el modo avión después de
   la hora límite → suena, y al llegar el aviso se apaga sola con "✅ Ana llegó a Prueba (H:mm)".
4. Con V en pausa → solo notificación suave.
5. Marcar a Ana como menor, desvincularla desde V, esperar la hora → alarma con "Ana se desvinculó; no
   se pueden verificar sus llegadas" y el botón **Borrar horarios de Ana**, que los borra.
6. Reiniciar F → los horarios siguen programados.
7. La alarma de destino sigue funcionando igual.

- [ ] **Fin de fase:** publicar **v1.5** (versionCode 6) con notas "Alertas de no llegada" y
  `git push origin master v1.5`.
