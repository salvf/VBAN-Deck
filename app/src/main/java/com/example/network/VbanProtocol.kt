package com.example.network

import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin implementation of VB-Audio's VBAN UDP packet specification (28-byte LE header).
 *
 * Supports:
 * - VBAN-AUDIO (0x00): Low-latency uncompressed PCM16 streaming (max 256 samples/packet)
 * - VBAN-TEXT  (0x40): Remote Voicemeeter Banana script commands (e.g. "Strip[0].Gain=-6.0;")
 * - VBAN-SERVICE PING (0x60): LAN responder discovery / reachability probe
 */
object VbanProtocol {
    const val HEADER_SIZE = 28
    const val STREAM_NAME_SIZE = 16
    const val DEFAULT_PORT = 6980

    const val PROTOCOL_AUDIO: Int = 0x00
    const val PROTOCOL_SERIAL: Int = 0x20
    const val PROTOCOL_TEXT: Int = 0x40
    const val PROTOCOL_SERVICE: Int = 0x60
    const val PROTOCOL_MASK: Int = 0xE0
    const val SR_INDEX_MASK: Int = 0x1F

    const val BIT_FMT_INT8: Int = 0x00
    const val BIT_FMT_INT16: Int = 0x01
    const val BIT_FMT_INT24: Int = 0x02
    const val BIT_FMT_INT32: Int = 0x03
    const val BIT_FMT_FLOAT32: Int = 0x04
    const val BIT_FMT_MASK: Int = 0x07
    const val CODEC_MASK: Int = 0xF0

    const val TXT_FMT_ASCII: Int = 0x00
    const val TXT_FMT_UTF8: Int = 0x10

    const val MAX_SAMPLES_PER_PACKET = 256
    private const val TXT_BPS_256000_INDEX = 18 // 256000 bps in VBAN bps list

    // Official VB-Audio VBAN sample rate table (indices 0..20)
    val SAMPLE_RATES: IntArray = intArrayOf(
        6000, 12000, 24000, 48000, 96000, 192000, 384000,
        8000, 16000, 32000, 64000, 128000, 256000, 512000,
        11025, 22050, 44100, 88200, 176400, 352800, 705600
    )

    data class Header(
        val protocol: Int,
        val sampleRateIndex: Int,
        val sampleCount: Int,
        val channels: Int,
        val bitFormatByte: Int,
        val streamName: String,
        val frameCounter: Long
    ) {
        val sampleRate: Int
            get() = SAMPLE_RATES.getOrNull(sampleRateIndex) ?: 0

        val dataFormat: Int
            get() = bitFormatByte and BIT_FMT_MASK

        val codec: Int
            get() = bitFormatByte and CODEC_MASK

        val isPcm16Audio: Boolean
            get() = protocol == PROTOCOL_AUDIO &&
                codec == 0 &&
                dataFormat == BIT_FMT_INT16 &&
                sampleRate > 0 &&
                channels in 1..8 &&
                sampleCount in 1..MAX_SAMPLES_PER_PACKET
    }

    fun sampleRateToIndex(sampleRate: Int): Int {
        val idx = SAMPLE_RATES.indexOf(sampleRate)
        return if (idx >= 0) idx else 3 // default 48000 Hz
    }

    /**
     * Writes the 28-byte VBAN header into [dest] starting at offset 0.
     */
    fun writeHeader(
        dest: ByteArray,
        protocol: Int,
        srOrBpsIndex: Int,
        nbsField: Int,
        nbcField: Int,
        formatBit: Int,
        streamName: String,
        frameCounter: Int
    ) {
        // Magic "VBAN"
        dest[0] = 'V'.code.toByte()
        dest[1] = 'B'.code.toByte()
        dest[2] = 'A'.code.toByte()
        dest[3] = 'N'.code.toByte()

        dest[4] = ((protocol and PROTOCOL_MASK) or (srOrBpsIndex and SR_INDEX_MASK)).toByte()
        dest[5] = (nbsField and 0xFF).toByte()
        dest[6] = (nbcField and 0xFF).toByte()
        dest[7] = (formatBit and 0xFF).toByte()

        val nameBytes = streamName.toByteArray(StandardCharsets.US_ASCII)
        for (i in 0 until STREAM_NAME_SIZE) {
            dest[8 + i] = if (i < nameBytes.size) nameBytes[i] else 0
        }

        // Frame counter uint32 little-endian
        dest[24] = (frameCounter and 0xFF).toByte()
        dest[25] = ((frameCounter ushr 8) and 0xFF).toByte()
        dest[26] = ((frameCounter ushr 16) and 0xFF).toByte()
        dest[27] = ((frameCounter ushr 24) and 0xFF).toByte()
    }

