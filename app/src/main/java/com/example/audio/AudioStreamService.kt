package com.example.audio

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.model.AppLanguage
import com.example.model.BufferPreset
import com.example.model.CaptureSource
import com.example.model.StreamTelemetry
import com.example.util.LocaleHelper
import kotlinx.coroutines.flow.StateFlow

/**
 * Foreground service keeping bidirectional VBAN audio streaming fluid and uninterrupted
 * even when switching to Spotify, YouTube, Discord, or games on the phone.
 */
class AudioStreamService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var activeLanguage: AppLanguage = AppLanguage.SYSTEM

    private fun localizedCtx(): Context = LocaleHelper.createLocalizedContext(this, activeLanguage)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_LANGUAGE)?.let { raw ->
            activeLanguage = runCatching { AppLanguage.valueOf(raw) }.getOrDefault(AppLanguage.SYSTEM)
        }
        val lctx = localizedCtx()

        when (intent?.action) {
            ACTION_START_RECEIVE -> {
                val listenPort = intent.getIntExtra(EXTRA_PORT, 6980)
                val streamName = intent.getStringExtra(EXTRA_STREAM_NAME).orEmpty()
                val gain = intent.getFloatExtra(EXTRA_GAIN, 1f)
                val muted = intent.getBooleanExtra(EXTRA_MUTED, false)
                val presetName = intent.getStringExtra(EXTRA_BUFFER_PRESET) ?: BufferPreset.BALANCED.name
                val preset = runCatching { BufferPreset.valueOf(presetName) }.getOrDefault(BufferPreset.BALANCED)

                receiveActive = true
                ensureWifiLock()
                promoteToForeground()
                receiver.start(lctx, listenPort, streamName, gain, muted, preset)
            }

            ACTION_STOP_RECEIVE -> {
                receiver.stop()
                receiveActive = false
                refreshForegroundOrStop()
            }

            ACTION_UPDATE_RECEIVE -> {
                val streamName = intent.getStringExtra(EXTRA_STREAM_NAME).orEmpty()
                val gain = intent.getFloatExtra(EXTRA_GAIN, 1f)
                val muted = intent.getBooleanExtra(EXTRA_MUTED, false)
                val presetName = intent.getStringExtra(EXTRA_BUFFER_PRESET) ?: BufferPreset.BALANCED.name
                val preset = runCatching { BufferPreset.valueOf(presetName) }.getOrDefault(BufferPreset.BALANCED)
                receiver.updateOptions(streamName, gain, muted, preset)
            }

            ACTION_START_SEND -> {
                val hostIp = intent.getStringExtra(EXTRA_HOST_IP).orEmpty()
                val port = intent.getIntExtra(EXTRA_PORT, 6980)
                val streamName = intent.getStringExtra(EXTRA_STREAM_NAME).orEmpty()
                val sampleRate = intent.getIntExtra(EXTRA_SAMPLE_RATE, 48000)
                val channels = intent.getIntExtra(EXTRA_CHANNELS, 2)
                val samplesPerPacket = intent.getIntExtra(EXTRA_SAMPLES_PER_PACKET, 256)
                val gain = intent.getFloatExtra(EXTRA_GAIN, 1f)
                val muted = intent.getBooleanExtra(EXTRA_MUTED, false)
                val sourceName = intent.getStringExtra(EXTRA_SOURCE) ?: CaptureSource.MICROPHONE.name
                val source = runCatching { CaptureSource.valueOf(sourceName) }.getOrDefault(CaptureSource.MICROPHONE)

                sendActive = true
                activeSendSource = source
                ensureWifiLock()
                // Android 14+ requires calling startForeground with matching mediaProjection/microphone type
                // BEFORE acquiring MediaProjection instance!
                promoteToForeground()

                val projection = if (source == CaptureSource.INTERNAL_PLAYBACK && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val resultCode = intent.getIntExtra(EXTRA_PROJECTION_CODE, Activity.RESULT_CANCELED)
                    val dataIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                    }
                    if (resultCode == Activity.RESULT_OK && dataIntent != null) {
                        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        mpm.getMediaProjection(resultCode, dataIntent)?.also { proj ->
                            mediaProjection = proj
                        }
                    } else {
                        null
                    }
                } else {
                    null
                }

                sender.start(
                    context = lctx,
                    hostIp = hostIp,
                    port = port,
                    streamName = streamName,
                    sampleRate = sampleRate,
                    channels = channels,
                    samplesPerPacket = samplesPerPacket,
                    source = source,
                    gain = gain,
                    isMuted = muted,
                    mediaProjection = projection
                )
            }

            ACTION_UPDATE_SEND -> {
                val gain = intent.getFloatExtra(EXTRA_GAIN, 1f)
                val muted = intent.getBooleanExtra(EXTRA_MUTED, false)
                sender.updateOptions(gain, muted)
            }

            ACTION_STOP_SEND -> {
                stopSendInternal()
                refreshForegroundOrStop()
            }

            ACTION_STOP_ALL -> {
                receiver.stop()
                receiveActive = false
                stopSendInternal()
                releaseWifiLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        receiver.stop()
        stopSendInternal()
        receiveActive = false
        releaseWifiLock()
        super.onDestroy()
    }

    private fun stopSendInternal() {
        sender.stop()
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        sendActive = false
        activeSendSource = null
    }

    private fun refreshForegroundOrStop() {
        if (!receiveActive && !sendActive) {
            releaseWifiLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else {
            promoteToForeground()
        }
    }

    private fun promoteToForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var serviceType = 0
            if (receiveActive) {
                serviceType = serviceType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
            if (sendActive) {
                serviceType = serviceType or when (activeSendSource) {
                    CaptureSource.INTERNAL_PLAYBACK -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    CaptureSource.MICROPHONE, null -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
            }
            if (serviceType == 0) {
                serviceType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
            startForeground(NOTIFICATION_ID, notification, serviceType)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AudioStreamService::class.java).apply { action = ACTION_STOP_ALL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val lctx = localizedCtx()
        val statusText = when {
            receiveActive && sendActive -> lctx.getString(R.string.notif_status_duplex)
            receiveActive -> lctx.getString(R.string.notif_status_rx)
            sendActive && activeSendSource == CaptureSource.INTERNAL_PLAYBACK -> lctx.getString(R.string.notif_status_tx_internal)
            sendActive -> lctx.getString(R.string.notif_status_tx_mic)
            else -> lctx.getString(R.string.notif_status_idle)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(lctx.getString(R.string.app_name))
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, lctx.getString(R.string.notification_stop), stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun ensureWifiLock() {
        if (wifiLock?.isHeld == true) return
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            @Suppress("DEPRECATION")
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiLock = wm.createWifiLock(mode, "VBanDeck:AudioWifiLock").apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }
    }

    private fun releaseWifiLock() {
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    companion object {
        private const val CHANNEL_ID = "vban_stream_channel"
        private const val NOTIFICATION_ID = 4201

        const val ACTION_START_RECEIVE = "com.example.audio.START_RECEIVE"
        const val ACTION_UPDATE_RECEIVE = "com.example.audio.UPDATE_RECEIVE"
        const val ACTION_STOP_RECEIVE = "com.example.audio.STOP_RECEIVE"
        const val ACTION_START_SEND = "com.example.audio.START_SEND"
        const val ACTION_UPDATE_SEND = "com.example.audio.UPDATE_SEND"
        const val ACTION_STOP_SEND = "com.example.audio.STOP_SEND"
        const val ACTION_STOP_ALL = "com.example.audio.STOP_ALL"

        const val EXTRA_HOST_IP = "host_ip"
        const val EXTRA_PORT = "port"
        const val EXTRA_STREAM_NAME = "stream_name"
        const val EXTRA_GAIN = "gain"
        const val EXTRA_MUTED = "muted"
        const val EXTRA_BUFFER_PRESET = "buffer_preset"
        const val EXTRA_SAMPLE_RATE = "sample_rate"
        const val EXTRA_CHANNELS = "channels"
        const val EXTRA_SAMPLES_PER_PACKET = "samples_per_packet"
        const val EXTRA_SOURCE = "source"
        const val EXTRA_PROJECTION_CODE = "projection_code"
        const val EXTRA_PROJECTION_DATA = "projection_data"
        const val EXTRA_LANGUAGE = "app_language"

        private val receiver = VbanAudioReceiver()
        private val sender = VbanAudioSender()

        val receiveTelemetry: StateFlow<StreamTelemetry> = receiver.telemetry
        val sendTelemetry: StateFlow<StreamTelemetry> = sender.telemetry

        @Volatile
        private var receiveActive = false

        @Volatile
        private var sendActive = false

        @Volatile
        private var activeSendSource: CaptureSource? = null
    }
}
