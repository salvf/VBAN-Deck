package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import com.example.R
import com.example.model.BufferPreset
import com.example.model.StreamTelemetry
import com.example.network.VbanProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Low-latency VBAN-AUDIO UDP receiver (PC -> Android).
 * Decodes incoming PCM16 LE packets from Voicemeeter Banana and plays them smoothly
 * via an AudioTrack with a bounded jitter queue to prevent latency drift.
 */
class VbanAudioReceiver {
    private val running = AtomicBoolean(false)
    private var rxThread: Thread? = null
    private var playThread: Thread? = null
    private var socket: DatagramSocket? = null

    private val _telemetry = MutableStateFlow(StreamTelemetry())
    val telemetry: StateFlow<StreamTelemetry> = _telemetry.asStateFlow()

    @Volatile
    private var softwareGain: Float = 1.0f

    @Volatile
    private var muted: Boolean = false

    @Volatile
    private var targetStreamFilter: String = ""

    @Volatile
    private var bufferPreset: BufferPreset = BufferPreset.BALANCED

    private data class PcmFrame(
        val data: ByteArray,
        val length: Int,
        val sampleRate: Int,
        val channels: Int
    )

    fun updateOptions(streamName: String, gain: Float, isMuted: Boolean, preset: BufferPreset) {
        targetStreamFilter = streamName.trim()
        softwareGain = gain.coerceIn(0f, 1.5f)
        muted = isMuted
        bufferPreset = preset
    }