    /**
     * Parses a 28-byte VBAN header from [data]. Returns null if magic or size is invalid.
     */
    fun parseHeader(data: ByteArray, length: Int): Header? {
        if (length < HEADER_SIZE) return null
        if (data[0] != 'V'.code.toByte() ||
            data[1] != 'B'.code.toByte() ||
            data[2] != 'A'.code.toByte() ||
            data[3] != 'N'.code.toByte()
        ) {
            return null
        }

        val srByte = data[4].toInt() and 0xFF
        val protocol = srByte and PROTOCOL_MASK
        val srIdx = srByte and SR_INDEX_MASK
        val nbs = (data[5].toInt() and 0xFF) + 1
        val nbc = (data[6].toInt() and 0xFF) + 1
        val formatBit = data[7].toInt() and 0xFF

        var end = 8
        while (end < 8 + STREAM_NAME_SIZE && data[end] != 0.toByte()) {
            end++
        }
        val streamName = String(data, 8, end - 8, StandardCharsets.US_ASCII)

        val frame = (data[24].toLong() and 0xFFL) or
            ((data[25].toLong() and 0xFFL) shl 8) or
            ((data[26].toLong() and 0xFFL) shl 16) or
            ((data[27].toLong() and 0xFFL) shl 24)

        return Header(
            protocol = protocol,
            sampleRateIndex = srIdx,
            sampleCount = nbs,
            channels = nbc,
            bitFormatByte = formatBit,
            streamName = streamName,
            frameCounter = frame
        )
    }

    /**
     * Encodes a Voicemeeter Banana script command as a VBAN-TEXT UDP packet.
     */
    fun buildTextPacket(
        streamName: String,
        command: String,
        frameCounter: Int
    ): ByteArray {
        val payload = command.toByteArray(StandardCharsets.UTF_8)
        val packet = ByteArray(HEADER_SIZE + payload.size)
        writeHeader(
            dest = packet,
            protocol = PROTOCOL_TEXT,
            srOrBpsIndex = TXT_BPS_256000_INDEX,
            nbsField = 0,
            nbcField = 0,
            formatBit = TXT_FMT_UTF8,
            streamName = streamName,
            frameCounter = frameCounter
        )
        System.arraycopy(payload, 0, packet, HEADER_SIZE, payload.size)
        return packet
    }

    /**
     * Builds a VBAN-SERVICE PING0 discovery packet.
     */
    fun buildPingPacket(frameCounter: Int): ByteArray {
        val packet = ByteArray(HEADER_SIZE)
        writeHeader(
            dest = packet,
            protocol = PROTOCOL_SERVICE,
            srOrBpsIndex = 0, // Ping0
            nbsField = 0,     // Request
            nbcField = 0,
            formatBit = 0,
            streamName = "VBAN Service",
            frameCounter = frameCounter
        )
        return packet
    }

    /**
     * Encodes a chunk of PCM16 LE samples into a ready-to-send VBAN-AUDIO buffer.
     */
    fun buildAudioPacket(
        streamName: String,
        sampleRate: Int,
        channels: Int,
        samplesPerChannel: Int,
        pcmPayload: ByteArray,
        payloadLength: Int,
        frameCounter: Int
    ): ByteArray {
        val packet = ByteArray(HEADER_SIZE + payloadLength)
        writeHeader(
            dest = packet,
            protocol = PROTOCOL_AUDIO,
            srOrBpsIndex = sampleRateToIndex(sampleRate),
            nbsField = (samplesPerChannel - 1).coerceIn(0, 255),
            nbcField = (channels - 1).coerceIn(0, 255),
            formatBit = BIT_FMT_INT16,
            streamName = streamName,
            frameCounter = frameCounter
        )
        System.arraycopy(pcmPayload, 0, packet, HEADER_SIZE, payloadLength)
        return packet
    }

    /**
     * Extracts the responder application name from a VBAN PING0 reply payload if present.
     */
    fun parsePingReplyAppName(data: ByteArray, length: Int): String? {
        if (length < HEADER_SIZE + 8) return null
        val header = parseHeader(data, length) ?: return null
        if (header.protocol != PROTOCOL_SERVICE) return null
        // Official VBAN_PING0 struct places ApplicationName ASCIIZ around offset 48 bytes inside payload
        val appNameOffset = HEADER_SIZE + 28
        if (length <= appNameOffset) return "VBAN Host"
        val maxLen = (length - appNameOffset).coerceAtMost(64)
        var end = appNameOffset
        while (end < appNameOffset + maxLen && data[end].toInt() != 0) {
            end++
        }
        val raw = String(data, appNameOffset, (end - appNameOffset).coerceAtLeast(0), StandardCharsets.US_ASCII)
            .filter { it.code in 32..126 }
            .trim()
        return raw.ifBlank { "Voicemeeter / VBAN" }
    }
}
