package com.example.model

/**
 * UI language preference:
 * - SYSTEM: follows device locale (Spanish if "es", otherwise defaults to English).
 * - ENGLISH / SPANISH: explicit user override.
 */
enum class AppLanguage {
    SYSTEM,
    ENGLISH,
    SPANISH
}

/**
 * Protocol used to control Voicemeeter Banana parameters over the local network.
 */
enum class ControlProtocol {
    VBAN_NATIVE,
    REMOTE_BRIDGE
}

/**
 * Source used when streaming audio from Android to PC via VBAN-AUDIO.
 */
enum class CaptureSource {
    INTERNAL_PLAYBACK,
    MICROPHONE
}

/**
 * Receiver jitter buffer presets balancing smoothness vs. latency.
 */
enum class BufferPreset(val targetMs: Int, val maxMs: Int) {
    LOW(targetMs = 24, maxMs = 64),
    BALANCED(targetMs = 48, maxMs = 112),
    SAFE(targetMs = 96, maxMs = 180)
}

/**
 * VBAN audio quality presets matching Voicemeeter Banana native formats.
 */
enum class AudioStreamPreset(
    val sampleRate: Int,
    val channels: Int
) {
    STUDIO_48K_STEREO(48000, 2),
    MUSIC_44K_STEREO(44100, 2),
    VOICE_48K_MONO(48000, 1)
}

/**
 * Connection status displayed across Mixer and Connection screens.
 */
enum class ConnectionState {
    IDLE,
    TESTING,
    CONNECTED_BRIDGE,
    READY_VBAN,
    ERROR
}

/**
 * Represents one of Voicemeeter Banana's 5 input strips:
 * 0..2 = Hardware Inputs 1..3, 3 = Virtual VAIO, 4 = Virtual AUX.
 */
data class StripState(
    val index: Int,
    val defaultName: String,
    val customLabel: String = "",
    val isVirtual: Boolean = false,
    val gainDb: Float = 0f,
    val mute: Boolean = false,
    val solo: Boolean = false,
    val mono: Boolean = false,
    val a1: Boolean = true,
    val a2: Boolean = false,
    val a3: Boolean = false,
    val b1: Boolean = false,
    val b2: Boolean = false,
    val levelDb: Float = -60f,
    val hasLiveMeter: Boolean = false
) {
    val displayName: String get() = customLabel.ifBlank { defaultName }
    val slotTag: String get() = if (isVirtual) "V${index - 2}" else "IN${index + 1}"
}

/**
 * Represents one of Voicemeeter Banana's 5 output buses:
 * 0 = A1, 1 = A2, 2 = A3, 3 = B1, 4 = B2.
 */
data class BusState(
    val index: Int,
    val code: String,
    val defaultName: String,
    val customLabel: String = "",
    val isVirtual: Boolean = false,
    val gainDb: Float = 0f,
    val mute: Boolean = false,
    val mono: Boolean = false,
    val eqOn: Boolean = false,
    val levelDb: Float = -60f,
    val hasLiveMeter: Boolean = false
) {
    val displayName: String get() = customLabel.ifBlank { defaultName }
}

/**
 * Saved PC host profile persisted in DataStore.
 */
data class ConnectionProfile(
    val id: String,
    val name: String,
    val hostIp: String,
    val vbanPort: Int = 6980,
    val bridgePort: Int = 8080,
    val commandStreamName: String = "Command1",
    val protocol: ControlProtocol = ControlProtocol.VBAN_NATIVE
)

/**
 * Real-time telemetry for an active audio stream (receive or send).
 */
data class StreamTelemetry(
    val isActive: Boolean = false,
    val isReceivingPackets: Boolean = false,
    val rmsDbfs: Float = -60f,
    val peakDbfs: Float = -60f,
    val sampleRate: Int = 48000,
    val channels: Int = 2,
    val packetsPerSec: Int = 0,
    val droppedPackets: Long = 0L,
    val bufferFillMs: Int = 0,
    val remoteAddress: String = "",
    val errorMessage: String? = null
)

/**
 * Entry shown in the compact VBAN/Bridge command log.
 */
data class CommandLogEntry(
    val id: Long,
    val timestamp: String,
    val command: String,
    val transport: String,
    val ok: Boolean
)

/**
 * Persisted application configuration.
 */
data class AppSettings(
    val hostIp: String = "192.168.1.100",
    val vbanPort: Int = 6980,
    val localListenPort: Int = 6980,
    val bridgePort: Int = 8080,
    val commandStreamName: String = "Command1",
    val receiveStreamName: String = "Stream1",
    val sendStreamName: String = "PhoneAudio",
    val protocol: ControlProtocol = ControlProtocol.VBAN_NATIVE,
    val captureSource: CaptureSource = CaptureSource.INTERNAL_PLAYBACK,
    val bufferPreset: BufferPreset = BufferPreset.BALANCED,
    val audioPreset: AudioStreamPreset = AudioStreamPreset.STUDIO_48K_STEREO,
    val samplesPerPacket: Int = 256,
    val receiveGain: Float = 1.0f,
    val sendGain: Float = 1.0f,
    val stripLabels: Map<Int, String> = emptyMap(),
    val busLabels: Map<Int, String> = emptyMap(),
    val profiles: List<ConnectionProfile> = emptyList(),
    val language: AppLanguage = AppLanguage.SYSTEM
)

fun defaultBananaStrips(customLabels: Map<Int, String> = emptyMap()): List<StripState> = listOf(
    StripState(0, "Microphone 1", customLabels[0].orEmpty(), isVirtual = false, a1 = false, b1 = true),
    StripState(1, "Line / Aux", customLabels[1].orEmpty(), isVirtual = false, a1 = true, b1 = false),
    StripState(2, "Hardware 3", customLabels[2].orEmpty(), isVirtual = false, a1 = true, b1 = false),
    StripState(3, "Desktop (VAIO)", customLabels[3].orEmpty(), isVirtual = true, a1 = true, b1 = true),
    StripState(4, "Chat / AUX", customLabels[4].orEmpty(), isVirtual = true, a1 = true, b1 = false)
)

fun defaultBananaBuses(customLabels: Map<Int, String> = emptyMap()): List<BusState> = listOf(
    BusState(0, "A1", "Headphones", customLabels[0].orEmpty(), isVirtual = false),
    BusState(1, "A2", "Speakers", customLabels[1].orEmpty(), isVirtual = false),
    BusState(2, "A3", "Monitor 3", customLabels[2].orEmpty(), isVirtual = false),
    BusState(3, "B1", "Stream / Mic", customLabels[3].orEmpty(), isVirtual = true),
    BusState(4, "B2", "AUX Output", customLabels[4].orEmpty(), isVirtual = true)
)
