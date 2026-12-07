package com.example.util

import java.security.SecureRandom
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class ParsedExternalLocation(
  val lat: Double,
  val lng: Double,
  val label: String? = null
)

object ShareCodeCodec {
  private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
  private val random = SecureRandom()
  private val CODE_REGEX = Regex("^[A-Z0-9_\\-]{6,16}$")
  private val LINK_REGEX =
    Regex(
      "(?:rutaviva://track/|https?://(?:tucamino\\.sv|rutaviva\\.app)/track/)([A-Za-z0-9_\\-]{6,16})",
      RegexOption.IGNORE_CASE
    )
  private val GEO_LABEL_REGEX = Regex("\\(([^()]{1,60})\\)")
  private val COORDS_REGEX =
    Regex("(-?\\d{1,2}\\.\\d{3,})\\s*[,\\s]+\\s*(-?\\d{1,3}\\.\\d{3,})")
  private val SHORT_MAPS_URL_REGEX =
    Regex("https?://(?:maps\\.app\\.goo\\.gl|goo\\.gl/maps)/\\S+", RegexOption.IGNORE_CASE)

  fun generateCode(): String {
    val sb = StringBuilder("RV")
    repeat(6) {
      sb.append(ALPHABET[random.nextInt(ALPHABET.length)])
    }
    return sb.toString()
  }

  fun formatForDisplay(rawCode: String): String {
    val clean = normalizeCode(rawCode) ?: return rawCode.uppercase()
    return if (clean.length == 8 && clean.startsWith("RV")) {
      "RV-${clean.substring(2, 5)}-${clean.substring(5, 8)}"
    } else {
      clean
    }
  }

  fun buildExclusiveDeepLink(rawCode: String): String {
    val clean = normalizeCode(rawCode) ?: rawCode.trim().uppercase()
    return "rutaviva://track/$clean"
  }

  fun buildWhatsAppClickableLink(rawCode: String): String {
    val clean = normalizeCode(rawCode) ?: rawCode.trim().uppercase()
    return "https://tucamino.sv/track/$clean"
  }

  fun normalizeCode(input: String?): String? {
    if (input.isNullOrBlank()) return null
    val trimmed = input.trim()
    val linkMatch = LINK_REGEX.find(trimmed)
    val candidate = (linkMatch?.groupValues?.getOrNull(1) ?: trimmed)
      .uppercase()
      .replace("-", "")
      .replace(" ", "")
    return if (CODE_REGEX.matches(candidate)) candidate else null
  }

  fun extractShortMapsUrl(input: String?): String? {
    if (input.isNullOrBlank()) return null
    return SHORT_MAPS_URL_REGEX.find(input)?.value
  }

  fun parseSharedLocation(input: String?): ParsedExternalLocation? {
    if (input.isNullOrBlank()) return null
    val trimmed = input.trim()
    val decoded = runCatching { java.net.URLDecoder.decode(trimmed, "UTF-8") }.getOrDefault(trimmed)

    // Prefer explicit query/pin coordinates (q=, ll=, query=, destination=) over viewport (@lat,lng)
    val prioritizedPatterns =
      listOf(
        Regex("[?&](?:q|query|ll|destination)=(-?\\d{1,2}\\.\\d{3,})\\s*,\\s*(-?\\d{1,3}\\.\\d{3,})"),
        Regex("geo:(-?\\d{1,2}\\.\\d{3,})\\s*,\\s*(-?\\d{1,3}\\.\\d{3,})"),
        COORDS_REGEX
      )

    for (regex in prioritizedPatterns) {
      val match = regex.find(decoded) ?: continue
      val lat = match.groupValues[1].toDoubleOrNull() ?: continue
      val lng = match.groupValues[2].toDoubleOrNull() ?: continue
      if (lat in -90.0..90.0 && lng in -180.0..180.0 && (lat != 0.0 || lng != 0.0)) {
        val label = GEO_LABEL_REGEX.find(decoded)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        return ParsedExternalLocation(lat = lat, lng = lng, label = label)
      }
    }
    return null
  }

  fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val earthRadiusM = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a =
      sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLng / 2) * sin(dLng / 2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return earthRadiusM * c
  }

  fun formatDistance(meters: Double): String {
    return when {
      meters < 1000.0 -> "${meters.roundToInt()} m"
      meters < 10_000.0 -> String.format("%.2f km", meters / 1000.0)
      else -> String.format("%.1f km", meters / 1000.0)
    }
  }

  fun formatEta(distanceMeters: Double, speedMps: Double): String {
    val effectiveSpeedMps = if (speedMps > 0.8) speedMps else 1.4 // ~5 km/h walking baseline
    val minutes = ((distanceMeters / effectiveSpeedMps) / 60.0).roundToInt().coerceAtLeast(1)
    return if (minutes < 60) {
      "~$minutes min"
    } else {
      val hours = minutes / 60
      val remMin = minutes % 60
      "~${hours}h ${remMin}m"
    }
  }

  fun formatBytes(bytes: Long): String {
    return when {
      bytes < 1024L -> "$bytes B"
      bytes < 1024L * 1024L -> String.format("%.1f KB", bytes / 1024.0)
      else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
    }
  }

  fun formatRelativeTime(timestampMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
    if (timestampMs == null) return "Sincronizando..."
    val diffSec = ((nowMs - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
      diffSec < 5L -> "Hace un instante"
      diffSec < 60L -> "Hace ${diffSec}s"
      diffSec < 3600L -> "Hace ${diffSec / 60L} min"
      else -> "Hace ${diffSec / 3600L} h"
    }
  }
}
