package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BeaconRepository
import com.example.data.DataPreferences
import com.example.data.OptimizationSettings
import com.example.location.LocationEngine
import com.example.model.ActiveRoute
import com.example.model.BeaconStatus
import com.example.model.EcoDataMode
import com.example.model.ElSalvadorPlace
import com.example.model.GpsReading
import com.example.model.LiveBeacon
import com.example.model.SavedBeaconLink
import com.example.model.TrafficAlert
import com.example.model.TravelMode
import com.example.model.UiState
import com.example.routing.ElSalvadorPlaces
import com.example.routing.ValhallaRoutingEngine
import com.example.util.ShareCodeCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TelemetryStats(
  val bytesSent: Long = 0L,
  val bytesReceived: Long = 0L,
  val updatesPublished: Int = 0,
  val skippedStationaryUpdates: Int = 0
) {
  val totalBytes: Long
    get() = bytesSent + bytesReceived
}

data class BroadcastUiState(
  val activeCode: String? = null,
  val hostAlias: String = "Mi ubicación",
  val status: BeaconStatus = BeaconStatus.ENDED,
  val isStarting: Boolean = false,
  val lastReading: GpsReading? = null,
  val errorMessage: String? = null
)

data class TrackingUiState(
  val activeCode: String? = null,
  val beaconState: UiState<LiveBeacon?> = UiState.Success(null),
  val showUpdatedBanner: Boolean = false,
  val lastUpdatedAtMs: Long? = null,
  val inputError: String? = null
)

