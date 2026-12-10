# Modo Familia — Diseño

Fecha: 2026-12-09 · Estado: revisado, pendiente de aprobación

## 1. Intención

Que un familiar (padre, madre, cuidador) se entere de que su viajero (un hijo o un adulto mayor)
**llegó a un lugar acordado** —colegio, casa, trabajo— sin que nadie tenga que acordarse de avisar,
y que se entere también cuando **no llegó a tiempo**. Todo esto sin rastreo: el familiar nunca ve
la ubicación en vivo, solo llegadas a lugares que el viajero aceptó, y el viajero siempre sabe que
el modo está activo.

## 2. Objetivos, no objetivos y anti-objetivos

**Objetivos**
- Dos roles en la misma app: **Viajero** y **Familiar**.
- Vinculación con código de 6 dígitos o QR. Relación de muchos a muchos: un viajero puede tener
  varios familiares (mamá y papá) y un familiar puede seguir a varios viajeros (dos hijos).
- Aviso automático de llegada a **todos** los familiares vinculados: nombre, lugar y hora.
- Funciona sin conexión: el aviso se guarda y sale cuando vuelve internet.
- Botones "Avisar por WhatsApp" y "Avisar por SMS" con el texto ya escrito, dirigidos al
  **contacto principal**.
- Pausa con duración, bloqueable para menores, y nunca secreta.
- Alerta de no llegada a una hora límite, calculada solo en el teléfono del familiar.
- Todo en español, más una guía paso a paso para crear el proyecto de Firebase.

**No objetivos (por ahora)**
- Ubicación en vivo, historial de recorridos, mapa del viajero en el teléfono del familiar.
- Avisos de salida de un lugar.
- Vincular una cuenta de Google (queda preparado, ver §6.1).
- iOS o versión web.

**Anti-objetivos (sería un fracaso aunque funcione)**
- Cualquier forma de rastreo oculto: que el viajero no sepa que el modo está activo, o que una
  pausa, una desvinculación o una ubicación apagada pasen en silencio.
- Cualquier costo: nada que requiera el plan Blaze o una tarjeta.
- Que la alarma de no llegada afirme algo que no sabe (ver §5.6).
- Romper la alarma de destino que ya existe.

## 3. Restricciones

- **Firebase plan Spark (gratis):** sin Cloud Functions, así que no hay ningún servidor que envíe
  notificaciones. Límites diarios: 50 000 lecturas, 20 000 escrituras y 20 000 borrados en
  Firestore, **compartidos por todos los usuarios**: hay un único proyecto de Firebase (el del
  autor) y el APK publicado en GitHub lo usa. Alcanza para unos cientos de familias si se borran
  los datos viejos (§6.7).
- **No se mete en el APK ninguna llave de servidor de FCM.** Cualquiera podría extraerla y enviar
  avisos falsos.
- **App Check no es posible:** la app se distribuye como APK en GitHub, y Play Integrity no
  reconoce apps instaladas fuera de Play. Por eso la seguridad depende por completo de las
  reglas de Firestore (§6.4).
- La app existente usa Kotlin, vistas XML clásicas (sin Compose), `SharedPreferences` (`Prefs`),
  `minSdk 26` y `targetSdk 34`. Se mantiene ese estilo; no se reescribe nada.
- El geovallado actual registra una sola zona (`"destino"`), de un solo uso, y
  `GeofenceHelper.desactivar` borra **todas** las zonas del `PendingIntent`. Eso debe cambiar.

## 4. Enfoques considerados

Comunes a todos: misma app, Firestore y Cloud Messaging en plan Spark, el familiar escucha con un
servicio en primer plano, los avisos salen con WorkManager y las alertas de no llegada usan
`AlarmManager`.

**Cómo recibe el familiar los avisos** (elegido por el usuario: **A**)
- **A — Escucha continua:** un servicio en primer plano mantiene un listener de Firestore, con la
  notificación fija "Recibiendo avisos de familia". Avisos en segundos; algo de batería en el
  teléfono del familiar.
- B — Revisión periódica con WorkManager: sin notificación fija, pero con retrasos de 15 a 30
  minutos o más. No sirve para tranquilizar a tiempo.
- C — Servicio externo gratuito (ntfy): instantáneo, pero los datos salen de Firebase y suma otra
  pieza.
