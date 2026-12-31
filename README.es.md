# VBan Deck

[English](README.md) | [Español](README.es.md)

**VBan Deck** es una aplicación Android que permite controlar **Voicemeeter Banana** de forma inalámbrica en red local (Wi-Fi) y transmitir audio bidireccional de baja latencia entre tu PC y tu celular mediante **VBAN**.

---

## Funciones principales

### Control inalámbrico del mezclador
- Controla las **5 entradas** (`Strip[0..4]`: 3 entradas físicas + entradas virtuales VAIO y AUX) y las **5 salidas** (`Bus[0..4]`: físicas A1–A3 y virtuales B1–B2).
- Faders de estudio de alta precisión (`-60.0` a `+12.0 dB`) con marcas de escala, imán háptico en `0.0 dB`, doble toque para restablecer y nombres personalizados por canal.
- Matriz de enrutamiento completa por entrada (**A1, A2, A3, B1, B2**), además de **MUTE**, **SOLO**, **MONO**, **EQ** (en buses), reinicio general (`0.0 dB`) y botón para **reiniciar el motor de audio** (`Command.Restart=1`).
- Envío optimizado (~30 Hz al arrastrar) para respuesta fluida sin saturar la red UDP.
- Diseño adaptable: pestañas Entradas/Salidas en teléfonos y vista de consola dividida en tabletas o plegables.

### Doble protocolo de control
- **VBAN Nativo (UDP, puerto por defecto `6980`)**: envía comandos oficiales de scripting de Voicemeeter directamente mediante paquetes `VBAN-TEXT`, sin instalar software adicional en Windows.
- **Remote API Bridge (HTTP, puerto por defecto `8080`)**: modo opcional para conectarse a un script local en Windows que envuelve `VoicemeeterRemote64.dll`, ofreciendo sincronización bidireccional y medidores en tiempo real.

### Transmisión de audio bidireccional (`VBAN-AUDIO`)
- **PC → Celular**: recibe el stream VBAN PCM 16-bit saliente de Voicemeeter Banana con `AudioTrack` de baja latencia, selector de buffer (`Bajo 24 ms`, `Estable 48 ms`, `Seguro 96 ms`), vúmetro RMS/pico en vivo, ganancia (`0–150%`), silencio y métricas reales de paquetes/buffer/pérdida.
- **Celular → PC**: envía audio hacia un *Incoming Stream* de Voicemeeter Banana eligiendo entre:
  - **Audio del celular** (`AudioPlaybackCapture` mediante `MediaProjection`, Android 10+).
  - **Micrófono** (voz inalámbrica vía `AudioRecord`).
- Formatos configurables (`48 kHz Estéreo`, `44.1 kHz Estéreo`, `48 kHz Mono`) y tamaños de trama compatibles con la especificación VBAN (`128`, `192` o `256` muestras/paquete).
- Se ejecuta mediante un servicio en primer plano (`AudioStreamService`) con bloqueo Wi-Fi de baja latencia y notificación persistente con botón **Detener** para mantener el flujo al cambiar de aplicación.

### Conexión, descubrimiento y guía
- Muestra la IP Wi-Fi local de tu celular con copia en un toque.
- Escáner local `/24` vía **VBAN-PING** para detectar equipos VBAN que respondan en la red.
- Perfiles guardados (persistidos con DataStore Preferences) y monitor en vivo de comandos enviados.
- Pestaña **Guía** con pasos rápidos de configuración en Voicemeeter Banana, comando PowerShell para el Firewall de Windows y script Python opcional para exponer `VoicemeeterRemote64.dll`.

### Idiomas (EN / ES)
- Interfaz completa en **inglés** y **español** (pantallas, diálogos, notificaciones, estados y errores).
- Detecta automáticamente el idioma del dispositivo (usa español si el sistema está en `es` e **inglés** por defecto en cualquier otro caso o cuando no sea posible detectarlo), con selector manual (**Sistema / English / Español**) en **Conexión**.

