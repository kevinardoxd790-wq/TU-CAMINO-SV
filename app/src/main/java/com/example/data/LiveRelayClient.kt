package com.example.data

import android.util.Log
import com.example.model.BeaconStatus
import com.example.model.EcoDataMode
import com.example.model.GpsReading
import com.example.model.LiveBeacon
import com.example.util.ShareCodeCodec
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

/**
 * Zero-key, zero-login real-time location relay over HTTPS + WebSocket (ntfy.sh).
 * Topics are derived via SHA-256 from the exclusive share code so only participants
 * who know the code/link can publish or listen to live movement updates.
 */
class LiveRelayClient(
  private val prefs: DataPreferences,
  private val relayBaseHttps: String = DEFAULT_RELAY_HTTPS
) {
  private val httpClient =
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .writeTimeout(10, TimeUnit.SECONDS)
      .pingInterval(25, TimeUnit.SECONDS)
      .build()

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  suspend fun createLiveBeacon(
    shareCode: String,
    hostAlias: String,
    reading: GpsReading,
    ecoMode: EcoDataMode
  ): Result<Long> =
    withContext(Dispatchers.IO) {
      val normalized = ShareCodeCodec.normalizeCode(shareCode)
        ?: return@withContext Result.failure(IllegalArgumentException("Código inválido"))
      val deviceId = prefs.getOrCreateDeviceId()
      val now = System.currentTimeMillis()
      val safeAlias = hostAlias.trim().take(40).ifBlank { "Mi ubicación" }
      val beacon =
        LiveBeacon(
          shareCode = normalized,
          ownerId = deviceId,
          hostAlias = safeAlias,
          lat = reading.lat.coerceIn(-90.0, 90.0),
          lng = reading.lng.coerceIn(-180.0, 180.0),
          accuracyM = reading.accuracyM.coerceIn(0.0, 10000.0),
          speedMps = reading.speedMps.coerceIn(0.0, 200.0),
          bearingDeg = ((reading.bearingDeg % 360.0) + 360.0) % 360.0,
          status = BeaconStatus.LIVE.name,
          ecoMode = ecoMode.name,
          seq = 1L,
          createdAtMs = now,
          updatedAtMs = now
        )
      publishBeacon(beacon).onSuccess { prefs.saveActiveBroadcast(beacon) }
    }

  suspend fun publishPositionDelta(
    shareCode: String,
    reading: GpsReading,
    seq: Long
  ): Result<Long> =
    withContext(Dispatchers.IO) {
      val normalized = ShareCodeCodec.normalizeCode(shareCode)
        ?: return@withContext Result.failure(IllegalArgumentException("Código inválido"))
      val current = prefs.getActiveBroadcast()?.takeIf { it.shareCode == normalized }
      val deviceId = current?.ownerId?.takeIf { it.isNotBlank() } ?: prefs.getOrCreateDeviceId()
      val alias = current?.hostAlias ?: prefs.getDisplayName()
      val ecoMode = current?.ecoMode ?: EcoDataMode.EXTREME.name
      val now = System.currentTimeMillis()

      val updated =
        LiveBeacon(
          shareCode = normalized,
          ownerId = deviceId,
          hostAlias = alias,
          lat = reading.lat.coerceIn(-90.0, 90.0),
          lng = reading.lng.coerceIn(-180.0, 180.0),
          accuracyM = reading.accuracyM.coerceIn(0.0, 10000.0),
          speedMps = reading.speedMps.coerceIn(0.0, 200.0),
          bearingDeg = ((reading.bearingDeg % 360.0) + 360.0) % 360.0,
          status = current?.status ?: BeaconStatus.LIVE.name,
          ecoMode = ecoMode,
          seq = seq.coerceAtLeast(1L),
          createdAtMs = current?.createdAtMs?.takeIf { it > 0L } ?: now,
          updatedAtMs = now
        )

      publishBeacon(updated).onSuccess { prefs.saveActiveBroadcast(updated) }
    }

  suspend fun updateBeaconState(
    shareCode: String,
    status: BeaconStatus,
    ecoMode: EcoDataMode,
    hostAlias: String,
    seq: Long
  ): Result<Long> =
    withContext(Dispatchers.IO) {
      val normalized = ShareCodeCodec.normalizeCode(shareCode)
        ?: return@withContext Result.failure(IllegalArgumentException("Código inválido"))
      val current = prefs.getActiveBroadcast()?.takeIf { it.shareCode == normalized }
      val deviceId = current?.ownerId?.takeIf { it.isNotBlank() } ?: prefs.getOrCreateDeviceId()
      val safeAlias = hostAlias.trim().take(40).ifBlank { "Mi ubicación" }
      val now = System.currentTimeMillis()

      val updated =
        (current ?: LiveBeacon(shareCode = normalized, ownerId = deviceId, createdAtMs = now)).copy(
          hostAlias = safeAlias,
          status = status.name,
          ecoMode = ecoMode.name,
          seq = seq.coerceAtLeast((current?.seq ?: 1L) + 1L),
          updatedAtMs = now
        )

      publishBeacon(updated).onSuccess {
        if (status == BeaconStatus.ENDED) {
          prefs.saveActiveBroadcast(null)
        } else {
          prefs.saveActiveBroadcast(updated)
        }
      }
    }

  suspend fun fetchLatestBeaconByCode(rawCode: String): Result<LiveBeacon?> =
    withContext(Dispatchers.IO) {
      val code = ShareCodeCodec.normalizeCode(rawCode)
        ?: return@withContext Result.failure(IllegalArgumentException("Código de ubicación inválido."))
      val topic = deriveTopic(code)
      try {
        val req =
          Request.Builder()
            .url("$relayBaseHttps/$topic/json?poll=1&since=12h")
            .addHeader("Accept-Encoding", "gzip")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) {
            return@withContext Result.failure(
              IllegalStateException("Error consultando ubicación (${resp.code})")
            )
          }
          val body = resp.body?.string().orEmpty()
          Result.success(extractLatestFromNdjson(body))
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  fun observeBeaconByCode(rawCode: String): Flow<LiveBeacon?> = callbackFlow {
    val code = ShareCodeCodec.normalizeCode(rawCode)
      ?: throw IllegalArgumentException("Código de ubicación inválido.")
    val topic = deriveTopic(code)
    var latestSeq = 0L
    var latestUpdatedAt = 0L

    fun emitIfNewer(candidate: LiveBeacon) {
      if (!candidate.shareCode.equals(code, ignoreCase = true)) return
      if (candidate.seq > latestSeq || candidate.updatedAtMs > latestUpdatedAt) {
        latestSeq = maxOf(latestSeq, candidate.seq)
        latestUpdatedAt = maxOf(latestUpdatedAt, candidate.updatedAtMs)
        trySend(candidate)
      }
    }

    // 1. Immediate cached snapshot from last 12h so joiners see current position right away
    val snapshot = fetchLatestBeaconByCode(code)
    snapshot
      .onSuccess { existing ->
        if (existing != null) {
          emitIfNewer(existing)
        } else {
          trySend(null)
        }
      }
      .onFailure { err ->
        close(err)
        return@callbackFlow
      }

    // 2. Real-time push over WebSocket with automatic self-healing reconnect
    val wsBase =
      relayBaseHttps.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")
    var activeSocket: WebSocket? = null

    val wsJob =
      launch(Dispatchers.IO) {
        var firstConnect = true
        while (isActive) {
          val sinceParam = if (firstConnect) "2m" else "1m"
          firstConnect = false
          val wsUrl = "$wsBase/$topic/ws?since=$sinceParam"
          val wsReq = Request.Builder().url(wsUrl).build()

          val closedSignal = CompletableDeferred<Unit>()

          val socket =
            httpClient.newWebSocket(
              wsReq,
              object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                  val parsed = parseNtfyEnvelope(text) ?: return
                  emitIfNewer(parsed)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                  Log.w(TAG, "Relay WebSocket reconnecting: ${t.message}")
                  closedSignal.complete(Unit)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                  closedSignal.complete(Unit)
                }
              }
            )
          activeSocket = socket

          closedSignal.await()
          runCatching { socket.close(1000, "reconnect") }
          if (isActive) {
            delay(3500L)
            // Catch any packet sent while reconnecting
            fetchLatestBeaconByCode(code).onSuccess { latest ->
              if (latest != null) emitIfNewer(latest)
            }
          }
        }
      }

    awaitClose {
      wsJob.cancel()
      runCatching { activeSocket?.close(1000, "closed") }
    }
  }

  private suspend fun publishBeacon(beacon: LiveBeacon): Result<Long> {
    val topic = deriveTopic(beacon.shareCode)
    val payload = encodeBeaconPayload(beacon)
    val byteCount = payload.toByteArray(Charsets.UTF_8).size.toLong()

    var attempt = 0
    while (attempt < 2) {
      attempt++
      try {
        val req =
          Request.Builder()
            .url("$relayBaseHttps/$topic")
            .addHeader("Content-Type", "application/json")
            .addHeader("X-Title", "loc")
            .addHeader("X-Priority", "2")
            .post(payload.toRequestBody(jsonMediaType))
            .build()
        httpClient.newCall(req).execute().use { resp ->
          if (resp.code == 429 && attempt == 1) {
            val retrySec = resp.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 5L) ?: 2L
            delay(retrySec * 1000L)
            return@use
          }
          if (!resp.isSuccessful) {
            return Result.failure(
              IllegalStateException("Error enviando ubicación (${resp.code})")
            )
          }
          return Result.success(byteCount)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        if (attempt >= 2) {
          return Result.failure(e)
        }
        delay(1000L)
      }
    }
    return Result.failure(IllegalStateException("No se pudo enviar la ubicación en tiempo real"))
  }

  companion object {
    private const val TAG = "LiveRelayClient"
    const val DEFAULT_RELAY_HTTPS = "https://ntfy.sh"

    fun deriveTopic(rawCode: String): String {
      val clean = ShareCodeCodec.normalizeCode(rawCode) ?: rawCode.trim().uppercase()
      val digest = MessageDigest.getInstance("SHA-256").digest("tucaminosv-live-v1:$clean".toByteArray())
      val hex = digest.joinToString("") { b -> "%02x".format(b) }
      return "tcsv-${hex.take(20)}"
    }

    fun encodeBeaconPayload(b: LiveBeacon): String {
      return JSONObject()
        .apply {
          put("c", b.shareCode)
          put("o", b.ownerId)
          put("a", b.hostAlias)
          put("la", b.lat)
          put("ln", b.lng)
          put("ac", b.accuracyM)
          put("sp", b.speedMps)
          put("br", b.bearingDeg)
          put("st", b.status)
          put("em", b.ecoMode)
          put("q", b.seq)
          put("cr", b.createdAtMs)
          put("up", b.updatedAtMs)
        }
        .toString()
    }

    fun parseBeaconPayload(rawJson: String): LiveBeacon? {
      if (rawJson.isBlank()) return null
      return runCatching {
        val obj = JSONObject(rawJson)
        val code = obj.optString("c")
        if (code.isBlank()) return@runCatching null
        LiveBeacon(
          shareCode = code,
          ownerId = obj.optString("o", ""),
          hostAlias = obj.optString("a", "Mi ubicación"),
          lat = obj.optDouble("la", 0.0),
          lng = obj.optDouble("ln", 0.0),
          accuracyM = obj.optDouble("ac", 0.0),
          speedMps = obj.optDouble("sp", 0.0),
          bearingDeg = obj.optDouble("br", 0.0),
          status = obj.optString("st", BeaconStatus.LIVE.name),
          ecoMode = obj.optString("em", EcoDataMode.EXTREME.name),
          seq = obj.optLong("q", 1L),
          createdAtMs = obj.optLong("cr", 0L),
          updatedAtMs = obj.optLong("up", 0L)
        )
      }.getOrNull()
    }

    fun parseNtfyEnvelope(line: String): LiveBeacon? {
      if (line.isBlank()) return null
      return runCatching {
        val env = JSONObject(line)
        if (env.optString("event") != "message") return@runCatching null
        val msg = env.optString("message")
        parseBeaconPayload(msg)
      }.getOrNull()
    }

    fun extractLatestFromNdjson(ndjson: String): LiveBeacon? {
      if (ndjson.isBlank()) return null
      var best: LiveBeacon? = null
      for (line in ndjson.lineSequence()) {
        val parsed = parseNtfyEnvelope(line) ?: continue
        if (
          best == null ||
            parsed.seq > best.seq ||
            (parsed.seq == best.seq && parsed.updatedAtMs > best.updatedAtMs)
        ) {
          best = parsed
        }
      }
      return best
    }
  }
}