- Descartado: llave de servidor de FCM dentro del APK (inseguro); Cloud Functions (requiere Blaze).

**Identidad** (elegido por el usuario: **1**)
- **1 — Autenticación anónima de Firebase:** sin registro. Desinstalar o cambiar de teléfono
  obliga a volver a vincular. Queda preparado para pasar a una cuenta de Google en el futuro (§6.1).
- 2 — Cuenta de Google: las vinculaciones sobreviven, pero los niños necesitan cuenta (limitada
  para menores de 13 años con Family Link), la configuración es más compleja y se guardan correos.
- Descartado: inicio de sesión con número de teléfono (el SMS de verificación ya no es gratis
  sin tarjeta).

## 5. Comportamiento (decidido con el usuario)

### 5.1 Roles y vinculación
- Cada persona escribe su nombre ("Ana", "Mamá").
- Un viajero puede tener varios familiares, y un familiar puede seguir a varios viajeros.
- Vinculación con código de 6 dígitos o QR. Al vincular:
  - El **familiar** indica su teléfono (para SMS y WhatsApp) y si el viajero es **menor de edad**.
  - El **viajero** elige un **contacto principal** entre sus familiares; los botones de WhatsApp
    y SMS le escriben a esa persona. Puede cambiarlo después.
- **Desvincular:** cualquiera puede hacerlo en cualquier momento (viajero menor, adulto o
  familiar), pero nunca en silencio. Todos los familiares del viajero reciben
  "Ana se desvinculó de Mamá".
  - Si el viajero es **menor**, ese aviso es una **alerta destacada** (prioridad alta), y los
    horarios de no llegada de ese viajero **siguen activos** en el teléfono del familiar,
    mostrando "Ana se desvinculó; no se pueden verificar sus llegadas", hasta que el familiar
    los borre.

### 5.2 Lugares y aviso de llegada
- El viajero guarda lugares: nombre, punto en el mapa y radio. Cada lugar es una zona de
  geovallado permanente.
- Al entrar en una zona, todos los familiares vinculados reciben
  "🏫 Ana llegó a Colegio · 7:52".
- La hora es **la del teléfono del viajero en el momento de llegar**, no la de envío.
- Si no hay conexión, el aviso se guarda y sale al volver internet, aunque pasen horas o el
  teléfono se reinicie.

### 5.3 WhatsApp y SMS
- Al llegar, el viajero ve la notificación "📍 Llegaste a Colegio (7:52) · Avisando a tu familia…"
  con los botones **Avisar por WhatsApp** y **Avisar por SMS**.
- Cada botón abre la app correspondiente con el texto "Llegué a Colegio a las 7:52" dirigido al
  contacto principal. El viajero pulsa enviar. No se usa el permiso `SEND_SMS`.

### 5.4 Transparencia en el teléfono del viajero
- Mientras el modo está activo, hay una notificación visible "Modo familia activo", con acceso
  a pausar.
- Si el viajero apaga la ubicación o quita el permiso, los familiares reciben
  "Ana apagó la ubicación; no se pueden verificar sus llegadas".

### 5.4b Señal de vida
- Hay cosas que el teléfono del viajero no puede avisar: desinstalar la app, forzar su cierre,
  quitar el permiso de ubicación o un teléfono apagado. Para que tampoco pasen en silencio, el
  teléfono del viajero envía una **señal de vida cada 6 horas**.
- Si un familiar lleva **24 horas** sin señal de un viajero, recibe "No hay señal de Ana desde
  hace 24 horas" y, debajo, "Puede que su teléfono esté apagado, sin conexión o que se haya
  desinstalado la app". Cuando la señal vuelve: "Ana volvió a dar señal".
- La señal sigue enviándose durante la pausa: la pausa detiene los avisos de llegada, no la
  señal de vida (decisión mía).

### 5.5 Pausa
- Duraciones: 1 hora, 3 horas o hasta mañana a las 6:00. Al terminar se reactiva sola.
- Al pausar, todos los familiares reciben "Ana pausó el Modo Familia hasta las 15:30" (o en
  cuanto vuelva la conexión). Al reactivarse, reciben "Ana reactivó el Modo Familia".
- Durante la pausa no se envían avisos de llegada.
- **Bloqueo de pausa:** solo para viajeros menores. Cualquiera de sus familiares puede activarlo,
  y todos ven quién lo hizo. Para adultos la opción no existe y la pausa siempre está permitida.

