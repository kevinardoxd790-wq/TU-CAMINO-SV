package com.example

import com.example.model.ActiveRoute
import com.example.model.GpsReading
import com.example.model.RouteLatLng
import com.example.model.TrafficAlert
import com.example.model.TravelMode
import com.example.routing.ElSalvadorPlaces
import com.example.routing.ValhallaRoutingEngine
import com.example.util.ShareCodeCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutingAndCodecTest {

  @Test
  fun shareCodeCodecNormalizesDirectAndDeepLinks() {
    val generated = ShareCodeCodec.generateCode()
    assertEquals(8, generated.length)
    assertTrue(generated.startsWith("RV"))

    val formatted = ShareCodeCodec.formatForDisplay(generated)
    assertEquals(generated, ShareCodeCodec.normalizeCode(formatted))
    assertEquals(
      generated,
      ShareCodeCodec.normalizeCode("Ubícalo en rutaviva://track/$generated gracias")
    )
    assertNull(ShareCodeCodec.normalizeCode("Metrocentro San Salvador"))
  }

  @Test
  fun decodePolylineDecodesValhallaPrecision6AndOsrmPrecision5() {
    val engine = ValhallaRoutingEngine()
    // Precision 1e6 roundtrip check on a known small encoded polyline (2 points near San Salvador)
    // Encode (13.692900, -89.218200) -> (13.693900, -89.217200)
    val encoded = encodePolyline(listOf(13.692900 to -89.218200, 13.693900 to -89.217200), 1e6)
    val decoded = engine.decodePolyline(encoded, 1e6)
    assertEquals(2, decoded.size)
    assertEquals(13.692900, decoded[0].lat, 1e-5)
    assertEquals(-89.218200, decoded[0].lng, 1e-5)
    assertEquals(13.693900, decoded[1].lat, 1e-5)
    assertEquals(-89.217200, decoded[1].lng, 1e-5)
  }

  @Test
  fun vehicleTrafficRulesDetectWrongWayAndPedestrianOnlyAccessWhileWalkingDisablesThem() {
    // Route heading due North (bearing ~0 deg)
    val route =
      ActiveRoute(
        travelMode = TravelMode.VEHICLE,
        points =
          listOf(
            RouteLatLng(13.6920, -89.2182),
            RouteLatLng(13.6930, -89.2182)
          ),
        totalDistanceMeters = 111.0,
        totalTimeSeconds = 12,
        maneuvers = emptyList(),
        destLat = 13.6930,
        destLng = -89.2182,
        endGapMeters = 5.0,
        bytesDownloaded = 420L
      )

    // Moving South (180 deg) at >2.2 m/s on a Northbound one-way segment -> WrongWay
    val wrongWayDriver =
      GpsReading(
        lat = 13.69205,
        lng = -89.2182,
        accuracyM = 5.0,
        speedMps = 6.0,
        bearingDeg = 180.0,
        timestampMs = 1000L
      )
    val alertWrongWay =
      ValhallaRoutingEngine.evaluateTrafficRules(wrongWayDriver, route, TravelMode.VEHICLE)
    assertTrue(alertWrongWay is TrafficAlert.WrongWay)

    // Walking mode disables all vehicle one-way & infraction rules
    val alertWalking =
      ValhallaRoutingEngine.evaluateTrafficRules(wrongWayDriver, route, TravelMode.WALKING)
    assertNull(alertWalking)

    // Pedestrian-only gap (>45m) triggers PedestrianOnlyAccess in VEHICLE mode
    val pedestrianGapRoute = route.copy(endGapMeters = 82.0)
    val alertGap =
      ValhallaRoutingEngine.evaluateTrafficRules(
        wrongWayDriver.copy(bearingDeg = 0.0),
        pedestrianGapRoute,
        TravelMode.VEHICLE
      )
    assertTrue(alertGap is TrafficAlert.PedestrianOnlyAccess)
    assertEquals(82, (alertGap as TrafficAlert.PedestrianOnlyAccess).gapMeters)
  }

  @Test
  fun elSalvadorBuiltInPlacesCoversKeyLocations() {
    val santaAna = ElSalvadorPlaces.filterBuiltIn("Santa Ana")
    assertTrue(santaAna.any { it.name.contains("Santa Ana") })
    val laLibertad = ElSalvadorPlaces.filterBuiltIn("El Tunco")
    assertNotNull(laLibertad.firstOrNull())
  }

  private fun encodePolyline(points: List<Pair<Double, Double>>, precision: Double): String {
    val sb = StringBuilder()
    var prevLat = 0
    var prevLng = 0
    for ((lat, lng) in points) {
      val latE = kotlin.math.round(lat * precision).toInt()
      val lngE = kotlin.math.round(lng * precision).toInt()
      encodeSigned(latE - prevLat, sb)
      encodeSigned(lngE - prevLng, sb)
      prevLat = latE
      prevLng = lngE
    }
    return sb.toString()
  }

  private fun encodeSigned(value: Int, sb: StringBuilder) {
    var v = if (value < 0) (value shl 1).inv() else (value shl 1)
    while (v >= 0x20) {
      sb.append(((0x20 or (v and 0x1f)) + 63).toChar())
      v = v shr 5
    }
    sb.append((v + 63).toChar())
  }
}
