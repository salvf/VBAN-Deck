package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger

data class DiscoveredVbanHost(
    val ip: String,
    val appName: String,
    val latencyMs: Long
)

/**
 * UDP client sending Voicemeeter Remote API commands natively through VBAN-TEXT
 * and discovering Voicemeeter instances via VBAN-SERVICE PING0.
 */
class VoicemeeterVbanClient {
    private val frameCounter = AtomicInteger(0)
    private var txSocket: DatagramSocket? = null

    private fun getSocket(): DatagramSocket {
        val existing = txSocket
        if (existing != null && !existing.isClosed) return existing
        return DatagramSocket().also { txSocket = it }
    }

    suspend fun sendCommand(
        hostIp: String,
        port: Int,
        streamName: String,
        command: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedHost = hostIp.trim()
            require(trimmedHost.isNotEmpty()) { "IP address is empty" }
            require(port in 1..65535) { "Invalid port" }
            val packetBytes = VbanProtocol.buildTextPacket(
                streamName = streamName.ifBlank { "Command1" },
                command = command,
                frameCounter = frameCounter.getAndIncrement()
            )
            val address = InetAddress.getByName(trimmedHost)
            val datagram = DatagramPacket(packetBytes, packetBytes.size, address, port)
            synchronized(this@VoicemeeterVbanClient) {
                getSocket().send(datagram)
            }
        }
    }

    /**
     * Sends a VBAN-SERVICE PING0 packet to a single host and waits briefly for a reply.
     */
    suspend fun pingHost(
        hostIp: String,
        port: Int,
        timeoutMs: Int = 900
    ): DiscoveredVbanHost? = withContext(Dispatchers.IO) {
        val trimmed = hostIp.trim()
        if (trimmed.isEmpty() || port !in 1..65535) return@withContext null
        runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val payload = VbanProtocol.buildPingPacket(frameCounter.getAndIncrement())
                val target = InetAddress.getByName(trimmed)
                val startNs = System.nanoTime()
                socket.send(DatagramPacket(payload, payload.size, target, port))
                val recvBuf = ByteArray(1024)
                val reply = DatagramPacket(recvBuf, recvBuf.size)
                socket.receive(reply)
                val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                val appName = VbanProtocol.parsePingReplyAppName(recvBuf, reply.length) ?: "VBAN Host"
                DiscoveredVbanHost(
                    ip = reply.address.hostAddress ?: trimmed,
                    appName = appName,
                    latencyMs = latencyMs
                )
            }
        }.getOrNull()
    }

    /**
     * Lightweight LAN sweep sending VBAN PING0 to all hosts on the current /24 subnet.
     * No root or extra permissions required.
     */
    suspend fun scanLocalSubnet(
        localIp: String,
        port: Int = VbanProtocol.DEFAULT_PORT,
        listenMs: Long = 1200L
    ): List<DiscoveredVbanHost> = withContext(Dispatchers.IO) {
        val parts = localIp.split(".")
        if (parts.size != 4) return@withContext emptyList()
        val prefix = "${parts[0]}.${parts[1]}.${parts[2]}."
        val found = linkedMapOf<String, DiscoveredVbanHost>()

        runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 180
                val pingBytes = VbanProtocol.buildPingPacket(frameCounter.getAndIncrement())
                val startNs = System.nanoTime()

                // Send broadcast first
                runCatching {
                    val bcast = InetAddress.getByName("${prefix}255")
                    socket.send(DatagramPacket(pingBytes, pingBytes.size, bcast, port))
                }
                // Also unicast sweep /24 for routers that drop UDP broadcast
                for (host in 1..254) {
                    val ip = "$prefix$host"
                    if (ip == localIp) continue
                    runCatching {
                        val addr = InetAddress.getByName(ip)
                        socket.send(DatagramPacket(pingBytes, pingBytes.size, addr, port))
                    }
                }

                val buf = ByteArray(1024)
                val deadline = System.currentTimeMillis() + listenMs
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        socket.receive(pkt)
                        val senderIp = pkt.address.hostAddress ?: continue
                        if (!found.containsKey(senderIp)) {
                            val header = VbanProtocol.parseHeader(buf, pkt.length)
                            if (header != null && header.protocol == VbanProtocol.PROTOCOL_SERVICE) {
                                val elapsed = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                                val name = VbanProtocol.parsePingReplyAppName(buf, pkt.length) ?: "VBAN Host"
                                found[senderIp] = DiscoveredVbanHost(senderIp, name, elapsed)
                            }
                        }
                    } catch (_: SocketTimeoutException) {
                        // continue until deadline
                    }
                }
            }
        }
        found.values.sortedBy { it.ip }
    }

    fun close() {
        synchronized(this) {
            runCatching { txSocket?.close() }
            txSocket = null
        }
    }

    companion object {
        /**
         * Returns the device's active local IPv4 LAN address (prefers wlan/eth).
         */
        fun getLocalLanIp(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val candidates = mutableListOf<Pair<Int, String>>()
                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback) continue
                    val priority = when {
                        iface.name.startsWith("wlan", ignoreCase = true) -> 0
                        iface.name.startsWith("eth", ignoreCase = true) -> 1
                        iface.name.startsWith("ap", ignoreCase = true) -> 2
                        else -> 3
                    }
                    for (addr in iface.inetAddresses.toList()) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            candidates.add(priority to (addr.hostAddress ?: continue))
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second
            }.getOrNull()
        }
    }
}