### 5.6 Alerta de no llegada (solo en el teléfono del familiar)
- El familiar define horarios: viajero, lugar, días de la semana y hora límite
  ("Ana · Colegio · lun–vie · antes de 7:55").
- A la hora límite, el teléfono del familiar comprueba si hay un aviso de llegada de ese viajero
  a ese lugar **hoy, antes de la hora límite**.
  - **No hay aviso:** suena la alarma fuerte (reutiliza `AlarmService` y `AlarmActivity`) con
    "No ha llegado aviso de Ana en Colegio" y, debajo, "Puede que no haya llegado o que su
    teléfono no tenga conexión". El texto no afirma "no ha llegado", porque el teléfono del
    familiar no puede distinguir los dos casos.
  - **Viajero en pausa:** no suena la alarma; se muestra una notificación suave
    "Ana tiene el Modo Familia en pausa; no se puede verificar su llegada".
  - **Viajero menor desvinculado:** suena la **alarma fuerte** con "Ana se desvinculó; no se
    pueden verificar sus llegadas", y la pantalla roja incluye el botón
    **"Borrar horarios de Ana"**, que los borra y apaga la alarma. Suena todos los días con
    horario hasta que el familiar los borre.
  - **Si el aviso de llegada aparece después** (el viajero recuperó la conexión) con una hora
    anterior a la límite, la alarma se apaga sola y se muestra "✅ Ana llegó a Colegio (7:52)".
- Si el aviso de pausa todavía no llegó al familiar, la alarma suena fuerte. Es intencional:
  mejor una alarma de más que una de menos.
- No necesita servidor ni internet en el momento de la comprobación.

## 6. Cómo se construye (decisiones tomadas)

### 6.1 Identidad
- `FirebaseAuth.signInAnonymously()` la primera vez que se activa el Modo Familia. La sesión
  persiste en el teléfono.
- **Regla para el futuro:** todos los datos se guardan bajo el `uid` de Firebase; nunca bajo un
  identificador del dispositivo, y el `uid` no se copia como identidad en otro lugar.
  Así, `linkWithCredential` (Google) conserva el mismo `uid` y no hay nada que migrar.
  No se escribe código para esto ahora.

### 6.2 Datos en Firestore (forma propuesta)
- `viajeros/{uidViajero}`: `nombre`, `ultimaSenal` (hora del servidor de la última señal de
  vida; se actualiza en el mismo documento para no acumular eventos), `esMenor`, `bloqueoPausa` (`activo`, `porUid`,
  `porNombre`), `pausaHasta` (o nulo), `familiares` (lista de `uid`), `lugares` (lista de
  `{id, nombre}`).
  - **Las coordenadas de los lugares no se suben:** solo viven en el teléfono del viajero. El
    familiar solo necesita el nombre para crear horarios.
- `viajeros/{uidViajero}/eventos/{id}`: `tipo` (`llegada`, `pausa`, `reanudacion`,
  `ubicacion_apagada`, `ubicacion_activada`, `vinculacion`, `desvinculacion`), `lugarId`,
  `lugarNombre`, `horaEvento` (reloj del viajero), `horaServidor`
  (`FieldValue.serverTimestamp()`), `familiares` (copia de la lista en el momento de escribir;
  se usa en las reglas y para que un familiar recién desvinculado pueda leer su propio aviso
  de desvinculación).
- Códigos de vinculación: `codigos/{codigo}`, válidos 10 minutos y de un solo uso. Contienen
  la solicitud del familiar (nombre, teléfono, `esMenor`) hasta que el viajero la acepta; después
  se borran. **El teléfono del familiar no se guarda en Firestore de forma permanente:** el
  viajero lo guarda en su teléfono.
- El familiar escucha con una consulta de grupo de colecciones (`collectionGroup("eventos")`)
  sobre los eventos cuyo `familiares` contiene su `uid`, a partir del último que vio. Requiere un
  índice compuesto (Firestore muestra el enlace para crearlo).

### 6.3 Flujo de vinculación (propuesto)
1. El viajero pulsa "Vincular familiar": se crea un código y se muestra como 6 dígitos y QR.
2. El familiar escribe o escanea el código e introduce su nombre, su teléfono y si el viajero
   es menor.
