package com.example.model

enum class BeaconStatus(val labelEs: String) {
  LIVE("En vivo"),
  PAUSED("En pausa"),
  ENDED("Finalizado")
}

enum class EcoDataMode(
  val minDisplacementMeters: Float,
  val minIntervalMs: Long,
  val fastestIntervalMs: Long,
  val labelEs: String,
  val descriptionEs: String,
  val estConsumptionEs: String
) {
  EXTREME(
    minDisplacementMeters = 35f,
    minIntervalMs = 20_000L,
    fastestIntervalMs = 10_000L,
    labelEs = "Ahorro Extremo",
    descriptionEs = "Solo sincroniza si te mueves >35 m",
    estConsumptionEs = "~4–15 KB/h"
  ),
  BALANCED(
    minDisplacementMeters = 15f,
    minIntervalMs = 8_000L,
    fastestIntervalMs = 4_000L,
    labelEs = "Equilibrado",
    descriptionEs = "Actualiza cada 15 m o cada 8 s",
    estConsumptionEs = "~15–40 KB/h"
  ),
  LIVE(
    minDisplacementMeters = 5f,
    minIntervalMs = 5_000L,
    fastestIntervalMs = 3_000L,
    labelEs = "Tiempo Real",
    descriptionEs = "Seguimiento continuo cada 5 m",
    estConsumptionEs = "~45–95 KB/h"
  )
}

enum class TravelMode(val labelEs: String, val valhallaCosting: String) {
  VEHICLE("En Auto", "auto"),
  WALKING("A pie", "pedestrian")
}

data class RouteLatLng(val lat: Double, val lng: Double)

data class RouteManeuver(
  val instruction: String,
  val lengthMeters: Double,
  val timeSeconds: Int,
  val streetName: String? = null
)

data class ActiveRoute(
  val travelMode: TravelMode,
  val points: List<RouteLatLng>,
  val totalDistanceMeters: Double,
  val totalTimeSeconds: Int,
  val maneuvers: List<RouteManeuver>,
  val destLat: Double,
  val destLng: Double,
  val endGapMeters: Double,
  val bytesDownloaded: Long
)

sealed interface TrafficAlert {
  data class WrongWay(val streetName: String?) : TrafficAlert
  data class PedestrianOnlyAccess(val gapMeters: Int) : TrafficAlert
}

data class ElSalvadorPlace(
  val name: String,
  val department: String,
  val lat: Double,
  val lng: Double
)

data class LiveBeacon(
  val shareCode: String = "",
  val ownerId: String = "",
  val hostAlias: String = "Mi ubicación",
  val lat: Double = 0.0,
  val lng: Double = 0.0,
  val accuracyM: Double = 0.0,
  val speedMps: Double = 0.0,
  val bearingDeg: Double = 0.0,
  val status: String = BeaconStatus.LIVE.name,
  val ecoMode: String = EcoDataMode.EXTREME.name,
  val seq: Long = 1L,
  val createdAtMs: Long = 0L,
  val updatedAtMs: Long = 0L
) {
  fun statusEnum(): BeaconStatus =
    enumValues<BeaconStatus>().firstOrNull { it.name == status } ?: BeaconStatus.LIVE

  fun ecoModeEnum(): EcoDataMode =
    enumValues<EcoDataMode>().firstOrNull { it.name == ecoMode } ?: EcoDataMode.EXTREME
}

data class SavedBeaconLink(
  val shareCode: String = "",
  val label: String = "",
  val lastLat: Double = 0.0,
  val lastLng: Double = 0.0,
  val updatedAtMs: Long = 0L
)

data class GpsReading(
  val lat: Double,
  val lng: Double,
  val accuracyM: Double,
  val speedMps: Double,
  val bearingDeg: Double,
  val timestampMs: Long
)

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}
