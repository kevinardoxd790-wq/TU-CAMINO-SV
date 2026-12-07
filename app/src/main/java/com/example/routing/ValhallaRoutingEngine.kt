package com.example.routing

import com.example.model.ActiveRoute
import com.example.model.GpsReading
import com.example.model.RouteLatLng
import com.example.model.RouteManeuver
import com.example.model.TrafficAlert
import com.example.model.TravelMode
import com.example.util.ShareCodeCodec
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class ValhallaRoutingEngine {

  suspend fun calculateRoute(
    fromLat: Double,
    fromLng: Double,
    toLat: Double,
    toLng: Double,
    mode: TravelMode
  ): Result<ActiveRoute> =
    withContext(Dispatchers.IO) {
      val valhallaResult = fetchValhallaRoute(fromLat, fromLng, toLat, toLng, mode)
      if (valhallaResult.isSuccess) {
        return@withContext valhallaResult
      }
      // Fallback to OSRM driving if Valhalla is temporarily busy
      if (mode == TravelMode.VEHICLE) {
        val osrmResult = fetchOsrmDrivingFallback(fromLat, fromLng, toLat, toLng)
        if (osrmResult.isSuccess) return@withContext osrmResult
      }
      valhallaResult
    }

  private fun readResponseText(conn: HttpURLConnection, statusCode: Int): String {
    val rawStream: InputStream =
      (if (statusCode in 200..299) conn.inputStream else conn.errorStream) ?: return ""
    val decodedStream =
      if ("gzip".equals(conn.contentEncoding, ignoreCase = true)) {
        GZIPInputStream(rawStream)
      } else {
        rawStream
      }
    return BufferedReader(InputStreamReader(decodedStream, Charsets.UTF_8)).use { it.readText() }
  }

  private fun fetchValhallaRoute(
    fromLat: Double,
    fromLng: Double,
    toLat: Double,
    toLng: Double,
    mode: TravelMode
  ): Result<ActiveRoute> {
    var conn: HttpURLConnection? = null
    return try {
      val body =
        JSONObject().apply {
          put(
            "locations",
            JSONArray().apply {
              put(JSONObject().apply {
                put("lat", fromLat)
                put("lon", fromLng)
              })
              put(JSONObject().apply {
                put("lat", toLat)
                put("lon", toLng)
              })
            }
          )
          put("costing", mode.valhallaCosting)
          if (mode == TravelMode.VEHICLE) {
            put(
              "costing_options",
              JSONObject().apply {
                put(
                  "auto",
                  JSONObject().apply {
                    put("ignore_oneways", false)
                    put("ignore_restrictions", false)
                    put("ignore_closures", false)
                    put("ignore_access", false)
                    put("shortest", false)
                    put("use_highways", 0.7)
                  }
                )
              }
            )
          }
          put("language", "es-ES")
          put("directions_type", "instructions")
          put(
            "directions_options",
            JSONObject().apply {
              put("units", "kilometers")
              put("language", "es-ES")
            }
          )
        }

      val url = URL("https://valhalla1.openstreetmap.de/route")
      conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 8000
        readTimeout = 10000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        setRequestProperty("Accept-Encoding", "gzip")
        setRequestProperty("X-Client-Id", "tucaminosv-android-app")
        setRequestProperty("User-Agent", "TuCaminoSV/1.0")
      }

      OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
        writer.write(body.toString())
        writer.flush()
      }

      val statusCode = conn.responseCode
      val rawText = readResponseText(conn, statusCode)
      val byteCount =
        conn.contentLengthLong.takeIf { it > 0L } ?: rawText.toByteArray(Charsets.UTF_8).size.toLong()

      if (statusCode !in 200..299) {
        val errObj = runCatching { JSONObject(rawText) }.getOrNull()
        val msg = errObj?.optString("error")?.takeIf { it.isNotBlank() }
          ?: "No se encontró ruta ($statusCode)"
        return Result.failure(IllegalStateException(msg))
      }

      val root = JSONObject(rawText)
      val trip = root.getJSONObject("trip")
      val summary = trip.getJSONObject("summary")
      val totalKm = summary.optDouble("length", 0.0)
      val totalSec = summary.optDouble("time", 0.0).toInt()
      val legs = trip.getJSONArray("legs")
      val firstLeg = legs.getJSONObject(0)
      val encodedShape = firstLeg.getString("shape")
      val points = decodePolyline(encodedShape, precision = 1e6)

      val maneuversList = mutableListOf<RouteManeuver>()
      val maneuversJson = firstLeg.optJSONArray("maneuvers")
      if (maneuversJson != null) {
        for (i in 0 until maneuversJson.length()) {
          val m = maneuversJson.getJSONObject(i)
          val streetArr = m.optJSONArray("street_names")
          val street = if (streetArr != null && streetArr.length() > 0) streetArr.optString(0) else null
          maneuversList.add(
            RouteManeuver(
              instruction = m.optString("instruction", "Continúa por la ruta"),
              lengthMeters = m.optDouble("length", 0.0) * 1000.0,
              timeSeconds = m.optDouble("time", 0.0).toInt(),
              streetName = street
            )
          )
        }
      }

      val endGap =
        points.lastOrNull()?.let {
          ShareCodeCodec.distanceMeters(it.lat, it.lng, toLat, toLng)
        } ?: 0.0

      Result.success(
        ActiveRoute(
          travelMode = mode,
          points = points,
          totalDistanceMeters = totalKm * 1000.0,
          totalTimeSeconds = totalSec,
          maneuvers = maneuversList,
          destLat = toLat,
          destLng = toLng,
          endGapMeters = endGap,
          bytesDownloaded = byteCount
        )
      )
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  private fun fetchOsrmDrivingFallback(
    fromLat: Double,
    fromLng: Double,
    toLat: Double,
    toLng: Double
  ): Result<ActiveRoute> {
    var conn: HttpURLConnection? = null
    return try {
      val url =
        URL(
          "https://router.project-osrm.org/route/v1/driving/$fromLng,$fromLat;$toLng,$toLat?overview=full&geometries=polyline"
        )
      conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 8000
        readTimeout = 10000
        setRequestProperty("Accept-Encoding", "gzip")
        setRequestProperty("User-Agent", "RutaVivaAndroid/1.0")
      }
      val statusCode = conn.responseCode
      val rawText = readResponseText(conn, statusCode)
      val byteCount =
        conn.contentLengthLong.takeIf { it > 0L } ?: rawText.toByteArray(Charsets.UTF_8).size.toLong()
      if (statusCode !in 200..299) {
        return Result.failure(IllegalStateException("Error de ruta ($statusCode)"))
      }
      val root = JSONObject(rawText)
      val routeObj = root.getJSONArray("routes").getJSONObject(0)
      val points = decodePolyline(routeObj.getString("geometry"), precision = 1e5)
      val endGap =
        points.lastOrNull()?.let {
          ShareCodeCodec.distanceMeters(it.lat, it.lng, toLat, toLng)
        } ?: 0.0

      Result.success(
        ActiveRoute(
          travelMode = TravelMode.VEHICLE,
          points = points,
          totalDistanceMeters = routeObj.optDouble("distance", 0.0),
          totalTimeSeconds = routeObj.optDouble("duration", 0.0).toInt(),
          maneuvers = emptyList(),
          destLat = toLat,
          destLng = toLng,
          endGapMeters = endGap,
          bytesDownloaded = byteCount
        )
      )
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      conn?.disconnect()
    }
  }

  fun decodePolyline(encoded: String, precision: Double): List<RouteLatLng> {
    val poly = ArrayList<RouteLatLng>()
    var index = 0
    val len = encoded.length
    var lat = 0
    var lng = 0

    while (index < len) {
      var b: Int
      var shift = 0
      var result = 0
      do {
        b = encoded[index++].code - 63
        result = result or ((b and 0x1f) shl shift)
        shift += 5
      } while (b >= 0x20 && index < len)
      val dlat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
      lat += dlat

      if (index >= len) break
      shift = 0
      result = 0
      do {
        b = encoded[index++].code - 63
        result = result or ((b and 0x1f) shl shift)
        shift += 5
      } while (b >= 0x20 && index < len)
      val dlng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
      lng += dlng

      poly.add(RouteLatLng(lat / precision, lng / precision))
    }
    return poly
  }

  companion object {
    fun evaluateTrafficRules(
      myLocation: GpsReading?,
      route: ActiveRoute?,
      mode: TravelMode
    ): TrafficAlert? {
      if (mode != TravelMode.VEHICLE || route == null) return null

      // 1. Check if destination cannot be reached directly by car (pedestrian zone / restricted street)
      if (route.endGapMeters > 45.0) {
        return TrafficAlert.PedestrianOnlyAccess(gapMeters = route.endGapMeters.toInt())
      }

      // 2. Check if driver is moving opposite to the directed driving route segment (wrong-way)
      if (myLocation != null && myLocation.speedMps >= 2.2 && route.points.size >= 2) {
        var bestIdx = -1
        var bestDist = Double.MAX_VALUE
        for (i in 0 until route.points.size - 1) {
          val p = route.points[i]
          val d = ShareCodeCodec.distanceMeters(myLocation.lat, myLocation.lng, p.lat, p.lng)
          if (d < bestDist) {
            bestDist = d
            bestIdx = i
          }
        }
        if (bestIdx >= 0 && bestDist <= 38.0) {
          val a = route.points[bestIdx]
          val b = route.points[bestIdx + 1]
          val segLen = ShareCodeCodec.distanceMeters(a.lat, a.lng, b.lat, b.lng)
          if (segLen >= 8.0) {
            val expectedBearing = computeBearingDeg(a.lat, a.lng, b.lat, b.lng)
            val diff = angularDifferenceDeg(myLocation.bearingDeg, expectedBearing)
            if (diff > 130.0) {
              val street = route.maneuvers.firstOrNull()?.streetName
              return TrafficAlert.WrongWay(streetName = street)
            }
          }
        }
      }
      return null
    }

    fun minDistanceToRouteMeters(lat: Double, lng: Double, route: ActiveRoute): Double {
      if (route.points.isEmpty()) return Double.MAX_VALUE
      var minD = Double.MAX_VALUE
      // Sample every vertex cleanly (polylines are typically < 400 pts)
      for (pt in route.points) {
        val d = ShareCodeCodec.distanceMeters(lat, lng, pt.lat, pt.lng)
        if (d < minD) minD = d
      }
      return minD
    }

    private fun computeBearingDeg(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
      val phi1 = Math.toRadians(lat1)
      val phi2 = Math.toRadians(lat2)
      val dLon = Math.toRadians(lng2 - lng1)
      val y = sin(dLon) * cos(phi2)
      val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
      return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    private fun angularDifferenceDeg(a: Double, b: Double): Double {
      val diff = abs(a - b) % 360.0
      return if (diff > 180.0) 360.0 - diff else diff
    }
  }
}