3. **El viajero confirma en su teléfono:** "Mamá (+56 9 …) quiere recibir avisos de tus llegadas.
   [Aceptar] [Rechazar]", y marca si será el contacto principal. Este paso de consentimiento
   también es la defensa contra alguien que adivine un código.
4. Se agrega el familiar a `familiares` y se escribe un evento `vinculacion`.

### 6.4 Reglas de seguridad de Firestore (requisitos)
- Solo usuarios autenticados.
- `viajeros/{uid}`: lo escribe el propio viajero. Un familiar de la lista puede:
  quitarse a sí mismo de `familiares`; y, si `esMenor`, cambiar `bloqueoPausa`.
- `eventos`: los crea el propio viajero; un familiar de la lista puede crear únicamente su propio
  evento `desvinculacion`, en la misma escritura atómica en la que se quita de la lista. Solo los
  `uid` de `familiares` del evento pueden leerlo. Los eventos no se modifican.
- `codigos/{codigo}`: el viajero lo crea y lo borra; cualquier usuario autenticado puede leer
  un código concreto (no listarlos) y adjuntar una solicitud una sola vez.
- Las reglas se entregan en el repositorio (`firestore.rules`) con pruebas en el emulador si es
  viable; si no, con una lista de comprobaciones manuales.

### 6.5 Teléfono del viajero
- **Geovallado:** `GeofenceHelper` pasa a manejar varias zonas con identificadores
  (`"destino"` para la alarma existente, `"lugar:<id>"` para los lugares). `desactivar()` solo
  quita `"destino"`. `GeofenceReceiver` decide según el identificador. La alarma de destino
  sigue funcionando igual.
- **Envío:** `GeofenceReceiver` → trabajo único de WorkManager con la restricción "hay conexión",
  que escribe el evento en Firestore. El mismo camino sirve para pausa, reanudación, ubicación y
  desvinculación.
- **Ubicación apagada / reactivada:** el error `GEOFENCE_NOT_AVAILABLE` (ya manejado desde la
  v1.1) también envía `ubicacion_apagada`. Al volver la ubicación (difusión
  `PROVIDERS_CHANGED`) y tras reiniciar, se vuelven a registrar los lugares y se envía
  `ubicacion_activada`.
- **Notificación "Modo familia activo":** notificación fija sin servicio en primer plano (el
  viajero no gasta batería extra). En Android 14 el usuario puede deslizarla; se vuelve a mostrar
  con `setDeleteIntent` y al abrir la app.