---

## Requisitos

- **Dispositivo Android**: Android 7.0+ (`minSdk 24`). La captura de audio interno del celular (`AudioPlaybackCapture`) requiere Android 10+ (`API 29+`).
- **PC**: Windows con **Voicemeeter Banana** en la misma red local (Wi-Fi / Ethernet).
- **Entorno de compilación**:
  - JDK 11+ (compatibilidad de código fuente y destino: Java 11)
  - Gradle 9.3.1 (incluido mediante Gradle wrapper)
  - Android SDK con `compileSdk 37` / `targetSdk 37`

### Permisos de Android utilizados
- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` — comunicación UDP VBAN y puente HTTP opcional en red local.
- `RECORD_AUDIO` — permiso en tiempo de ejecución para captura de micrófono y audio interno.
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_MICROPHONE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION` — transmisión de audio continua en segundo plano.
- `POST_NOTIFICATIONS` — permiso en Android 13+ para mostrar la notificación de control del servicio activo.

---

## Instrucciones de build

### 1. Clonar el repositorio
```bash
git clone <url-del-repositorio>
cd <carpeta-del-proyecto>
```

### 2. Compilar APK Debug
```bash
./gradlew :app:assembleDebug
```
El archivo APK se genera en:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### 3. Compilar APK / Bundle Release
Configura las variables de firma y ejecuta Gradle:
```bash
export KEYSTORE_PATH=/ruta/a/tu-keystore.jks
export STORE_PASSWORD=tu_password_keystore
export KEY_PASSWORD=tu_password_key

./gradlew :app:assembleRelease
# O Android App Bundle (.aab):
./gradlew :app:bundleRelease
```

### 4. Ejecutar pruebas unitarias
```bash
./gradlew :app:testDebugUnitTest
```
Incluye pruebas de codificación/decodificación VBAN (`VbanProtocolTest`) y de detección/fallback de idioma (`LocaleHelperTest`).

### 5. Instalar mediante ADB
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## Configuración rápida en PC (Voicemeeter Banana)

1. Abre **Voicemeeter Banana**, pulsa **VBAN** (arriba a la derecha) y activa **VBAN is ON** (puerto UDP `6980` por defecto).
2. **Control remoto (`VBAN-TEXT`)**: en *Incoming Streams* (izquierda/abajo), crea una fila `TEXT` llamada `Command1` con la IP de tu celular.
3. **PC → Celular (`VBAN-AUDIO`)**: en *Outgoing Streams*, elige `BUS A1` (o `B1`), nómbralo `Stream1`, pon la IP de tu celular, puerto `6980`, `48000 Hz`, `2 ch`, `PCM 16`.
4. **Celular → PC (`VBAN-AUDIO`)**: en *Incoming Streams*, crea una fila de audio llamada `PhoneAudio` desde la IP de tu celular y dirígela a una entrada virtual (`Strip 4` o `5`).
5. *(Opcional Firewall)* Ejecuta en PowerShell como Administrador si Windows bloquea los paquetes UDP:
   ```powershell
   New-NetFirewallRule -DisplayName "VBan Deck UDP" -Direction Inbound -Protocol UDP -LocalPort 6980 -Action Allow
   ```

---

## Tecnologías

- **Kotlin** y **Jetpack Compose** con **Material 3** (edge-to-edge y diseño adaptable)
- **Navigation Compose** y **ViewModel + StateFlow** (MVVM)
- **DataStore Preferences** (ajustes locales, nombres personalizados, perfiles e idioma)
- **OkHttp** (cliente opcional para puente HTTP)
- **Coil** (carga de imágenes locales)
- **JUnit y Robolectric** (pruebas unitarias)

## Información del proyecto
- **Application ID**: `com.aistudio.vbandeck.krtzqm`
- **Versión**: `2.0` (`versionCode 2`)