    fun start(
        context: Context,
        listenPort: Int,
        streamName: String,
        gain: Float,
        isMuted: Boolean,
        preset: BufferPreset
    ) {
        if (running.getAndSet(true)) return
        updateOptions(streamName, gain, isMuted, preset)

        val queue = ArrayBlockingQueue<PcmFrame>(64)

        _telemetry.value = StreamTelemetry(isActive = true)

        val rx = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            var lastFrame = -1L
            var dropped = 0L
            var packetsInWindow = 0
            var lastStatsMs = System.currentTimeMillis()
            var lastPacketMs = 0L
            var currentSr = 48000
            var currentCh = 2
            var lastRemote = ""

            try {
                val sock = DatagramSocket(null).apply {
                    reuseAddress = true
                    receiveBufferSize = 256 * 1024
                    soTimeout = 250
                    bind(InetSocketAddress(listenPort))
                }
                socket = sock

                val recvBuffer = ByteArray(2048)
                val packet = DatagramPacket(recvBuffer, recvBuffer.size)

                while (running.get()) {
                    try {
                        sock.receive(packet)
                        val header = VbanProtocol.parseHeader(recvBuffer, packet.length) ?: continue
                        if (!header.isPcm16Audio) continue

                        val filter = targetStreamFilter
                        if (filter.isNotEmpty() && !header.streamName.equals(filter, ignoreCase = true)) {
                            continue
                        }

                        val payloadLen = packet.length - VbanProtocol.HEADER_SIZE
                        val expectedLen = header.sampleCount * header.channels * 2
                        if (payloadLen < expectedLen || expectedLen <= 0) continue

                        if (lastFrame >= 0) {
                            val delta = (header.frameCounter - lastFrame) and 0xFFFFFFFFL
                            if (delta in 2L..200L) {
                                dropped += (delta - 1L)
                            }
                        }
                        lastFrame = header.frameCounter
                        currentSr = header.sampleRate
                        currentCh = header.channels
                        lastRemote = packet.address.hostAddress.orEmpty()
                        lastPacketMs = System.currentTimeMillis()
                        packetsInWindow++

                        val pcmCopy = ByteArray(expectedLen)
                        System.arraycopy(recvBuffer, VbanProtocol.HEADER_SIZE, pcmCopy, 0, expectedLen)

                        // Keep jitter queue bounded so audio stays tight and never lags behind
                        val maxFrames = ((bufferPreset.maxMs * currentSr) / (1000 * header.sampleCount))
                            .coerceIn(6, 56)
                        while (queue.size >= maxFrames) {
                            queue.poll()
                            dropped++
                        }
                        queue.offer(PcmFrame(pcmCopy, expectedLen, currentSr, currentCh))
                    } catch (_: SocketTimeoutException) {
                        // Periodic stats refresh below
                    }

                    val now = System.currentTimeMillis()
                    if (now - lastStatsMs >= 200L) {
                        val elapsedSec = ((now - lastStatsMs).coerceAtLeast(1L)) / 1000f
                        val pps = (packetsInWindow / elapsedSec).toInt()
                        val receiving = (now - lastPacketMs) < 900L && lastPacketMs > 0L
                        val approxFrameMs = (256f * 1000f) / currentSr.coerceAtLeast(8000)
                        val fillMs = (queue.size * approxFrameMs).toInt()

                        _telemetry.value = _telemetry.value.copy(
                            isActive = true,
                            isReceivingPackets = receiving,
                            sampleRate = currentSr,
                            channels = currentCh,
                            packetsPerSec = pps,
                            droppedPackets = dropped,
                            bufferFillMs = fillMs,
                            remoteAddress = lastRemote,
                            rmsDbfs = if (receiving) _telemetry.value.rmsDbfs else AudioMath.MIN_DB,
                            peakDbfs = if (receiving) _telemetry.value.peakDbfs else AudioMath.MIN_DB,
                            errorMessage = null
                        )
                        packetsInWindow = 0
                        lastStatsMs = now
                    }
                }
            } catch (e: Exception) {
                if (running.get()) {
                    _telemetry.value = StreamTelemetry(
                        isActive = false,
                        errorMessage = context.getString(
                            R.string.err_udp_port,
                            listenPort,
                            e.message ?: context.getString(R.string.err_unknown)
                        )
                    )
                    running.set(false)
                }
            } finally {
                runCatching { socket?.close() }
                socket = null
            }
        }, "VbanAudioRx")

        val player = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            var track: AudioTrack? = null
            var trackSr = 0
            var trackCh = 0
            var prebuffering = true
            var lastMeterEmitMs = 0L

            try {
                while (running.get()) {
                    val frame = queue.poll(80, java.util.concurrent.TimeUnit.MILLISECONDS)
                    if (frame == null) {
                        prebuffering = true
                        _telemetry.value = _telemetry.value.copy(
                            rmsDbfs = AudioMath.MIN_DB,
                            peakDbfs = AudioMath.MIN_DB
                        )
                        continue
                    }

                    if (track == null || trackSr != frame.sampleRate || trackCh != frame.channels) {
                        runCatching {
                            track?.stop()
                            track?.release()
                        }
                        track = createLowLatencyTrack(frame.sampleRate, frame.channels)
                        trackSr = frame.sampleRate
                        trackCh = frame.channels
                        prebuffering = true
                    }

                    if (prebuffering) {
                        val samplesPerFrame = (frame.length / (frame.channels * 2)).coerceAtLeast(1)
                        val targetFrames = ((bufferPreset.targetMs * frame.sampleRate) / (1000 * samplesPerFrame))
                            .coerceIn(2, 24)
                        if (queue.size + 1 < targetFrames) {
                            // Hold until jitter cushion is primed
                            queue.offer(frame)
                            Thread.sleep(4)
                            continue
                        }
                        prebuffering = false
                        track?.play()
                    }

                    val gain = if (muted) 0f else softwareGain
                    AudioMath.applyGainPcm16Le(frame.data, frame.length, gain)
                    val (rms, peak) = AudioMath.analyzePcm16Le(frame.data, frame.length)
                    track?.write(frame.data, 0, frame.length)

                    val now = System.currentTimeMillis()
                    if (now - lastMeterEmitMs >= 50L) {
                        _telemetry.value = _telemetry.value.copy(rmsDbfs = rms, peakDbfs = peak)
                        lastMeterEmitMs = now
                    }
                }
            } catch (_: InterruptedException) {
                // Stopping gracefully
            } catch (e: Exception) {
                if (running.get()) {
                    _telemetry.value = _telemetry.value.copy(
                        errorMessage = context.getString(
                            R.string.err_playback,
                            e.message ?: "AudioTrack"
                        )
                    )
                }
            } finally {
                runCatching {
                    track?.stop()
                    track?.release()
                }
            }
        }, "VbanAudioPlay")

        rxThread = rx
        playThread = player
        rx.start()
        player.start()
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        runCatching { socket?.close() }
        socket = null
        rxThread?.interrupt()
        playThread?.interrupt()
        rxThread = null
        playThread = null
        _telemetry.value = StreamTelemetry(isActive = false)
    }

    private fun createLowLatencyTrack(sampleRate: Int, channels: Int): AudioTrack {
        val channelMask = when (channels) {
            1 -> AudioFormat.CHANNEL_OUT_MONO
            2 -> AudioFormat.CHANNEL_OUT_STEREO
            else -> AudioFormat.CHANNEL_OUT_STEREO
        }
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            channelMask,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelMask)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        return builder.build()
    }
}