### 6.6 Teléfono del familiar
- **Servicio en primer plano de tipo `remoteMessaging`** ("transferir mensajes entre
  dispositivos"), que no tiene el límite de 6 horas diarias de `dataSync`. Se inicia al abrir la
  app y tras reiniciar el teléfono.
- **Doze:** con el teléfono quieto, Android puede cortar la red incluso a servicios en primer
  plano. Se le pide al familiar excluir la app de la optimización de batería
  (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, permitido fuera de Play). Además, la comprobación
  de no llegada intenta primero leer del servidor (con un tiempo límite corto) y, si no puede,
  usa la caché local.
- **Alarmas de no llegada:** `AlarmManager.setAlarmClock` con el permiso `USE_EXACT_ALARM`
  (justificado: es una app de alarmas). Se reprograman tras reiniciar, al actualizar la app y al
  cambiar la hora o la zona horaria. Los horarios se guardan solo en el teléfono del familiar.
- `AlarmService` y `AlarmActivity` reciben título y texto como parámetros en vez de leer
  `Prefs.nombre`.

### 6.7 Proyecto compartido: límites, abuso y limpieza
- **Reglas estrictas:** cualquiera puede crear una identidad anónima en el proyecto, así que las
  reglas validan cada escritura: campos permitidos, tipos y longitudes máximas (nombres y lugares
  cortos), número máximo de lugares por viajero y de familiares por vinculación, valores de
  `tipo` permitidos, y que `horaServidor` sea la del servidor. Nadie puede listar ni leer datos de
  personas con las que no está vinculado.
- **Borrado automático:** los eventos se borran a los 30 días; los códigos de vinculación, al
  vencer. Los documentos de viajeros que llevan más de 90 días sin señal de vida se consideran
  abandonados y se borran (decisión mía sobre los plazos).
- **Aviso claro al alcanzar los límites gratuitos:** cuando Firestore responde que se agotó la
  cuota del día (`RESOURCE_EXHAUSTED`), la app lo dice tal cual en una notificación y en la
  pantalla del Modo Familia:
  - viajero: "El servicio gratuito alcanzó su límite de hoy. Tus avisos se enviarán en cuanto se
    renueve (a las 0:00 hora del Pacífico, EE. UU.)". Los avisos quedan en cola en WorkManager.
  - familiar: "El servicio gratuito alcanzó su límite de hoy: puede que no recibas avisos hasta
    que se renueve".
- La guía de Firebase explica al autor dónde ver el uso diario en la consola.

## 7. Entrega por fases

Cada fase se puede probar por separado; las fases 1 y 2 forman el mínimo útil.
1. **Firebase e identidad:** proyecto de Firebase, guía paso a paso, autenticación anónima,
   roles, vinculación con código y QR, contacto principal, desvincular.
2. **Avisos de llegada:** lugares, geovallado múltiple, envío con WorkManager, escucha del
   familiar, notificación "Modo familia activo", botones de WhatsApp y SMS.
3. **Transparencia:** pausa, bloqueo para menores, avisos de ubicación apagada y reactivada,
   señal de vida.
4. **Alertas de no llegada.**

Cada fase termina con una versión publicada en GitHub (v1.2, v1.3…).

## 8. Guía de Firebase

Se entrega `docs/firebase-paso-a-paso.md`, en español y para alguien que nunca usó Firebase. La
sigue **solo el autor, una vez**; los usuarios solo instalan el APK. Cubre:
crear el proyecto en plan Spark, registrar la app Android, descargar `google-services.json`,
activar la autenticación anónima, crear Firestore, publicar las reglas, crear el índice,
configurar el borrado automático y revisar el uso diario frente a los límites gratuitos. El
archivo `google-services.json` puede ir en el repositorio público: no es secreto, y la
seguridad depende de las reglas.

## 9. Decisiones que tomé yo (se pueden cambiar)
- Duraciones de pausa: 1 h, 3 h y hasta mañana a las 6:00.
- Aviso de reactivación al terminar la pausa.
- Paso de consentimiento del viajero al vincular, con validez de 10 minutos para el código.
- Las coordenadas de los lugares no se suben a Firestore.
- La notificación del viajero no usa un servicio en primer plano.
- Tipo `remoteMessaging` para el servicio del familiar.
- Pedir la exclusión de la optimización de batería en el teléfono del familiar.
- Las alarmas de no llegada sonarán aunque la pausa todavía no se conozca.
- Entrega en 4 fases.
- **Un mismo teléfono puede ser viajero y familiar a la vez** (p. ej. una madre que sigue a su hijo
  y también avisa a su pareja). Son dos modos independientes bajo el mismo `uid`; la pantalla del
  Modo Familia tiene dos secciones: "Quién recibe mis llegadas" y "A quién sigo".
- **`esMenor` y el bloqueo de pausa los controlan solo los familiares**, y las reglas de Firestore
  lo hacen cumplir (no basta con ocultarlo en la app): el viajero no puede cambiar `esMenor` ni
  `bloqueoPausa`, ni escribir `pausaHasta` o un evento `pausa` mientras el bloqueo está activo.
  `esMenor` es uno por viajero; si dos familiares no coinciden, vale el último cambio, y todos ven
  quién lo hizo.
- Activar el bloqueo durante una pausa en curso **no la corta**: impide pausas nuevas.

## 10. Queda a criterio de quien lo construya
- Diseño de pantallas, dentro del estilo actual (tarjetas de Material, textos en español).
- Librerías para generar y escanear el QR, siempre que sean gratuitas y no pidan permisos
  innecesarios.
- Cómo se guardan localmente los horarios y los familiares (siguiendo el estilo de `Prefs`).
- Cómo evitar avisos duplicados cuando la señal entra y sale del borde de una zona.
- Cómo y cuándo se borran los eventos antiguos para no acumular datos.
- Si se usa la política TTL de Firestore (si está disponible en Spark) o borrado desde la app
  para los datos viejos (§6.7).
- Pruebas: las de lógica pura (decisión de no llegada, cálculo de la pausa, textos) son
  obligatorias; lo demás se prueba a mano en dos teléfonos.
