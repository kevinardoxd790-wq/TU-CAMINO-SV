package com.example.data

import com.example.model.BeaconStatus
import com.example.model.EcoDataMode
import com.example.model.GpsReading
import com.example.model.LiveBeacon
import com.example.model.SavedBeaconLink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BeaconRepository(
  private val relay: LiveRelayClient,
  private val prefs: DataPreferences
) {
  fun observeDisplayName(): Flow<String> = prefs.displayNameFlow

  suspend fun saveDisplayName(name: String) {
    prefs.setDisplayName(name)
  }

  fun observeMyBeacons(): Flow<List<LiveBeacon>> =
    prefs.activeBroadcastFlow.map { active -> if (active != null) listOf(active) else emptyList() }

  fun observeBeaconByCode(rawCode: String): Flow<LiveBeacon?> =
    relay.observeBeaconByCode(rawCode)

  fun observeSavedLinks(): Flow<List<SavedBeaconLink>> = prefs.savedLinksFlow

  suspend fun createLiveBeacon(
    shareCode: String,
    hostAlias: String,
    reading: GpsReading,
    ecoMode: EcoDataMode
  ): Result<Long> =
    relay.createLiveBeacon(
      shareCode = shareCode,
      hostAlias = hostAlias,
      reading = reading,
      ecoMode = ecoMode
    )

  suspend fun publishPositionDelta(
    shareCode: String,
    reading: GpsReading,
    seq: Long
  ): Result<Long> =
    relay.publishPositionDelta(
      shareCode = shareCode,
      reading = reading,
      seq = seq
    )

  suspend fun updateBeaconState(
    shareCode: String,
    status: BeaconStatus,
    ecoMode: EcoDataMode,
    hostAlias: String,
    seq: Long = 2L
  ): Result<Long> =
    relay.updateBeaconState(
      shareCode = shareCode,
      status = status,
      ecoMode = ecoMode,
      hostAlias = hostAlias,
      seq = seq
    )

  suspend fun saveFollowedLink(
    shareCode: String,
    label: String,
    lat: Double,
    lng: Double
  ): Result<Unit> {
    prefs.upsertSavedLink(
      SavedBeaconLink(
        shareCode = shareCode,
        label = label.trim().take(40).ifBlank { "Ubicación compartida" },
        lastLat = lat.coerceIn(-90.0, 90.0),
        lastLng = lng.coerceIn(-180.0, 180.0),
        updatedAtMs = System.currentTimeMillis()
      )
    )
    return Result.success(Unit)
  }

  suspend fun deleteSavedLink(shareCode: String): Result<Unit> {
    prefs.deleteSavedLink(shareCode)
    return Result.success(Unit)
  }
}
