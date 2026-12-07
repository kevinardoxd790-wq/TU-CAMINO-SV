package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import com.example.model.EcoDataMode
import com.example.model.GpsReading
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine

class LocationEngine(context: Context) {
  private val client: FusedLocationProviderClient =
    LocationServices.getFusedLocationProviderClient(context.applicationContext)

  @SuppressLint("MissingPermission")
  suspend fun getLastKnownOrCurrent(): GpsReading? =
    suspendCancellableCoroutine { cont ->
      client.lastLocation
        .addOnSuccessListener { loc ->
          if (cont.isActive) cont.resume(loc?.toGpsReading())
        }
        .addOnFailureListener {
          if (cont.isActive) cont.resume(null)
        }
    }

  @SuppressLint("MissingPermission")
  fun observeLocation(ecoMode: EcoDataMode): Flow<GpsReading> = callbackFlow {
    val priority =
      when (ecoMode) {
        EcoDataMode.EXTREME -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
        EcoDataMode.BALANCED -> Priority.PRIORITY_HIGH_ACCURACY
        EcoDataMode.LIVE -> Priority.PRIORITY_HIGH_ACCURACY
      }

    val request =
      LocationRequest.Builder(priority, ecoMode.minIntervalMs)
        .setMinUpdateIntervalMillis(ecoMode.fastestIntervalMs)
        .setMinUpdateDistanceMeters(ecoMode.minDisplacementMeters * 0.5f)
        .build()

    val callback =
      object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
          val loc = result.lastLocation ?: return
          trySend(loc.toGpsReading())
        }
      }

    client.requestLocationUpdates(request, callback, Looper.getMainLooper())
    awaitClose { client.removeLocationUpdates(callback) }
  }

  private fun Location.toGpsReading(): GpsReading {
    return GpsReading(
      lat = latitude,
      lng = longitude,
      accuracyM = if (hasAccuracy()) accuracy.toDouble() else 15.0,
      speedMps = if (hasSpeed()) speed.toDouble() else 0.0,
      bearingDeg = if (hasBearing()) bearing.toDouble() else 0.0,
      timestampMs = if (time > 0L) time else System.currentTimeMillis()
    )
  }
}
