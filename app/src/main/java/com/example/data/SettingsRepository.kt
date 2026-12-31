package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.AudioStreamPreset
import com.example.model.BufferPreset
import com.example.model.CaptureSource
import com.example.model.ConnectionProfile
import com.example.model.ControlProtocol
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.vbanDataStore: DataStore<Preferences> by preferencesDataStore(name = "vban_deck_prefs")

/**
 * Client-only DataStore persistence for PC connection parameters, audio stream config,
 * custom Voicemeeter strip/bus aliases, and saved LAN host profiles.
 */
class SettingsRepository(private val context: Context) {

    val settingsFlow: Flow<AppSettings> = context.vbanDataStore.data.map { prefs ->
        val stripLabels = decodeLabelMap(prefs[KEY_STRIP_LABELS])
        val busLabels = decodeLabelMap(prefs[KEY_BUS_LABELS])
        val profiles = decodeProfiles(prefs[KEY_PROFILES])

        AppSettings(
            hostIp = prefs[KEY_HOST_IP] ?: "192.168.1.100",
            vbanPort = prefs[KEY_VBAN_PORT] ?: 6980,
            localListenPort = prefs[KEY_LISTEN_PORT] ?: 6980,
            bridgePort = prefs[KEY_BRIDGE_PORT] ?: 8080,
            commandStreamName = prefs[KEY_CMD_STREAM] ?: "Command1",
            receiveStreamName = prefs[KEY_RX_STREAM] ?: "Stream1",
            sendStreamName = prefs[KEY_TX_STREAM] ?: "PhoneAudio",
            protocol = runCatching {
                ControlProtocol.valueOf(prefs[KEY_PROTOCOL] ?: ControlProtocol.VBAN_NATIVE.name)
            }.getOrDefault(ControlProtocol.VBAN_NATIVE),
            captureSource = runCatching {
                CaptureSource.valueOf(prefs[KEY_CAPTURE_SOURCE] ?: CaptureSource.INTERNAL_PLAYBACK.name)
            }.getOrDefault(CaptureSource.INTERNAL_PLAYBACK),
            bufferPreset = runCatching {
                BufferPreset.valueOf(prefs[KEY_BUFFER_PRESET] ?: BufferPreset.BALANCED.name)
            }.getOrDefault(BufferPreset.BALANCED),
            audioPreset = runCatching {
                AudioStreamPreset.valueOf(prefs[KEY_AUDIO_PRESET] ?: AudioStreamPreset.STUDIO_48K_STEREO.name)
            }.getOrDefault(AudioStreamPreset.STUDIO_48K_STEREO),
            samplesPerPacket = prefs[KEY_SAMPLES_PER_PKT] ?: 256,
            receiveGain = prefs[KEY_RX_GAIN] ?: 1.0f,
            sendGain = prefs[KEY_TX_GAIN] ?: 1.0f,
            stripLabels = stripLabels,
            busLabels = busLabels,
            profiles = profiles,
            language = runCatching {
                AppLanguage.valueOf(prefs[KEY_LANGUAGE] ?: AppLanguage.SYSTEM.name)
            }.getOrDefault(AppLanguage.SYSTEM)
        )
    }

    suspend fun updateLanguage(language: AppLanguage) {
        context.vbanDataStore.edit { prefs ->
            prefs[KEY_LANGUAGE] = language.name
        }
    }

    suspend fun updateConnection(
        hostIp: String,
        vbanPort: Int,
        localListenPort: Int,
        bridgePort: Int,
        commandStreamName: String,
        protocol: ControlProtocol
    ) {
        context.vbanDataStore.edit { prefs ->
            prefs[KEY_HOST_IP] = hostIp.trim()
            prefs[KEY_VBAN_PORT] = vbanPort.coerceIn(1, 65535)
            prefs[KEY_LISTEN_PORT] = localListenPort.coerceIn(1, 65535)
            prefs[KEY_BRIDGE_PORT] = bridgePort.coerceIn(1, 65535)
            prefs[KEY_CMD_STREAM] = commandStreamName.trim().ifBlank { "Command1" }.take(16)
            prefs[KEY_PROTOCOL] = protocol.name
        }
    }

    suspend fun updateReceiveSettings(
        streamName: String,
        listenPort: Int,
        bufferPreset: BufferPreset,
        gain: Float
    ) {
        context.vbanDataStore.edit { prefs ->
            prefs[KEY_RX_STREAM] = streamName.trim().take(16)
            prefs[KEY_LISTEN_PORT] = listenPort.coerceIn(1, 65535)
            prefs[KEY_BUFFER_PRESET] = bufferPreset.name
            prefs[KEY_RX_GAIN] = gain.coerceIn(0f, 1.5f)
        }
    }

