package com.example.routing

import com.example.model.ElSalvadorPlace
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

object ElSalvadorPlaces {
  // Default center: San Salvador, El Salvador
  const val DEFAULT_LAT = 13.6929
  const val DEFAULT_LNG = -89.2182

  // Instant 0-byte offline directory covering major cities & landmarks in El Salvador
  val builtInPlaces: List<ElSalvadorPlace> =
    listOf(
      ElSalvadorPlace("Centro Histórico San Salvador", "San Salvador", 13.6975, -89.1914),
      ElSalvadorPlace("Metrocentro San Salvador", "San Salvador", 13.7056, -89.2121),
      ElSalvadorPlace("Plaza Salvador del Mundo", "San Salvador", 13.7013, -89.2244),
      ElSalvadorPlace("Multiplaza Panamericana", "Antiguo Cuscatlán", 13.6793, -89.2478),
      ElSalvadorPlace("Santa Tecla (Parque Daniel Hernández)", "La Libertad", 13.6769, -89.2797),
      ElSalvadorPlace("Soyapango (Plaza Mundo)", "San Salvador", 13.6989, -89.1506),
      ElSalvadorPlace("Ciudad Merliot", "Antiguo Cuscatlán", 13.6736, -89.2614),
      ElSalvadorPlace("Puerto de La Libertad", "La Libertad", 13.4883, -89.3220),
      ElSalvadorPlace("Playa El Tunco", "La Libertad", 13.4926, -89.3831),
      ElSalvadorPlace("Aeropuerto Internacional (SAL)", "La Paz", 13.4409, -89.0557),
      ElSalvadorPlace("Santa Ana (Parque Libertad)", "Santa Ana", 13.9942, -89.5597),
      ElSalvadorPlace("San Miguel (Parque Guzmán)", "San Miguel", 13.4834, -88.1833),
      ElSalvadorPlace("Sonsonate Centro", "Sonsonate", 13.7189, -89.7242),
      ElSalvadorPlace("San Vicente", "San Vicente", 13.6333, -88.8000),
      ElSalvadorPlace("Usulután", "Usulután", 13.3500, -88.4500),
      ElSalvadorPlace("Ahuachapán", "Ahuachapán", 13.9214, -89.8450),
      ElSalvadorPlace("Cojutepeque", "Cuscatlán", 13.7167, -88.9333),
      ElSalvadorPlace("Zacatecoluca", "La Paz", 13.5000, -88.8667),
      ElSalvadorPlace("Chalatenango", "Chalatenango", 14.0333, -88.9333),
      ElSalvadorPlace("Lago de Coatepeque", "Santa Ana", 13.8630, -89.5535),
      ElSalvadorPlace("Volcán de San Salvador (El Boquerón)", "La Libertad", 13.7339, -89.2886),
      ElSalvadorPlace("Suchitoto", "Cuscatlán", 13.9381, -89.0278),
      ElSalvadorPlace("Ataco (Ruta de Las Flores)", "Ahuachapán", 13.8703, -89.8486),
      ElSalvadorPlace("La Unión", "La Unión", 13.3369, -87.8439)
    )

  fun filterBuiltIn(query: String): List<ElSalvadorPlace> {
    val clean = query.trim().lowercase()
    if (clean.isBlank()) return builtInPlaces.take(8)
    return builtInPlaces.filter {
      it.name.lowercase().contains(clean) || it.department.lowercase().contains(clean)
    }
  }

  suspend fun searchOnlineInElSalvador(query: String): Pair<List<ElSalvadorPlace>, Long> =
    withContext(Dispatchers.IO) {
      val clean = query.trim()
      if (clean.length < 3) return@withContext emptyList<ElSalvadorPlace>() to 0L
      var conn: HttpURLConnection? = null
      try {
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url =
          URL(
            "https://nominatim.openstreetmap.org/search?q=$encoded&countrycodes=sv&format=jsonv2&limit=6&addressdetails=1"
          )
        conn = (url.openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 6000
          readTimeout = 8000
          setRequestProperty("Accept-Encoding", "gzip")
          setRequestProperty("User-Agent", "RutaVivaAndroid/1.0 (ElSalvadorNavigation)")
          setRequestProperty("Accept-Language", "es")
        }
        if (conn.responseCode !in 200..299) {
          return@withContext emptyList<ElSalvadorPlace>() to 0L
        }
        val decodedStream =
          if ("gzip".equals(conn.contentEncoding, ignoreCase = true)) {
            GZIPInputStream(conn.inputStream)
          } else {
            conn.inputStream
          }
        val raw = BufferedReader(InputStreamReader(decodedStream, Charsets.UTF_8)).use { it.readText() }
        val bytes =
          conn.contentLengthLong.takeIf { it > 0L } ?: raw.toByteArray(Charsets.UTF_8).size.toLong()
        val arr = JSONArray(raw)
        val out = mutableListOf<ElSalvadorPlace>()
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          val display = obj.optString("display_name", "")
          val shortName =
            obj.optString("name").takeIf { it.isNotBlank() }
              ?: display.substringBefore(",").trim().ifBlank { "Lugar en El Salvador" }
          val addr = obj.optJSONObject("address")
          val dept =
            addr?.optString("state")?.takeIf { it.isNotBlank() }
              ?: addr?.optString("city")?.takeIf { it.isNotBlank() }
              ?: "El Salvador"
          val lat = obj.optString("lat").toDoubleOrNull() ?: continue
          val lng = obj.optString("lon").toDoubleOrNull() ?: continue
          out.add(ElSalvadorPlace(name = shortName, department = dept, lat = lat, lng = lng))
        }
        out to bytes
      } catch (_: Exception) {
        emptyList<ElSalvadorPlace>() to 0L
      } finally {
        conn?.disconnect()
      }
    }

  suspend fun resolveShortMapsUrl(shortUrl: String): String? =
    withContext(Dispatchers.IO) {
      var currentUrl = shortUrl
      repeat(4) {
        var conn: HttpURLConnection? = null
        try {
          conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = "HEAD"
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("User-Agent", "TuCaminoSV/1.0")
          }
          val status = conn.responseCode
          if (status in 300..399) {
            val next = conn.getHeaderField("Location") ?: return@withContext currentUrl
            currentUrl = URL(URL(currentUrl), next).toString()
          } else {
            return@withContext currentUrl
          }
        } catch (_: Exception) {
          return@withContext currentUrl
        } finally {
          conn?.disconnect()
        }
      }
      currentUrl
    }
}