data class RoutingUiState(
  val travelMode: TravelMode = TravelMode.VEHICLE,
  val activeRoute: ActiveRoute? = null,
  val isCalculating: Boolean = false,
  val routeError: String? = null,
  val trafficAlert: TrafficAlert? = null,
  val selectedPlace: ElSalvadorPlace? = null,
  val placeSuggestions: List<ElSalvadorPlace> = emptyList(),
  val isSearchingPlaces: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class RutaVivaViewModel(
  private val repository: BeaconRepository,
  private val locationEngine: LocationEngine,
  private val dataPreferences: DataPreferences,
  private val routingEngine: ValhallaRoutingEngine = ValhallaRoutingEngine()
) : ViewModel() {

  private val _hasLocationPermission = MutableStateFlow(false)
  val hasLocationPermission: StateFlow<Boolean> = _hasLocationPermission.asStateFlow()

  private val _myLocation = MutableStateFlow<GpsReading?>(null)
  val myLocation: StateFlow<GpsReading?> = _myLocation.asStateFlow()

  private val _telemetry = MutableStateFlow(TelemetryStats())
  val telemetry: StateFlow<TelemetryStats> = _telemetry.asStateFlow()

  private val _broadcast = MutableStateFlow(BroadcastUiState())
  val broadcast: StateFlow<BroadcastUiState> = _broadcast.asStateFlow()

  private val trackedCodeFlow = MutableStateFlow<String?>(null)
  private val _showUpdatedBanner = MutableStateFlow(false)
  private val _lastTrackedSeq = MutableStateFlow(0L)
  private val _lastUpdatedAtMs = MutableStateFlow<Long?>(null)
  private val _trackingInputError = MutableStateFlow<String?>(null)

  private val _travelMode = MutableStateFlow(TravelMode.VEHICLE)
  private val _activeRoute = MutableStateFlow<ActiveRoute?>(null)
  private val _isCalculatingRoute = MutableStateFlow(false)
  private val _routeError = MutableStateFlow<String?>(null)
  private val _trafficAlert = MutableStateFlow<TrafficAlert?>(null)
  private val _selectedPlace = MutableStateFlow<ElSalvadorPlace?>(null)
  private val _placeSuggestions = MutableStateFlow<List<ElSalvadorPlace>>(emptyList())
  private val _isSearchingPlaces = MutableStateFlow(false)

  val optimizationSettings: StateFlow<OptimizationSettings> =
    dataPreferences.settingsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = OptimizationSettings()
    )

  val myBeaconsState: StateFlow<UiState<List<LiveBeacon>>> =
    repository
      .observeMyBeacons()
      .map<List<LiveBeacon>, UiState<List<LiveBeacon>>> { UiState.Success(it) }
      .catchErrorToUiState("Error al cargar tus códigos")
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
      )

  val savedLinksState: StateFlow<UiState<List<SavedBeaconLink>>> =
    repository
      .observeSavedLinks()
      .map<List<SavedBeaconLink>, UiState<List<SavedBeaconLink>>> { UiState.Success(it) }
      .catchErrorToUiState("Error al cargar historial")
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
      )

  private val trackedBeaconFlow: StateFlow<UiState<LiveBeacon?>> =
    trackedCodeFlow
      .flatMapLatest { code ->
        if (code == null) {
          flowOf(UiState.Success(null))
        } else {
          repository
            .observeBeaconByCode(code)
            .map<LiveBeacon?, UiState<LiveBeacon?>> { beacon ->
              if (beacon != null) {
                _telemetry.update { it.copy(bytesReceived = it.bytesReceived + 112L) }
                val prevSeq = _lastTrackedSeq.value
                if (prevSeq > 0L && beacon.seq > prevSeq) {
                  _showUpdatedBanner.value = true
                }
                _lastTrackedSeq.value = beacon.seq
                _lastUpdatedAtMs.value =
                  beacon.updatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                viewModelScope.launch {
                  repository.saveFollowedLink(
                    shareCode = beacon.shareCode,
                    label = beacon.hostAlias,
                    lat = beacon.lat,
                    lng = beacon.lng
                  )
                }
              }
              UiState.Success(beacon)
            }
            .catchErrorToUiState("No se pudo seguir la ubicación")
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Success(null)
      )

  val trackingState: StateFlow<TrackingUiState> =
    combine(
      trackedCodeFlow,
      trackedBeaconFlow,
      _showUpdatedBanner,
      _lastUpdatedAtMs,
      _trackingInputError
    ) { code, beaconState, banner, updatedAt, inputErr ->
      TrackingUiState(
        activeCode = code,
        beaconState = beaconState,
        showUpdatedBanner = banner,
        lastUpdatedAtMs = updatedAt,
        inputError = inputErr
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = TrackingUiState()
    )

  private val routingCoreState =
    combine(
      _travelMode,
      _activeRoute,
      _isCalculatingRoute,
      _routeError,
      _trafficAlert
    ) { mode, route, calculating, err, alert ->
      RoutingUiState(
        travelMode = mode,
        activeRoute = route,
        isCalculating = calculating,
        routeError = err,
        trafficAlert = alert
      )
    }

  val routingState: StateFlow<RoutingUiState> =
    combine(
      routingCoreState,
      _selectedPlace,
      _placeSuggestions,
      _isSearchingPlaces
    ) { core, place, suggestions, searching ->
      core.copy(
        selectedPlace = place,
        placeSuggestions = suggestions,
        isSearchingPlaces = searching
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = RoutingUiState()
    )

  private var localGpsJob: Job? = null
  private var broadcastJob: Job? = null
  private var routeJob: Job? = null
  private var placeSearchJob: Job? = null
  private var lastPublishedReading: GpsReading? = null
  private var currentSeq = 1L
  private val routeCache = HashMap<String, ActiveRoute>()

  init {
    viewModelScope.launch {
      val savedName = repository.observeDisplayName().first()
      _broadcast.update { it.copy(hostAlias = savedName) }
    }

    viewModelScope.launch {
      myBeaconsState.collectLatest { state ->
        if (state is UiState.Success && _broadcast.value.activeCode == null) {
          val live = state.data.firstOrNull { it.statusEnum() == BeaconStatus.LIVE }
          if (live != null) {
            currentSeq = live.seq.coerceAtLeast(1L)
            lastPublishedReading =
              GpsReading(
                lat = live.lat,
                lng = live.lng,
                accuracyM = live.accuracyM,
                speedMps = live.speedMps,
                bearingDeg = live.bearingDeg,
                timestampMs = live.updatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
              )
            _broadcast.update {
              it.copy(
                activeCode = live.shareCode,
                hostAlias = live.hostAlias,
                status = live.statusEnum(),
                lastReading = lastPublishedReading
              )
            }
            if (_hasLocationPermission.value) {
              startBroadcastLoop(live.shareCode)
            }
          }
        }
      }
    }

    // Observe destination + user GPS + travel mode to compute ultra-low-data street routes & traffic rules
    viewModelScope.launch {
      combine(_myLocation, trackedBeaconFlow, _selectedPlace, _travelMode) {
        myLoc,
        beaconState,
        place,
        mode ->
        val beacon = (beaconState as? UiState.Success)?.data
        val destLatLng =
          when {
            beacon != null && (beacon.lat != 0.0 || beacon.lng != 0.0) ->
              beacon.lat to beacon.lng
            place != null -> place.lat to place.lng
            else -> null
          }
        Triple(myLoc, destLatLng, mode)
      }.collectLatest { (myLoc, dest, mode) ->
        if (dest == null) {
          _activeRoute.value = null
          _trafficAlert.value = null
          _routeError.value = null
          return@collectLatest
        }

        val originLat = myLoc?.lat ?: ElSalvadorPlaces.DEFAULT_LAT
        val originLng = myLoc?.lng ?: ElSalvadorPlaces.DEFAULT_LNG
        val currentRoute = _activeRoute.value

        val needsRecalc =
          when {
            currentRoute == null -> true
            currentRoute.travelMode != mode -> true
            ShareCodeCodec.distanceMeters(
              currentRoute.destLat,
              currentRoute.destLng,
              dest.first,
              dest.second
            ) > 45.0 -> true
            myLoc != null &&
              ValhallaRoutingEngine.minDistanceToRouteMeters(
                myLoc.lat,
                myLoc.lng,
                currentRoute
              ) > 55.0 -> true
            else -> false
          }

        if (needsRecalc) {
          recalculateRoute(originLat, originLng, dest.first, dest.second, mode)
        } else {
          _trafficAlert.value =
            ValhallaRoutingEngine.evaluateTrafficRules(myLoc, currentRoute, mode)
        }
      }
    }
  }

  private fun recalculateRoute(
    fromLat: Double,
    fromLng: Double,
    toLat: Double,
    toLng: Double,
    mode: TravelMode
  ) {
    val cacheKey =
      "${mode.name}|${(fromLat * 4000).toInt()},${(fromLng * 4000).toInt()}->${(toLat * 4000).toInt()},${(toLng * 4000).toInt()}"
    val cached = routeCache[cacheKey]
    if (cached != null) {
      _routeError.value = null
      _activeRoute.value = cached.copy(bytesDownloaded = 0L)
      _trafficAlert.value =
        ValhallaRoutingEngine.evaluateTrafficRules(_myLocation.value, cached, mode)
      return
    }

    routeJob?.cancel()
    routeJob =
      viewModelScope.launch {
        _isCalculatingRoute.value = true
        _routeError.value = null
        val result = routingEngine.calculateRoute(fromLat, fromLng, toLat, toLng, mode)
        result
          .onSuccess { route ->
            if (routeCache.size >= 20) routeCache.clear()
            routeCache[cacheKey] = route
            _activeRoute.value = route
            _isCalculatingRoute.value = false
            _telemetry.update { it.copy(bytesReceived = it.bytesReceived + route.bytesDownloaded) }
            _trafficAlert.value =
              ValhallaRoutingEngine.evaluateTrafficRules(_myLocation.value, route, mode)
          }
          .onFailure { err ->
            _isCalculatingRoute.value = false
            _activeRoute.value = null
            if (mode == TravelMode.VEHICLE) {
              _trafficAlert.value = TrafficAlert.PedestrianOnlyAccess(gapMeters = 100)
              _routeError.value =
                "Sin acceso vehicular directo (sentido contrario, giro prohibido o vía peatonal). Cambia a A pie."
            } else {
              _trafficAlert.value = null
              _routeError.value = err.localizedMessage ?: "No se pudo calcular la ruta"
            }
          }
      }
  }

  fun setTravelMode(mode: TravelMode) {
    _travelMode.value = mode
    if (mode == TravelMode.WALKING) {
      _trafficAlert.value = null
      _routeError.value = null
    }
  }

  fun onSearchQueryChanged(query: String) {
    val clean = query.trim()
    if (clean.isEmpty()) {
      _placeSuggestions.value = emptyList()
      return
    }
    if (ShareCodeCodec.normalizeCode(clean) != null) {
      _placeSuggestions.value = emptyList()
      return
    }
    _placeSuggestions.value = ElSalvadorPlaces.filterBuiltIn(clean)
  }

  fun showAllElSalvadorPlaces() {
    _placeSuggestions.value = ElSalvadorPlaces.builtInPlaces
  }

  fun dismissPlaceSuggestions() {
    _placeSuggestions.value = emptyList()
  }

  fun selectElSalvadorPlace(place: ElSalvadorPlace) {
    trackedCodeFlow.value = null
    _trackingInputError.value = null
    _placeSuggestions.value = emptyList()
    _selectedPlace.value = place
  }

  fun selectMapCoordinates(lat: Double, lng: Double) {
    selectElSalvadorPlace(
      ElSalvadorPlace(
        name = "Punto en El Salvador",
        department = String.format("%.4f, %.4f", lat, lng),
        lat = lat,
        lng = lng
      )
    )
  }

  fun clearSelectedPlace() {
    _selectedPlace.value = null
    _activeRoute.value = null
    _trafficAlert.value = null
  }

  fun onLocationPermissionChanged(granted: Boolean) {
    val wasGranted = _hasLocationPermission.value
    _hasLocationPermission.value = granted
    if (granted && !wasGranted) {
      startLocalGpsObserver()
      val activeCode = _broadcast.value.activeCode
      if (activeCode != null && _broadcast.value.status == BeaconStatus.LIVE) {
        startBroadcastLoop(activeCode)
      }
    } else if (!granted) {
      localGpsJob?.cancel()
      broadcastJob?.cancel()
    }
  }

  private fun startLocalGpsObserver() {
    localGpsJob?.cancel()
    localGpsJob =
      viewModelScope.launch {
        val lastKnown = locationEngine.getLastKnownOrCurrent()
        if (lastKnown != null && _myLocation.value == null) {
          _myLocation.value = lastKnown
        }
        optimizationSettings
          .map { it.ecoMode }
          .flatMapLatest { mode -> locationEngine.observeLocation(mode) }
          .collectLatest { reading -> _myLocation.value = reading }
      }
  }

  fun setEcoMode(mode: EcoDataMode) {
    viewModelScope.launch {
      dataPreferences.setEcoMode(mode)
      val code = _broadcast.value.activeCode
      val status = _broadcast.value.status
      if (code != null && status != BeaconStatus.ENDED) {
        val nextSeq = currentSeq + 1L
        val res =
          repository.updateBeaconState(
            shareCode = code,
            status = status,
            ecoMode = mode,
            hostAlias = _broadcast.value.hostAlias,
            seq = nextSeq
          )
        res.onSuccess { bytes ->
          currentSeq = nextSeq
          _telemetry.update { it.copy(bytesSent = it.bytesSent + bytes) }
        }
      }
    }
  }

  fun setOfflineMapCacheOnly(enabled: Boolean) {
    viewModelScope.launch { dataPreferences.setOfflineMapCacheOnly(enabled) }
  }

  fun updateHostAlias(alias: String) {
    val trimmed = alias.take(40)
    _broadcast.update { it.copy(hostAlias = trimmed) }
    viewModelScope.launch { repository.saveDisplayName(trimmed) }
  }

  fun startSharingLocation() {
    if (!_hasLocationPermission.value) {
      _broadcast.update {
        it.copy(errorMessage = "Activa el permiso de ubicación para compartir en tiempo real.")
      }
      return
    }
    viewModelScope.launch {
      _broadcast.update { it.copy(isStarting = true, errorMessage = null) }
      val initialReading = _myLocation.value ?: locationEngine.getLastKnownOrCurrent()
      if (initialReading == null) {
        _broadcast.update {
          it.copy(
            isStarting = false,
            errorMessage =
              "Esperando señal GPS satelital... Muévete un poco o espera unos segundos."
          )
        }
        return@launch
      }

      val newCode = ShareCodeCodec.generateCode()
      val mode = optimizationSettings.value.ecoMode
      val alias = _broadcast.value.hostAlias.trim().take(40).ifBlank { "Mi ubicación" }
      repository.saveDisplayName(alias)
      val result =
        repository.createLiveBeacon(
          shareCode = newCode,
          hostAlias = alias,
          reading = initialReading,
          ecoMode = mode
        )
      result
        .onSuccess { bytes ->
          currentSeq = 1L
          lastPublishedReading = initialReading
          _telemetry.update {
            it.copy(bytesSent = it.bytesSent + bytes, updatesPublished = it.updatesPublished + 1)
          }
          _broadcast.update {
            it.copy(
              activeCode = newCode,
              hostAlias = alias,
              status = BeaconStatus.LIVE,
              isStarting = false,
              lastReading = initialReading,
              errorMessage = null
            )
          }
          startBroadcastLoop(newCode)
        }
        .onFailure { err ->
          _broadcast.update {
            it.copy(
              isStarting = false,
              errorMessage = err.localizedMessage ?: "No se pudo iniciar la transmisión"
            )
          }
        }
    }
  }

  private fun startBroadcastLoop(shareCode: String) {
    broadcastJob?.cancel()
    broadcastJob =
      viewModelScope.launch {
        combine(_myLocation, optimizationSettings) { reading, settings -> reading to settings }
          .collectLatest { (reading, settings) ->
            if (reading == null || _broadcast.value.status != BeaconStatus.LIVE) return@collectLatest
            if (_broadcast.value.activeCode != shareCode) return@collectLatest

            val prev = lastPublishedReading
            val shouldPublish =
              if (prev == null) {
                true
              } else {
                val movedMeters =
                  ShareCodeCodec.distanceMeters(prev.lat, prev.lng, reading.lat, reading.lng)
                val timeElapsed = reading.timestampMs - prev.timestampMs
                movedMeters >= settings.ecoMode.minDisplacementMeters ||
                  (movedMeters >= 5.0 && timeElapsed >= settings.ecoMode.minIntervalMs * 3L)
              }

            if (shouldPublish) {
              val nextSeq = currentSeq + 1L
              val res =
                repository.publishPositionDelta(
                  shareCode = shareCode,
                  reading = reading,
                  seq = nextSeq
                )
              res.onSuccess { bytes ->
                currentSeq = nextSeq
                lastPublishedReading = reading
                _broadcast.update { it.copy(lastReading = reading) }
                _telemetry.update {
                  it.copy(
                    bytesSent = it.bytesSent + bytes,
                    updatesPublished = it.updatesPublished + 1
                  )
                }
              }
            } else {
              _telemetry.update {
                it.copy(skippedStationaryUpdates = it.skippedStationaryUpdates + 1)
              }
            }
          }
      }
  }

  fun togglePauseSharing() {
    val code = _broadcast.value.activeCode ?: return
    val currentStatus = _broadcast.value.status
    val nextStatus =
      if (currentStatus == BeaconStatus.LIVE) BeaconStatus.PAUSED else BeaconStatus.LIVE
    viewModelScope.launch {
      val nextSeq = currentSeq + 1L
      val res =
        repository.updateBeaconState(
          shareCode = code,
          status = nextStatus,
          ecoMode = optimizationSettings.value.ecoMode,
          hostAlias = _broadcast.value.hostAlias,
          seq = nextSeq
        )
      res
        .onSuccess { bytes ->
          currentSeq = nextSeq
          _telemetry.update { it.copy(bytesSent = it.bytesSent + bytes) }
          _broadcast.update { it.copy(status = nextStatus, errorMessage = null) }
          if (nextStatus == BeaconStatus.LIVE) {
            startBroadcastLoop(code)
          } else {
            broadcastJob?.cancel()
          }
        }
        .onFailure { err ->
          _broadcast.update {
            it.copy(errorMessage = err.localizedMessage ?: "Error al cambiar estado")
          }
        }
    }
  }

  fun stopSharingLocation() {
    val code = _broadcast.value.activeCode ?: return
    broadcastJob?.cancel()
    viewModelScope.launch {
      val nextSeq = currentSeq + 1L
      val res =
        repository.updateBeaconState(
          shareCode = code,
          status = BeaconStatus.ENDED,
          ecoMode = optimizationSettings.value.ecoMode,
          hostAlias = _broadcast.value.hostAlias,
          seq = nextSeq
        )
      res
        .onSuccess { bytes ->
          currentSeq = nextSeq
          _telemetry.update { it.copy(bytesSent = it.bytesSent + bytes) }
          lastPublishedReading = null
          _broadcast.update {
            it.copy(activeCode = null, status = BeaconStatus.ENDED, errorMessage = null)
          }
        }
        .onFailure { err ->
          _broadcast.update {
            it.copy(errorMessage = err.localizedMessage ?: "Error al finalizar transmisión")
          }
        }
    }
  }

  fun openShareCodeOrLink(rawInput: String) {
    val normalized = ShareCodeCodec.normalizeCode(rawInput)
    if (normalized != null) {
      _trackingInputError.value = null
      _selectedPlace.value = null
      _placeSuggestions.value = emptyList()
      _showUpdatedBanner.value = false
      _lastTrackedSeq.value = 0L
      trackedCodeFlow.value = normalized
      return
    }

    val externalPin = ShareCodeCodec.parseSharedLocation(rawInput)
    if (externalPin != null) {
      selectElSalvadorPlace(
        ElSalvadorPlace(
          name = externalPin.label ?: "Ubicación compartida",
          department = "Enlace externo",
          lat = externalPin.lat,
          lng = externalPin.lng
        )
      )
      return
    }

    val query = rawInput.trim()
    if (query.length < 2) {
      _trackingInputError.value =
        "Escribe un código (RV-8K3P-42), un enlace o un lugar de El Salvador."
      return
    }

    _trackingInputError.value = null
    val localMatches = ElSalvadorPlaces.filterBuiltIn(query)
    _placeSuggestions.value = localMatches

    placeSearchJob?.cancel()
    placeSearchJob =
      viewModelScope.launch {
        _isSearchingPlaces.value = true
        val (onlineMatches, bytes) = ElSalvadorPlaces.searchOnlineInElSalvador(query)
        _isSearchingPlaces.value = false
        if (bytes > 0L) {
          _telemetry.update { it.copy(bytesReceived = it.bytesReceived + bytes) }
        }
        val combined =
          (localMatches + onlineMatches).distinctBy { "${it.name}|${it.department}" }
        _placeSuggestions.value = combined
        if (combined.size == 1) {
          selectElSalvadorPlace(combined.first())
        } else if (combined.isEmpty()) {
          _trackingInputError.value =
            "No se encontró ese código ni lugar en El Salvador."
        }
      }
  }

  fun dismissUpdatedBanner() {
    _showUpdatedBanner.value = false
  }

  fun stopTracking() {
    trackedCodeFlow.value = null
    _selectedPlace.value = null
    _activeRoute.value = null
    _trafficAlert.value = null
    _routeError.value = null
    _showUpdatedBanner.value = false
    _lastTrackedSeq.value = 0L
    _lastUpdatedAtMs.value = null
  }

  fun deleteSavedLink(shareCode: String) {
    viewModelScope.launch { repository.deleteSavedLink(shareCode) }
  }

  fun dismissBroadcastError() {
    _broadcast.update { it.copy(errorMessage = null) }
  }

  private fun <T> Flow<UiState<T>>.catchErrorToUiState(
    fallbackMsg: String
  ): Flow<UiState<T>> =
    flow {
      try {
        collect { emit(it) }
      } catch (error: Throwable) {
        if (error is CancellationException) throw error
        Log.w(TAG, fallbackMsg, error)
        emit(UiState.Error(error.localizedMessage ?: fallbackMsg))
      }
    }

  override fun onCleared() {
    super.onCleared()
    localGpsJob?.cancel()
    broadcastJob?.cancel()
    routeJob?.cancel()
    placeSearchJob?.cancel()
  }

  private companion object {
    const val TAG = "RutaVivaVM"
  }
}