    suspend fun updateSendSettings(
        streamName: String,
        captureSource: CaptureSource,
        audioPreset: AudioStreamPreset,
        samplesPerPacket: Int,
        gain: Float
    ) {
        context.vbanDataStore.edit { prefs ->
            prefs[KEY_TX_STREAM] = streamName.trim().ifBlank { "PhoneAudio" }.take(16)
            prefs[KEY_CAPTURE_SOURCE] = captureSource.name
            prefs[KEY_AUDIO_PRESET] = audioPreset.name
            prefs[KEY_SAMPLES_PER_PKT] = samplesPerPacket.coerceIn(64, 256)
            prefs[KEY_TX_GAIN] = gain.coerceIn(0f, 2.0f)
        }
    }

    suspend fun updateStripLabel(index: Int, label: String) {
        context.vbanDataStore.edit { prefs ->
            val current = decodeLabelMap(prefs[KEY_STRIP_LABELS]).toMutableMap()
            if (label.isBlank()) current.remove(index) else current[index] = label.trim().take(24)
            prefs[KEY_STRIP_LABELS] = encodeLabelMap(current)
        }
    }

    suspend fun updateBusLabel(index: Int, label: String) {
        context.vbanDataStore.edit { prefs ->
            val current = decodeLabelMap(prefs[KEY_BUS_LABELS]).toMutableMap()
            if (label.isBlank()) current.remove(index) else current[index] = label.trim().take(24)
            prefs[KEY_BUS_LABELS] = encodeLabelMap(current)
        }
    }

    suspend fun saveProfile(profile: ConnectionProfile) {
        context.vbanDataStore.edit { prefs ->
            val list = decodeProfiles(prefs[KEY_PROFILES]).toMutableList()
            val existingIdx = list.indexOfFirst { it.id == profile.id }
            if (existingIdx >= 0) list[existingIdx] = profile else list.add(0, profile)
            prefs[KEY_PROFILES] = encodeProfiles(list.take(10))
        }
    }

    suspend fun deleteProfile(profileId: String) {
        context.vbanDataStore.edit { prefs ->
            val updated = decodeProfiles(prefs[KEY_PROFILES]).filterNot { it.id == profileId }
            prefs[KEY_PROFILES] = encodeProfiles(updated)
        }
    }

    private fun encodeLabelMap(map: Map<Int, String>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k.toString(), v) }
        return obj.toString()
    }

    private fun decodeLabelMap(raw: String?): Map<Int, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = mutableMapOf<Int, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                key.toIntOrNull()?.let { idx ->
                    result[idx] = obj.optString(key)
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeProfiles(profiles: List<ConnectionProfile>): String {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("hostIp", p.hostIp)
                    .put("vbanPort", p.vbanPort)
                    .put("bridgePort", p.bridgePort)
                    .put("commandStreamName", p.commandStreamName)
                    .put("protocol", p.protocol.name)
            )
        }
        return arr.toString()
    }

    private fun decodeProfiles(raw: String?): List<ConnectionProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<ConnectionProfile>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val proto = runCatching {
                    ControlProtocol.valueOf(obj.optString("protocol", ControlProtocol.VBAN_NATIVE.name))
                }.getOrDefault(ControlProtocol.VBAN_NATIVE)
                list.add(
                    ConnectionProfile(
                        id = obj.optString("id", "$i"),
                        name = obj.optString("name", "PC"),
                        hostIp = obj.optString("hostIp", "192.168.1.100"),
                        vbanPort = obj.optInt("vbanPort", 6980),
                        bridgePort = obj.optInt("bridgePort", 8080),
                        commandStreamName = obj.optString("commandStreamName", "Command1"),
                        protocol = proto
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    companion object {
        private val KEY_HOST_IP = stringPreferencesKey("host_ip")
        private val KEY_VBAN_PORT = intPreferencesKey("vban_port")
        private val KEY_LISTEN_PORT = intPreferencesKey("listen_port")
        private val KEY_BRIDGE_PORT = intPreferencesKey("bridge_port")
        private val KEY_CMD_STREAM = stringPreferencesKey("cmd_stream")
        private val KEY_RX_STREAM = stringPreferencesKey("rx_stream")
        private val KEY_TX_STREAM = stringPreferencesKey("tx_stream")
        private val KEY_PROTOCOL = stringPreferencesKey("protocol")
        private val KEY_CAPTURE_SOURCE = stringPreferencesKey("capture_source")
        private val KEY_BUFFER_PRESET = stringPreferencesKey("buffer_preset")
        private val KEY_AUDIO_PRESET = stringPreferencesKey("audio_preset")
        private val KEY_SAMPLES_PER_PKT = intPreferencesKey("samples_per_pkt")
        private val KEY_RX_GAIN = floatPreferencesKey("rx_gain")
        private val KEY_TX_GAIN = floatPreferencesKey("tx_gain")
        private val KEY_STRIP_LABELS = stringPreferencesKey("strip_labels")
        private val KEY_BUS_LABELS = stringPreferencesKey("bus_labels")
        private val KEY_PROFILES = stringPreferencesKey("profiles")
        private val KEY_LANGUAGE = stringPreferencesKey("app_language")
    }
}
