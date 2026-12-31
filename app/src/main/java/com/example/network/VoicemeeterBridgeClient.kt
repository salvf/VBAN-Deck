package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class BridgeStripSnapshot(
    val index: Int,
    val label: String?,
    val gainDb: Float,
    val mute: Boolean,
    val solo: Boolean,
    val mono: Boolean,
    val a1: Boolean,
    val a2: Boolean,
    val a3: Boolean,
    val b1: Boolean,
    val b2: Boolean,
    val levelDb: Float
)

data class BridgeBusSnapshot(
    val index: Int,
    val label: String?,
    val gainDb: Float,
    val mute: Boolean,
    val mono: Boolean,
    val eqOn: Boolean,
    val levelDb: Float
)

data class BridgeStateSnapshot(
    val version: String,
    val strips: List<BridgeStripSnapshot>,
    val buses: List<BridgeBusSnapshot>,
    val latencyMs: Long
)

/**
 * Optional HTTP client for a local Windows bridge wrapping the official VoicemeeterRemote64.dll.
 * Allows true bidirectional parameter sync and real-time peak meters over LAN.
 *
 * Expected endpoints:
 * - GET  http://{host}:{port}/api/state
 * - POST http://{host}:{port}/api/command  body: {"script":"Strip[0].Gain=-3.5;"}
 */
class VoicemeeterBridgeClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(1500, TimeUnit.MILLISECONDS)
        .readTimeout(1500, TimeUnit.MILLISECONDS)
        .writeTimeout(1500, TimeUnit.MILLISECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchState(hostIp: String, port: Int): Result<BridgeStateSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "http://${hostIp.trim()}:$port/api/state"
                val request = Request.Builder().url(url).get().build()
                val startNs = System.nanoTime()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}")
                    }
                    val body = response.body?.string() ?: error("Empty response")
                    val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    parseSnapshot(body, latencyMs)
                }
            }
        }

    suspend fun sendCommand(
        hostIp: String,
        port: Int,
        script: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "http://${hostIp.trim()}:$port/api/command"
            val payload = JSONObject().put("script", script).toString()
            val request = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}")
                }
            }
        }
    }

    private fun parseSnapshot(json: String, latencyMs: Long): BridgeStateSnapshot {
        val root = JSONObject(json)
        val version = root.optString("version", "Voicemeeter Banana")

        val stripsArr = root.optJSONArray("strips") ?: JSONArray()
        val strips = mutableListOf<BridgeStripSnapshot>()
        for (i in 0 until stripsArr.length()) {
            val obj = stripsArr.getJSONObject(i)
            strips.add(
                BridgeStripSnapshot(
                    index = obj.optInt("index", i),
                    label = obj.optString("label").takeIf { it.isNotBlank() },
                    gainDb = obj.optDouble("gain", 0.0).toFloat(),
                    mute = obj.optBoolean("mute", false),
                    solo = obj.optBoolean("solo", false),
                    mono = obj.optBoolean("mono", false),
                    a1 = obj.optBoolean("a1", false),
                    a2 = obj.optBoolean("a2", false),
                    a3 = obj.optBoolean("a3", false),
                    b1 = obj.optBoolean("b1", false),
                    b2 = obj.optBoolean("b2", false),
                    levelDb = obj.optDouble("levelDb", -60.0).toFloat()
                )
            )
        }

        val busesArr = root.optJSONArray("buses") ?: JSONArray()
        val buses = mutableListOf<BridgeBusSnapshot>()
        for (i in 0 until busesArr.length()) {
            val obj = busesArr.getJSONObject(i)
            buses.add(
                BridgeBusSnapshot(
                    index = obj.optInt("index", i),
                    label = obj.optString("label").takeIf { it.isNotBlank() },
                    gainDb = obj.optDouble("gain", 0.0).toFloat(),
                    mute = obj.optBoolean("mute", false),
                    mono = obj.optBoolean("mono", false),
                    eqOn = obj.optBoolean("eq", false),
                    levelDb = obj.optDouble("levelDb", -60.0).toFloat()
                )
            )
        }

        return BridgeStateSnapshot(
            version = version,
            strips = strips,
            buses = buses,
            latencyMs = latencyMs
        )
    }
}
