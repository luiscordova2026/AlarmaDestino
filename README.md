# Alarma Destino (Android)
[![Download APK](https://img.shields.io/github/v/release/luiscordova2026/AlarmaDestino?label=Download%20APK&logo=android&color=3DDC84)](https://github.com/luiscordova2026/AlarmaDestino/releases/latest)
App con mapa (OpenStreetMap) que hace sonar una alarma cuando te acercas a tu destino,
usando el **geovallado del sistema** para gastar muy poca batería.

## Cómo abrirla y probarla
1. Instala **Android Studio** (gratis): https://developer.android.com/studio
2. `File > Open` y elige la carpeta `AlarmaDestino`. Espera a que termine de sincronizar Gradle
   (la primera vez descarga dependencias; puede tardar unos minutos).
3. En tu teléfono: Ajustes > Acerca del teléfono > toca 7 veces "Número de compilación" para activar
   las *Opciones de desarrollador*, y dentro activa **Depuración USB**.
4. Conecta el teléfono por USB y pulsa ▶ **Run** en Android Studio.

Para generar un APK que puedas instalar o compartir: `Build > Build App Bundle(s) / APK(s) > Build APK(s)`.

## Cómo se usa
1. Busca tu destino o toca el mapa.
2. Ajusta la distancia (200 m – 3 km).
3. Pulsa **Activar alarma** y acepta los permisos (elige **"Permitir todo el tiempo"** en ubicación).
4. Cierra la app y bloquea el teléfono. Al entrar en la zona sonará la alarma de tu teléfono,
   vibrará y aparecerá una pantalla roja con el botón **Detener**.

## Por qué consume tan poco
- La app **no** mantiene el GPS encendido. Registra una zona en Google Play Services, que ya está
  corriendo en el teléfono y vigila la zona usando sobre todo antenas y wifi.
- El sistema despierta a la app **solo** al entrar en la zona.
- El GPS solo se usa mientras tienes el mapa abierto en pantalla, para mostrar tu posición.
- La alarma es de un solo uso: al sonar, la zona se borra.

## Limitaciones a tener en cuenta
- Con la app en segundo plano, Android puede tardar **1–2 minutos** en avisar. En bus o auto usa
  800 m o más para que no te pases de parada.
- Necesita Google Play Services (casi todos los Android; no funciona en Huawei recientes sin Google).
- Algunas marcas (Xiaomi, Huawei, Oppo, a veces Samsung) cierran apps agresivamente. Si la alarma
  no suena, en Ajustes > Batería pon esta app como **"Sin restricciones"**.
- La ubicación del teléfono debe estar activada.

## Estructura del código
| Archivo | Qué hace |
|---|---|
| `MainActivity.kt` | Mapa, búsqueda (Nominatim), radio, permisos y botón activar |
| `GeofenceHelper.kt` | Registra / borra la zona en el sistema |
| `GeofenceReceiver.kt` | Lo despierta el sistema al entrar en la zona → lanza la alarma |
| `AlarmService.kt` | Sonido de alarma en bucle + vibración + notificación |
| `AlarmActivity.kt` | Pantalla roja de alarma, visible con el teléfono bloqueado |
| `BootReceiver.kt` | Vuelve a registrar la zona si reinicias el teléfono |
| `Prefs.kt` | Guarda el destino |

## Ideas para siguientes versiones
- Varios destinos o paradas guardadas (casa, trabajo…).
- Elegir el tono de alarma.
- Mostrar la distancia restante cuando abres la app.
- Antes de publicar en Google Play: cambiar `com.ejemplo.alarmadestino` por tu propio identificador,
  añadir un ícono y una política de privacidad (Google la exige por usar ubicación en segundo plano).
