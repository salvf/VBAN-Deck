package com.example

import com.example.audio.AudioMath
import com.example.network.VbanProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VbanProtocolTest {

    @Test
    fun textPacketRoundTripHeader() {
        val script = "Strip[0].Gain=-6.5;"
        val packet = VbanProtocol.buildTextPacket("Command1", script, frameCounter = 42)
        assertEquals(VbanProtocol.HEADER_SIZE + script.toByteArray().size, packet.size)

        val header = VbanProtocol.parseHeader(packet, packet.size)
        assertNotNull(header)
        assertEquals(VbanProtocol.PROTOCOL_TEXT, header!!.protocol)
        assertEquals("Command1", header.streamName)
        assertEquals(42L, header.frameCounter)
        val payload = String(packet, VbanProtocol.HEADER_SIZE, packet.size - VbanProtocol.HEADER_SIZE)
        assertEquals(script, payload)
    }

    @Test
    fun audioPacketMatchesVbanPcm16Spec() {
        val samples = 256
        val channels = 2
        val pcm = ByteArray(samples * channels * 2)
        val packet = VbanProtocol.buildAudioPacket(
            streamName = "PhoneAudio",
            sampleRate = 48000,
            channels = channels,
            samplesPerChannel = samples,
            pcmPayload = pcm,
            payloadLength = pcm.size,
            frameCounter = 0x123456
        )
        assertEquals(VbanProtocol.HEADER_SIZE + 1024, packet.size)

        val header = VbanProtocol.parseHeader(packet, packet.size)!!
        assertTrue(header.isPcm16Audio)
        assertEquals(48000, header.sampleRate)
        assertEquals(256, header.sampleCount)
        assertEquals(2, header.channels)
        assertEquals("PhoneAudio", header.streamName)
        assertEquals(0x123456L, header.frameCounter)
    }

    @Test
    fun pingPacketValidHeader() {
        val ping = VbanProtocol.buildPingPacket(frameCounter = 7)
        assertEquals(28, ping.size)
        val header = VbanProtocol.parseHeader(ping, ping.size)!!
        assertEquals(VbanProtocol.PROTOCOL_SERVICE, header.protocol)
        assertEquals("VBAN Service", header.streamName)
        assertEquals(7L, header.frameCounter)
    }

    @Test
    fun invalidMagicReturnsNull() {
        val junk = ByteArray(28) { 0x41 }
        assertNull(VbanProtocol.parseHeader(junk, junk.size))
    }

    @Test
    fun faderMathSnapsNearZeroAndFormatsDb() {
        val zeroPos = AudioMath.dbToFader(0f)
        assertEquals(0f, AudioMath.faderToDb(zeroPos), 0.001f)
        assertEquals("+6.0 dB", AudioMath.formatDb(6f))
        assertEquals("-∞ dB", AudioMath.formatDb(-60f))
    }
}
