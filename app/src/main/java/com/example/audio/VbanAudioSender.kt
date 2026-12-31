package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Process
import com.example.R
import com.example.model.CaptureSource
import com.example.model.StreamTelemetry
import com.example.network.VbanProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Low-latency VBAN-AUDIO UDP sender (Android -> Voicemeeter Banana).
 * Supports both:
 * - AudioPlaybackCapture (internal phone audio via MediaProjection, Android 10+)
 * - Microphone input (wireless mic mode)
 */
class VbanAudioSender {
    private val running = AtomicBoolean(false)
    private var txThread: Thread? = null
    private var socket: DatagramSocket? = null

    private val _telemetry = MutableStateFlow(StreamTelemetry())
    val telemetry: StateFlow<StreamTelemetry> = _telemetry.asStateFlow()

    @Volatile
    private var softwareGain: Float = 1.0f

    @Volatile
    private var muted: Boolean = false

    fun updateOptions(gain: Float, isMuted: Boolean) {
        softwareGain = gain.coerceIn(0f, 2.0f)
        muted = isMuted
    }

    @SuppressLint("MissingPermission")
    fun start(
        context: Context,
        hostIp: String,
        port: Int,
        streamName: String,
        sampleRate: Int,
        channels: Int,
        samplesPerPacket: Int,
        source: CaptureSource,
        gain: Float,
        isMuted: Boolean,
        mediaProjection: MediaProjection?
    ) {
        if (running.getAndSet(true)) return
        updateOptions(gain, isMuted)

        val safeSamples = samplesPerPacket.coerceIn(64, VbanProtocol.MAX_SAMPLES_PER_PACKET)
        val safeChannels = channels.coerceIn(1, 2)

        _telemetry.value = StreamTelemetry(
            isActive = true,
            sampleRate = sampleRate,
            channels = safeChannels,
            remoteAddress = "$hostIp:$port"
        )

        val worker = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            var audioRecord: AudioRecord? = null
            var frameCounter = 0
            var packetsSentWindow = 0
            var lastStatsMs = System.currentTimeMillis()
            var lastMeterEmitMs = 0L

            try {
                val targetAddr = InetAddress.getByName(hostIp.trim())
                val sock = DatagramSocket()
                socket = sock

                val channelMask = if (safeChannels == 1) {
                    AudioFormat.CHANNEL_IN_MONO
                } else {
                    AudioFormat.CHANNEL_IN_STEREO
                }
                val bytesPerFrame = safeSamples * safeChannels * 2
                val minBuf = AudioRecord.getMinBufferSize(
                    sampleRate,
                    channelMask,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(bytesPerFrame * 2)

                audioRecord = if (source == CaptureSource.INTERNAL_PLAYBACK) {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                        throw IllegalStateException(context.getString(R.string.err_internal_min_q))
                    }
                    val projection = mediaProjection
                        ?: throw IllegalStateException(context.getString(R.string.err_projection_denied))
                    val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                        .build()

                    val audioFormat = AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelMask)
                        .build()

                    AudioRecord.Builder()
                        .setAudioFormat(audioFormat)
                        .setBufferSizeInBytes(minBuf * 2)
                        .setAudioPlaybackCaptureConfig(config)
                        .build()
                } else {
                    AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        sampleRate,
                        channelMask,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuf * 2
                    )
                }

                if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                    throw IllegalStateException(context.getString(R.string.err_audio_record_init))
                }

                val pcmBuf = ByteArray(bytesPerFrame)
                val packetBuf = ByteArray(VbanProtocol.HEADER_SIZE + bytesPerFrame)
                val outPacket = DatagramPacket(packetBuf, packetBuf.size, targetAddr, port)
                val srIndex = VbanProtocol.sampleRateToIndex(sampleRate)
                val cleanName = streamName.ifBlank { "PhoneAudio" }

                audioRecord.startRecording()

                while (running.get()) {
                    var offset = 0
                    while (offset < bytesPerFrame && running.get()) {
                        val read = audioRecord.read(pcmBuf, offset, bytesPerFrame - offset)
                        if (read > 0) {
                            offset += read
                        } else if (read < 0) {
                            throw IllegalStateException(context.getString(R.string.err_audio_read, read))
                        }
                    }
                    if (!running.get()) break

                    val activeGain = if (muted) 0f else softwareGain
                    AudioMath.applyGainPcm16Le(pcmBuf, bytesPerFrame, activeGain)

                    VbanProtocol.writeHeader(
                        dest = packetBuf,
                        protocol = VbanProtocol.PROTOCOL_AUDIO,
                        srOrBpsIndex = srIndex,
                        nbsField = safeSamples - 1,
                        nbcField = safeChannels - 1,
                        formatBit = VbanProtocol.BIT_FMT_INT16,
                        streamName = cleanName,
                        frameCounter = frameCounter++
                    )
                    System.arraycopy(pcmBuf, 0, packetBuf, VbanProtocol.HEADER_SIZE, bytesPerFrame)
                    outPacket.length = packetBuf.size
                    sock.send(outPacket)
                    packetsSentWindow++

                    val now = System.currentTimeMillis()
                    if (now - lastMeterEmitMs >= 50L) {
                        val (rms, peak) = AudioMath.analyzePcm16Le(pcmBuf, bytesPerFrame)
                        _telemetry.value = _telemetry.value.copy(
                            rmsDbfs = rms,
                            peakDbfs = peak,
                            isReceivingPackets = true
                        )
                        lastMeterEmitMs = now
                    }
                    if (now - lastStatsMs >= 250L) {
                        val elapsedSec = ((now - lastStatsMs).coerceAtLeast(1L)) / 1000f
                        val pps = (packetsSentWindow / elapsedSec).toInt()
                        _telemetry.value = _telemetry.value.copy(
                            packetsPerSec = pps,
                            bufferFillMs = ((safeSamples * 1000f) / sampleRate).toInt()
                        )
                        packetsSentWindow = 0
                        lastStatsMs = now
                    }
                }
            } catch (e: Exception) {
                if (running.get()) {
                    _telemetry.value = StreamTelemetry(
                        isActive = false,
                        errorMessage = e.message ?: context.getString(R.string.err_tx_stream)
                    )
                    running.set(false)
                }
            } finally {
                runCatching {
                    audioRecord?.stop()
                    audioRecord?.release()
                }
                runCatching { socket?.close() }
                socket = null
            }
        }, "VbanAudioTx")

        txThread = worker
        worker.start()
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        runCatching { socket?.close() }
        socket = null
        txThread?.interrupt()
        txThread = null
        _telemetry.value = StreamTelemetry(isActive = false)
    }
}
