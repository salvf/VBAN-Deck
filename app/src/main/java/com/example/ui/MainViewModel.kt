package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.audio.AudioStreamService
import com.example.data.SettingsRepository
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.AudioStreamPreset
import com.example.model.BufferPreset
import com.example.model.BusState
import com.example.model.CaptureSource
import com.example.model.CommandLogEntry
import com.example.model.ConnectionProfile
import com.example.model.ConnectionState
import com.example.model.ControlProtocol
import com.example.model.StreamTelemetry
import com.example.model.StripState
import com.example.model.defaultBananaBuses
import com.example.model.defaultBananaStrips
import com.example.network.DiscoveredVbanHost
import com.example.network.VoicemeeterBridgeClient
import com.example.network.VoicemeeterVbanClient
import com.example.util.LocaleHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

data class MainUiState(
    val settings: AppSettings = AppSettings(),
    val strips: List<StripState> = defaultBananaStrips(),
    val buses: List<BusState> = defaultBananaBuses(),
    val connectionState: ConnectionState = ConnectionState.READY_VBAN,
    val statusMessage: String = "",
    val lastLatencyMs: Long? = null,
    val localDeviceIp: String = "",
    val isScanning: Boolean = false,
    val discoveredHosts: List<DiscoveredVbanHost> = emptyList(),
    val commandLog: List<CommandLogEntry> = emptyList(),
    val receiveMuted: Boolean = false,
    val sendMuted: Boolean = false,
    val receiveTelemetry: StreamTelemetry = StreamTelemetry(),
    val sendTelemetry: StreamTelemetry = StreamTelemetry(),
    val toastMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsRepo = SettingsRepository(application)
    private val vbanClient = VoicemeeterVbanClient()
    private val bridgeClient = VoicemeeterBridgeClient()
    private val logIdGen = AtomicLong(1L)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val _uiState = MutableStateFlow(
        MainUiState(
            statusMessage = LocaleHelper
                .createLocalizedContext(application, AppLanguage.SYSTEM)
                .getString(R.string.vm_ready_vban)
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val lastCommandSentAt = mutableMapOf<String, Long>()
    private val activeDragKeys = mutableSetOf<String>()
    private var bridgePollJob: Job? = null

    init {
        refreshLocalIp()
        observeSettings()
        observeAudioTelemetry()
    }

    private fun lctx(lang: AppLanguage = _uiState.value.settings.language): Context =
        LocaleHelper.createLocalizedContext(getApplication(), lang)

    private fun str(resId: Int, vararg args: Any): String = lctx().getString(resId, *args)

    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { loaded ->
                _uiState.update { current ->
                    val updatedStrips = current.strips.map { strip ->
                        strip.copy(customLabel = loaded.stripLabels[strip.index].orEmpty())
                    }
                    val updatedBuses = current.buses.map { bus ->
                        bus.copy(customLabel = loaded.busLabels[bus.index].orEmpty())
                    }
                    current.copy(
                        settings = loaded,
                        strips = updatedStrips,
                        buses = updatedBuses
                    )
                }
                configureBridgePolling(loaded)
            }
        }
    }

    private fun observeAudioTelemetry() {
        viewModelScope.launch {
            AudioStreamService.receiveTelemetry.collect { telemetry ->
                _uiState.update { it.copy(receiveTelemetry = telemetry) }
            }
        }
        viewModelScope.launch {
            AudioStreamService.sendTelemetry.collect { telemetry ->
                _uiState.update { it.copy(sendTelemetry = telemetry) }
            }
        }
    }

    private fun configureBridgePolling(settings: AppSettings) {
        if (settings.protocol == ControlProtocol.REMOTE_BRIDGE) {
            if (bridgePollJob?.isActive == true) return
            bridgePollJob = viewModelScope.launch {
                while (isActive) {
                    val s = _uiState.value.settings
                    if (s.protocol == ControlProtocol.REMOTE_BRIDGE && s.hostIp.isNotBlank()) {
                        val result = bridgeClient.fetchState(s.hostIp, s.bridgePort)
                        result.onSuccess { snapshot ->
                            _uiState.update { state ->
                                val mergedStrips = state.strips.map { local ->
                                    val remote = snapshot.strips.firstOrNull { it.index == local.index }
                                        ?: return@map local
                                    val dragging = activeDragKeys.contains("S${local.index}")
                                    local.copy(
                                        defaultName = remote.label ?: local.defaultName,
                                        gainDb = if (dragging) local.gainDb else remote.gainDb,
                                        mute = remote.mute,
                                        solo = remote.solo,
                                        mono = remote.mono,
                                        a1 = remote.a1,
                                        a2 = remote.a2,
                                        a3 = remote.a3,
                                        b1 = remote.b1,
                                        b2 = remote.b2,
                                        levelDb = remote.levelDb,
                                        hasLiveMeter = true
                                    )
                                }
                                val mergedBuses = state.buses.map { local ->
                                    val remote = snapshot.buses.firstOrNull { it.index == local.index }
                                        ?: return@map local
                                    val dragging = activeDragKeys.contains("B${local.index}")
                                    local.copy(
                                        defaultName = remote.label ?: local.defaultName,
                                        gainDb = if (dragging) local.gainDb else remote.gainDb,
                                        mute = remote.mute,
                                        mono = remote.mono,
                                        eqOn = remote.eqOn,
                                        levelDb = remote.levelDb,
                                        hasLiveMeter = true
                                    )
                                }
                                state.copy(
                                    strips = mergedStrips,
                                    buses = mergedBuses,
                                    connectionState = ConnectionState.CONNECTED_BRIDGE,
                                    statusMessage = str(R.string.vm_bridge_synced, snapshot.version),
                                    lastLatencyMs = snapshot.latencyMs
                                )
                            }
                        }.onFailure { err ->
                            _uiState.update { state ->
                                state.copy(
                                    connectionState = ConnectionState.ERROR,
                                    statusMessage = str(
                                        R.string.vm_bridge_no_reply,
                                        err.message ?: str(R.string.err_unknown)
                                    )
                                )
                            }
                        }
                    }
                    delay(220L)
                }
            }
        } else {
            bridgePollJob?.cancel()
            bridgePollJob = null
            _uiState.update { state ->
                state.copy(
                    connectionState = ConnectionState.READY_VBAN,
                    statusMessage = lctx(settings.language).getString(
                        R.string.vm_vban_ready_host,
                        settings.hostIp,
                        settings.vbanPort
                    ),
                    strips = state.strips.map { it.copy(hasLiveMeter = false) },
                    buses = state.buses.map { it.copy(hasLiveMeter = false) }
                )
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            settingsRepo.updateLanguage(language)
        }
    }

    fun refreshLocalIp() {
        val ip = VoicemeeterVbanClient.getLocalLanIp().orEmpty()
        _uiState.update { it.copy(localDeviceIp = ip) }
    }

    // ---- Mixer Strip controls ----

    fun setStripGain(index: Int, gainDb: Float, isFinal: Boolean) {
        val key = "S$index"
        if (isFinal) activeDragKeys.remove(key) else activeDragKeys.add(key)

        _uiState.update { state ->
            state.copy(
                strips = state.strips.map { s ->
                    if (s.index == index) s.copy(gainDb = gainDb) else s
                }
            )
        }
        val formatted = String.format(Locale.US, "%.1f", gainDb)
        dispatchScript("Strip[$index].Gain=$formatted;", throttleKey = key, force = isFinal)
    }

    fun toggleStripFlag(index: Int, flag: String) {
        var newVal = false
        _uiState.update { state ->
            state.copy(
                strips = state.strips.map { s ->
                    if (s.index != index) s else {
                        when (flag) {
                            "Mute" -> s.copy(mute = !s.mute).also { newVal = it.mute }
                            "Solo" -> s.copy(solo = !s.solo).also { newVal = it.solo }
                            "Mono" -> s.copy(mono = !s.mono).also { newVal = it.mono }
                            "A1" -> s.copy(a1 = !s.a1).also { newVal = it.a1 }
                            "A2" -> s.copy(a2 = !s.a2).also { newVal = it.a2 }
                            "A3" -> s.copy(a3 = !s.a3).also { newVal = it.a3 }
                            "B1" -> s.copy(b1 = !s.b1).also { newVal = it.b1 }
                            "B2" -> s.copy(b2 = !s.b2).also { newVal = it.b2 }
                            else -> s
                        }
                    }
                }
            )
        }
        dispatchScript("Strip[$index].$flag=${if (newVal) 1 else 0};", force = true)
    }

    fun renameStrip(index: Int, label: String) {
        viewModelScope.launch {
            settingsRepo.updateStripLabel(index, label)
            showToast(str(R.string.vm_channel_updated))
        }
    }

    // ---- Mixer Bus controls ----

    fun setBusGain(index: Int, gainDb: Float, isFinal: Boolean) {
        val key = "B$index"
        if (isFinal) activeDragKeys.remove(key) else activeDragKeys.add(key)

        _uiState.update { state ->
            state.copy(
                buses = state.buses.map { b ->
                    if (b.index == index) b.copy(gainDb = gainDb) else b
                }
            )
        }
        val formatted = String.format(Locale.US, "%.1f", gainDb)
        dispatchScript("Bus[$index].Gain=$formatted;", throttleKey = key, force = isFinal)
    }

    fun toggleBusFlag(index: Int, flag: String) {
        var newVal = false
        _uiState.update { state ->
            state.copy(
                buses = state.buses.map { b ->
                    if (b.index != index) b else {
                        when (flag) {
                            "Mute" -> b.copy(mute = !b.mute).also { newVal = it.mute }
                            "Mono" -> b.copy(mono = !b.mono).also { newVal = it.mono }
                            "EQ.on" -> b.copy(eqOn = !b.eqOn).also { newVal = it.eqOn }
                            else -> b
                        }
                    }
                }
            )
        }
        dispatchScript("Bus[$index].$flag=${if (newVal) 1 else 0};", force = true)
    }

    fun renameBus(index: Int, label: String) {
        viewModelScope.launch {
            settingsRepo.updateBusLabel(index, label)
            showToast(str(R.string.vm_bus_updated))
        }
    }

    fun restartAudioEngine() {
        dispatchScript("Command.Restart=1;", force = true)
        showToast(str(R.string.vm_restart_sent))
    }

    fun resetAllGains() {
        _uiState.update { state ->
            state.copy(
                strips = state.strips.map { it.copy(gainDb = 0f) },
                buses = state.buses.map { it.copy(gainDb = 0f) }
            )
        }
        val script = buildString {
            for (i in 0..4) append("Strip[$i].Gain=0.0;")
            for (i in 0..4) append("Bus[$i].Gain=0.0;")
        }
        dispatchScript(script, force = true)
        showToast(str(R.string.vm_all_reset))
    }

    private fun dispatchScript(script: String, throttleKey: String? = null, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && throttleKey != null) {
            val prev = lastCommandSentAt[throttleKey] ?: 0L
            if (now - prev < 33L) return
        }
        if (throttleKey != null) lastCommandSentAt[throttleKey] = now

        val settings = _uiState.value.settings
        viewModelScope.launch {
            val result = when (settings.protocol) {
                ControlProtocol.VBAN_NATIVE -> vbanClient.sendCommand(
                    hostIp = settings.hostIp,
                    port = settings.vbanPort,
                    streamName = settings.commandStreamName,
                    command = script
                )
                ControlProtocol.REMOTE_BRIDGE -> bridgeClient.sendCommand(
                    hostIp = settings.hostIp,
                    port = settings.bridgePort,
                    script = script
                )
            }
            val transport = if (settings.protocol == ControlProtocol.VBAN_NATIVE) "VBAN" else "HTTP"
            val entry = CommandLogEntry(
                id = logIdGen.getAndIncrement(),
                timestamp = timeFormat.format(Date()),
                command = script,
                transport = transport,
                ok = result.isSuccess
            )
            _uiState.update { state ->
                val statusMsg = if (result.isFailure) {
                    str(
                        R.string.vm_send_error,
                        transport,
                        result.exceptionOrNull()?.message ?: str(R.string.err_network)
                    )
                } else {
                    state.statusMessage
                }
                val connState = if (result.isFailure) ConnectionState.ERROR else state.connectionState
                state.copy(
                    commandLog = (listOf(entry) + state.commandLog).take(35),
                    statusMessage = statusMsg,
                    connectionState = connState
                )
            }
        }
    }

    // ---- Connection & Discovery ----

    fun saveConnectionSettings(
        hostIp: String,
        vbanPort: Int,
        localListenPort: Int,
        bridgePort: Int,
        commandStreamName: String,
        protocol: ControlProtocol
    ) {
        viewModelScope.launch {
            settingsRepo.updateConnection(
                hostIp = hostIp,
                vbanPort = vbanPort,
                localListenPort = localListenPort,
                bridgePort = bridgePort,
                commandStreamName = commandStreamName,
                protocol = protocol
            )
            showToast(str(R.string.vm_settings_saved))
        }
    }

    fun testConnection() {
        val settings = _uiState.value.settings
        refreshLocalIp()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.TESTING,
                    statusMessage = str(R.string.vm_testing_host, settings.hostIp)
                )
            }
            when (settings.protocol) {
                ControlProtocol.VBAN_NATIVE -> {
                    val reply = vbanClient.pingHost(settings.hostIp, settings.vbanPort)
                    if (reply != null) {
                        _uiState.update {
                            it.copy(
                                connectionState = ConnectionState.READY_VBAN,
                                lastLatencyMs = reply.latencyMs,
                                statusMessage = str(R.string.vm_vban_reply, reply.appName, reply.latencyMs)
                            )
                        }
                        showToast(str(R.string.vm_vban_reply_toast, reply.latencyMs))
                    } else {
                        val txCheck = vbanClient.sendCommand(
                            hostIp = settings.hostIp,
                            port = settings.vbanPort,
                            streamName = settings.commandStreamName,
                            command = "Strip[0].Mute=0;"
                        )
                        _uiState.update {
                            if (txCheck.isSuccess) {
                                it.copy(
                                    connectionState = ConnectionState.READY_VBAN,
                                    lastLatencyMs = null,
                                    statusMessage = str(R.string.vm_vban_sent_no_ping)
                                )
                            } else {
                                it.copy(
                                    connectionState = ConnectionState.ERROR,
                                    statusMessage = str(
                                        R.string.vm_udp_send_fail,
                                        txCheck.exceptionOrNull()?.message ?: str(R.string.err_unknown)
                                    )
                                )
                            }
                        }
                    }
                }
                ControlProtocol.REMOTE_BRIDGE -> {
                    val result = bridgeClient.fetchState(settings.hostIp, settings.bridgePort)
                    result.onSuccess { snapshot ->
                        _uiState.update {
                            it.copy(
                                connectionState = ConnectionState.CONNECTED_BRIDGE,
                                lastLatencyMs = snapshot.latencyMs,
                                statusMessage = str(R.string.vm_bridge_connected, snapshot.version, snapshot.latencyMs)
                            )
                        }
                        showToast(str(R.string.vm_bridge_connected_toast, snapshot.latencyMs))
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(
                                connectionState = ConnectionState.ERROR,
                                statusMessage = str(
                                    R.string.vm_bridge_no_reply,
                                    err.message ?: str(R.string.err_unknown)
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun scanLan() {
        refreshLocalIp()
        val localIp = _uiState.value.localDeviceIp
        if (!localIp.contains(".")) {
            showToast(str(R.string.vm_connect_wifi_first))
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, discoveredHosts = emptyList()) }
            val port = _uiState.value.settings.vbanPort
            val found = vbanClient.scanLocalSubnet(localIp, port)
            _uiState.update { it.copy(isScanning = false, discoveredHosts = found) }
            if (found.isEmpty()) {
                showToast(str(R.string.vm_scan_none))
            } else {
                showToast(str(R.string.vm_scan_found, found.size))
            }
        }
    }

    fun selectDiscoveredHost(host: DiscoveredVbanHost) {
        val s = _uiState.value.settings
        saveConnectionSettings(
            hostIp = host.ip,
            vbanPort = s.vbanPort,
            localListenPort = s.localListenPort,
            bridgePort = s.bridgePort,
            commandStreamName = s.commandStreamName,
            protocol = s.protocol
        )
        showToast(str(R.string.vm_host_selected, host.ip))
    }

    fun saveCurrentProfile(name: String) {
        val s = _uiState.value.settings
        val profile = ConnectionProfile(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { s.hostIp },
            hostIp = s.hostIp,
            vbanPort = s.vbanPort,
            bridgePort = s.bridgePort,
            commandStreamName = s.commandStreamName,
            protocol = s.protocol
        )
        viewModelScope.launch {
            settingsRepo.saveProfile(profile)
            showToast(str(R.string.vm_profile_saved, profile.name))
        }
    }

    fun applyProfile(profile: ConnectionProfile) {
        val s = _uiState.value.settings
        saveConnectionSettings(
            hostIp = profile.hostIp,
            vbanPort = profile.vbanPort,
            localListenPort = s.localListenPort,
            bridgePort = profile.bridgePort,
            commandStreamName = profile.commandStreamName,
            protocol = profile.protocol
        )
        showToast(str(R.string.vm_profile_loaded, profile.name))
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            settingsRepo.deleteProfile(profileId)
        }
    }

    // ---- Bidirectional Audio Streaming Controls ----

    fun updateReceiveConfig(
        streamName: String,
        listenPort: Int,
        bufferPreset: BufferPreset,
        gain: Float
    ) {
        viewModelScope.launch {
            settingsRepo.updateReceiveSettings(streamName, listenPort, bufferPreset, gain)
            if (_uiState.value.receiveTelemetry.isActive) {
                val intent = Intent(getApplication(), AudioStreamService::class.java).apply {
                    action = AudioStreamService.ACTION_UPDATE_RECEIVE
                    putExtra(AudioStreamService.EXTRA_STREAM_NAME, streamName)
                    putExtra(AudioStreamService.EXTRA_GAIN, gain)
                    putExtra(AudioStreamService.EXTRA_MUTED, _uiState.value.receiveMuted)
                    putExtra(AudioStreamService.EXTRA_BUFFER_PRESET, bufferPreset.name)
                    putExtra(AudioStreamService.EXTRA_LANGUAGE, _uiState.value.settings.language.name)
                }
                getApplication<Application>().startService(intent)
            }
        }
    }

    fun toggleReceiveMute() {
        val next = !_uiState.value.receiveMuted
        _uiState.update { it.copy(receiveMuted = next) }
        val s = _uiState.value.settings
        if (_uiState.value.receiveTelemetry.isActive) {
            val intent = Intent(getApplication(), AudioStreamService::class.java).apply {
                action = AudioStreamService.ACTION_UPDATE_RECEIVE
                putExtra(AudioStreamService.EXTRA_STREAM_NAME, s.receiveStreamName)
                putExtra(AudioStreamService.EXTRA_GAIN, s.receiveGain)
                putExtra(AudioStreamService.EXTRA_MUTED, next)
                putExtra(AudioStreamService.EXTRA_BUFFER_PRESET, s.bufferPreset.name)
                putExtra(AudioStreamService.EXTRA_LANGUAGE, s.language.name)
            }
            getApplication<Application>().startService(intent)
        }
    }

    fun startReceivingAudio() {
        val s = _uiState.value.settings
        val intent = Intent(getApplication(), AudioStreamService::class.java).apply {
            action = AudioStreamService.ACTION_START_RECEIVE
            putExtra(AudioStreamService.EXTRA_PORT, s.localListenPort)
            putExtra(AudioStreamService.EXTRA_STREAM_NAME, s.receiveStreamName)
            putExtra(AudioStreamService.EXTRA_GAIN, s.receiveGain)
            putExtra(AudioStreamService.EXTRA_MUTED, _uiState.value.receiveMuted)
            putExtra(AudioStreamService.EXTRA_BUFFER_PRESET, s.bufferPreset.name)
            putExtra(AudioStreamService.EXTRA_LANGUAGE, s.language.name)
        }
        ContextCompat.startForegroundService(getApplication(), intent)
    }

    fun stopReceivingAudio() {
        val intent = Intent(getApplication(), AudioStreamService::class.java).apply {
            action = AudioStreamService.ACTION_STOP_RECEIVE
            putExtra(AudioStreamService.EXTRA_LANGUAGE, _uiState.value.settings.language.name)
        }
        getApplication<Application>().startService(intent)
    }

    fun updateSendConfig(
        streamName: String,
        source: CaptureSource,
        audioPreset: AudioStreamPreset,
        samplesPerPacket: Int,
        gain: Float
    ) {
        viewModelScope.launch {
            settingsRepo.updateSendSettings(streamName, source, audioPreset, samplesPerPacket, gain)
            if (_uiState.value.sendTelemetry.isActive) {
                val intent = Intent(getApplication(), AudioStreamService::class.java).apply {
                    action = AudioStreamService.ACTION_UPDATE_SEND
                    putExtra(AudioStreamService.EXTRA_GAIN, gain)
                    putExtra(AudioStreamService.EXTRA_MUTED, _uiState.value.sendMuted)
                    putExtra(AudioStreamService.EXTRA_LANGUAGE, _uiState.value.settings.language.name)
                }
                getApplication<Application>().startService(intent)
            }
        }
    }

    fun toggleSendMute() {
        val next = !_uiState.value.sendMuted
        _uiState.update { it.copy(sendMuted = next) }
        val s = _uiState.value.settings
        if (_uiState.value.sendTelemetry.isActive) {
            val intent = Intent(getApplication(), AudioStreamService::class.java).apply {
                action = AudioStreamService.ACTION_UPDATE_SEND
                putExtra(AudioStreamService.EXTRA_GAIN, s.sendGain)
                putExtra(AudioStreamService.EXTRA_MUTED, next)
                putExtra(AudioStreamService.EXTRA_LANGUAGE, s.language.name)
            }
            getApplication<Application>().startService(intent)
        }
    }

    fun startSendingAudio(projectionResultCode: Int = 0, projectionData: Intent? = null) {
        viewModelScope.launch {
            val s = settingsRepo.settingsFlow.first()
            val intent = Intent(getApplication(), AudioStreamService::class.java).apply {
                action = AudioStreamService.ACTION_START_SEND
                putExtra(AudioStreamService.EXTRA_HOST_IP, s.hostIp)
                putExtra(AudioStreamService.EXTRA_PORT, s.vbanPort)
                putExtra(AudioStreamService.EXTRA_STREAM_NAME, s.sendStreamName)
                putExtra(AudioStreamService.EXTRA_SAMPLE_RATE, s.audioPreset.sampleRate)
                putExtra(AudioStreamService.EXTRA_CHANNELS, s.audioPreset.channels)
                putExtra(AudioStreamService.EXTRA_SAMPLES_PER_PACKET, s.samplesPerPacket)
                putExtra(AudioStreamService.EXTRA_GAIN, s.sendGain)
                putExtra(AudioStreamService.EXTRA_MUTED, _uiState.value.sendMuted)
                putExtra(AudioStreamService.EXTRA_SOURCE, s.captureSource.name)
                putExtra(AudioStreamService.EXTRA_LANGUAGE, s.language.name)
                if (projectionData != null) {
                    putExtra(AudioStreamService.EXTRA_PROJECTION_CODE, projectionResultCode)
                    putExtra(AudioStreamService.EXTRA_PROJECTION_DATA, projectionData)
                }
            }
            ContextCompat.startForegroundService(getApplication(), intent)
        }
    }

    fun stopSendingAudio() {
        val intent = Intent(getApplication(), AudioStreamService::class.java).apply {
            action = AudioStreamService.ACTION_STOP_SEND
            putExtra(AudioStreamService.EXTRA_LANGUAGE, _uiState.value.settings.language.name)
        }
        getApplication<Application>().startService(intent)
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    override fun onCleared() {
        bridgePollJob?.cancel()
        vbanClient.close()
        super.onCleared()
    }
}
