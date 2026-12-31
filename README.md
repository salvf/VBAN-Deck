# VBan Deck

[English](README.md) | [Español](README.es.md)

**VBan Deck** is an Android app that wirelessly controls **Voicemeeter Banana** over a local Wi-Fi network while streaming low-latency bidirectional audio between your PC and phone via **VBAN**.

---

## Features

### Wireless Mixer Control
- Controls all **5 input strips** (`Strip[0..4]`: 3 hardware inputs + VAIO & AUX virtual inputs) and **5 output buses** (`Bus[0..4]`: A1–A3 physical, B1–B2 virtual).
- Precision studio faders (`-60.0` to `+12.0 dB`) with detent ticks, `0.0 dB` magnetic snap with haptic feedback, double-tap reset, and custom channel aliases.
- Full routing matrix per input strip (**A1, A2, A3, B1, B2**) plus **MUTE**, **SOLO**, **MONO**, **EQ** (buses), reset-all (`0.0 dB`), and **Restart Audio Engine** (`Command.Restart=1`).
- Smooth ~30 Hz outbound throttling while dragging so faders feel instantaneous without flooding UDP.
- Adaptive layout: tabbed Inputs/Outputs on phones and side-by-side console desk on tablets/foldables.

### Dual Control Protocol
- **Native VBAN (UDP, default port `6980`)**: Sends official Voicemeeter script commands directly via `VBAN-TEXT` packets — no extra software required on Windows.
- **Remote API Bridge (HTTP, default port `8080`)**: Optional companion mode connecting to a local Windows script wrapping `VoicemeeterRemote64.dll` for live two-way state sync and level metering.

### Bidirectional Audio Streaming (`VBAN-AUDIO`)
- **PC → Phone**: Receives Voicemeeter Banana's outgoing VBAN PCM16 stream with a low-latency `AudioTrack`, selectable smoothness buffer (`Low 24 ms`, `Stable 48 ms`, `Safe 96 ms`), real-time RMS/peak VU meter, software gain boost (`0–150%`), mute toggle, and live packet/buffer/loss telemetry.
- **Phone → PC**: Streams captured audio directly into a Voicemeeter Banana Incoming Stream using either:
  - **Phone audio** (`AudioPlaybackCapture` via `MediaProjection`, Android 10+).
  - **Microphone** (wireless voice input via `AudioRecord`).
- Selectable formats (`48 kHz Stereo`, `44.1 kHz Stereo`, `48 kHz Mono`) and VBAN-compliant frame sizes (`128`, `192`, or `256` samples/packet).
- Runs inside a foreground service (`AudioStreamService`) with low-latency Wi-Fi lock and persistent Stop notification action so streaming continues smoothly while switching apps.

### Connection, Discovery & Setup Guide
- Displays your phone's active local IPv4 address with one-tap copy.
- **VBAN-PING** local `/24` subnet scanner to detect responding VBAN hosts.
- Persistent saved PC profiles (stored locally via DataStore Preferences) and a live outgoing command monitor.
- Built-in **Guide** tab with step-by-step Voicemeeter Banana VBAN setup instructions, a copyable Windows Firewall PowerShell rule, and an optional Python HTTP bridge script for `VoicemeeterRemote64.dll`.

### Localization
- Full **English** and **Spanish** interface (UI, dialogs, notifications, status messages, and errors).
- Automatically follows the device language (uses Spanish for `es` locales, defaults to **English** for all other or unknown locales) with a manual override (**System / English / Español**) in the **Connection** tab.

---

## Requirements

- **Android device**: Android 7.0+ (`minSdk 24`). Internal phone audio capture (`AudioPlaybackCapture`) requires Android 10+ (`API 29+`).
- **PC**: Windows running **Voicemeeter Banana** on the same local network (Wi-Fi / Ethernet).
- **Build toolchain**:
  - JDK 11+ (source/target compatibility: Java 11)
  - Gradle 9.3.1 (via included Gradle wrapper)
  - Android SDK with `compileSdk 37` / `targetSdk 37`

### Required Android Permissions
- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` — local network VBAN UDP & optional HTTP bridge communication.
- `RECORD_AUDIO` — runtime permission for microphone and internal playback audio capture.
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_MICROPHONE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION` — uninterrupted bidirectional audio streaming.
- `POST_NOTIFICATIONS` — runtime permission on Android 13+ for the active streaming service notification.

---

## Build Instructions

### 1. Clone the repository
```bash
git clone <repository-url>
cd <project-directory>
```

### 2. Build a Debug APK
```bash
./gradlew :app:assembleDebug
```
The compiled APK will be generated at:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### 3. Build a Release APK / Bundle
Set your signing environment variables and run Gradle:
```bash
export KEYSTORE_PATH=/path/to/your-release-key.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password

./gradlew :app:assembleRelease
# Or Android App Bundle (.aab):
./gradlew :app:bundleRelease
```

### 4. Run Unit Tests
```bash
./gradlew :app:testDebugUnitTest
```
Includes protocol encoding/decoding tests (`VbanProtocolTest`) and locale fallback tests (`LocaleHelperTest`).

### 5. Install via ADB
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## Quick PC Setup (Voicemeeter Banana)

1. Open **Voicemeeter Banana**, click **VBAN** (top-right), and toggle **VBAN is ON** (default UDP port `6980`).
2. **Remote control (`VBAN-TEXT`)**: Under *Incoming Streams* (left/bottom), add a `TEXT` stream named `Command1` from your phone's IP.
3. **PC → Phone (`VBAN-AUDIO`)**: Under *Outgoing Streams*, choose `BUS A1` (or `B1`), name it `Stream1`, set destination IP to your phone's IP, port `6980`, `48000 Hz`, `2 ch`, `PCM 16`.
4. **Phone → PC (`VBAN-AUDIO`)**: Under *Incoming Streams*, add an audio stream named `PhoneAudio` from your phone's IP and route it to a Virtual Input (`Strip 4` or `5`).
5. *(Optional Firewall rule)* Run in PowerShell as Administrator if UDP packets are blocked:
   ```powershell
   New-NetFirewallRule -DisplayName "VBan Deck UDP" -Direction Inbound -Protocol UDP -LocalPort 6980 -Action Allow
   ```

---

## Tech Stack

- **Kotlin** & **Jetpack Compose** with **Material 3** (edge-to-edge, adaptive layouts)
- **Navigation Compose** & **ViewModel + StateFlow** (MVVM)
- **DataStore Preferences** (local settings, custom labels, profiles, language)
- **OkHttp** (optional HTTP bridge client)
- **Coil** (local image loading)
- **JUnit & Robolectric** (unit tests)

## Project Info
- **Application ID**: `com.aistudio.vbandeck.krtzqm`
- **Version**: `2.0` (`versionCode 2`)
