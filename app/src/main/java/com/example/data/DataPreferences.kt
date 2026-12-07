package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BeaconStatus
import com.example.model.EcoDataMode
import com.example.model.LiveBeacon
import com.example.model.SavedBeaconLink
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.rutaVivaDataStore by preferencesDataStore(name = "tucaminosv_prefs")

data class OptimizationSettings(
  val ecoMode: EcoDataMode = EcoDataMode.EXTREME,
  val offlineMapCacheOnly: Boolean = false
)

class DataPreferences(private val context: Context) {
  private val ecoModeKey = stringPreferencesKey("eco_mode")
  private val cacheOnlyKey = booleanPreferencesKey("offline_map_cache_only")
  private val displayNameKey = stringPreferencesKey("user_display_name")
  private val savedLinksJsonKey = stringPreferencesKey("saved_links_json")
  private val deviceAnonIdKey = stringPreferencesKey("device_anon_id")
  private val activeBroadcastJsonKey = stringPreferencesKey("active_broadcast_json")

  val settingsFlow: Flow<OptimizationSettings> =
    context.rutaVivaDataStore.data.map { prefs ->
      val modeName = prefs[ecoModeKey] ?: EcoDataMode.EXTREME.name
      val mode =
        enumValues<EcoDataMode>().firstOrNull { it.name == modeName } ?: EcoDataMode.EXTREME
      val cacheOnly = prefs[cacheOnlyKey] ?: false
      OptimizationSettings(ecoMode = mode, offlineMapCacheOnly = cacheOnly)
    }

  val displayNameFlow: Flow<String> =
    context.rutaVivaDataStore.data.map { prefs -> prefs[displayNameKey] ?: "Mi ubicación" }

  val savedLinksFlow: Flow<List<SavedBeaconLink>> =
    context.rutaVivaDataStore.data.map { prefs ->
      parseSavedLinks(prefs[savedLinksJsonKey])
    }

  val activeBroadcastFlow: Flow<LiveBeacon?> =
    context.rutaVivaDataStore.data.map { prefs ->
      parseSingleBeacon(prefs[activeBroadcastJsonKey])
    }

  suspend fun getDisplayName(): String = displayNameFlow.first()

  suspend fun setDisplayName(name: String) {
    val safe = name.trim().take(40).ifBlank { "Mi ubicación" }
    context.rutaVivaDataStore.edit { prefs -> prefs[displayNameKey] = safe }
  }

  suspend fun setEcoMode(mode: EcoDataMode) {
    context.rutaVivaDataStore.edit { prefs -> prefs[ecoModeKey] = mode.name }
  }

  suspend fun setOfflineMapCacheOnly(enabled: Boolean) {
    context.rutaVivaDataStore.edit { prefs -> prefs[cacheOnlyKey] = enabled }
  }

  suspend fun getOrCreateDeviceId(): String {
    val existing = context.rutaVivaDataStore.data.first()[deviceAnonIdKey]
    if (!existing.isNullOrBlank()) return existing
    val created = "sv-" + UUID.randomUUID().toString().replace("-", "").take(12)
    context.rutaVivaDataStore.edit { prefs -> prefs[deviceAnonIdKey] = created }
    return created
  }

  suspend fun getActiveBroadcast(): LiveBeacon? = activeBroadcastFlow.first()

  suspend fun saveActiveBroadcast(beacon: LiveBeacon?) {
    context.rutaVivaDataStore.edit { prefs ->
      if (beacon == null || beacon.statusEnum() == BeaconStatus.ENDED) {
        prefs.remove(activeBroadcastJsonKey)
      } else {
        prefs[activeBroadcastJsonKey] = encodeSingleBeacon(beacon)
      }
    }
  }

  suspend fun upsertSavedLink(link: SavedBeaconLink) {
    context.rutaVivaDataStore.edit { prefs ->
      val current = parseSavedLinks(prefs[savedLinksJsonKey]).toMutableList()
      current.removeAll { it.shareCode == link.shareCode }
      current.add(0, link)
      val trimmed = current.take(20)
      prefs[savedLinksJsonKey] = encodeSavedLinks(trimmed)
    }
  }

  suspend fun deleteSavedLink(shareCode: String) {
    context.rutaVivaDataStore.edit { prefs ->
      val current = parseSavedLinks(prefs[savedLinksJsonKey]).toMutableList()
      current.removeAll { it.shareCode == shareCode }
      prefs[savedLinksJsonKey] = encodeSavedLinks(current)
    }
  }

  private fun parseSingleBeacon(raw: String?): LiveBeacon? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
      val obj = JSONObject(raw)
      val code = obj.optString("shareCode")
      if (code.isBlank()) return@runCatching null
      LiveBeacon(
        shareCode = code,
        ownerId = obj.optString("ownerId", ""),
        hostAlias = obj.optString("hostAlias", "Mi ubicación"),
        lat = obj.optDouble("lat", 0.0),
        lng = obj.optDouble("lng", 0.0),
        accuracyM = obj.optDouble("accuracyM", 0.0),
        speedMps = obj.optDouble("speedMps", 0.0),
        bearingDeg = obj.optDouble("bearingDeg", 0.0),
        status = obj.optString("status", BeaconStatus.LIVE.name),
        ecoMode = obj.optString("ecoMode", EcoDataMode.EXTREME.name),
        seq = obj.optLong("seq", 1L),
        createdAtMs = obj.optLong("createdAtMs", 0L),
        updatedAtMs = obj.optLong("updatedAtMs", 0L)
      )
    }.getOrNull()
  }

  private fun encodeSingleBeacon(b: LiveBeacon): String {
    return JSONObject()
      .apply {
        put("shareCode", b.shareCode)
        put("ownerId", b.ownerId)
        put("hostAlias", b.hostAlias)
        put("lat", b.lat)
        put("lng", b.lng)
        put("accuracyM", b.accuracyM)
        put("speedMps", b.speedMps)
        put("bearingDeg", b.bearingDeg)
        put("status", b.status)
        put("ecoMode", b.ecoMode)
        put("seq", b.seq)
        put("createdAtMs", b.createdAtMs)
        put("updatedAtMs", b.updatedAtMs)
      }
      .toString()
  }

  private fun parseSavedLinks(raw: String?): List<SavedBeaconLink> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          val code = obj.optString("shareCode")
          if (code.isNotBlank()) {
            add(
              SavedBeaconLink(
                shareCode = code,
                label = obj.optString("label", "Ubicación compartida"),
                lastLat = obj.optDouble("lastLat", 0.0),
                lastLng = obj.optDouble("lastLng", 0.0),
                updatedAtMs = obj.optLong("updatedAtMs", 0L)
              )
            )
          }
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun encodeSavedLinks(links: List<SavedBeaconLink>): String {
    val arr = JSONArray()
    for (link in links) {
      arr.put(
        JSONObject().apply {
          put("shareCode", link.shareCode)
          put("label", link.label)
          put("lastLat", link.lastLat)
          put("lastLng", link.lastLng)
          put("updatedAtMs", link.updatedAtMs)
        }
      )
    }
    return arr.toString()
  }
}
