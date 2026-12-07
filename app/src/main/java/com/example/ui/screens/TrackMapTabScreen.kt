package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShareLocation
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OptimizationSettings
import com.example.model.ActiveRoute
import com.example.model.BeaconStatus
import com.example.model.ElSalvadorPlace
import com.example.model.GpsReading
import com.example.model.SavedBeaconLink
import com.example.model.TrafficAlert
import com.example.model.TravelMode
import com.example.model.UiState
import com.example.routing.ElSalvadorPlaces
import com.example.ui.map.LiveTrackingMap
import com.example.ui.theme.MonoFontFamily
import com.example.util.ShareCodeCodec
import com.example.viewmodel.RoutingUiState
import com.example.viewmodel.TrackingUiState
import kotlinx.coroutines.delay

@Composable
fun TrackMapTabScreen(
  trackingState: TrackingUiState,
  routingState: RoutingUiState,
  savedLinksState: UiState<List<SavedBeaconLink>>,
  myLocation: GpsReading?,
  optimizationSettings: OptimizationSettings,
  hasLocationPermission: Boolean,
  onRequestLocationPermission: () -> Unit,
  onQueryChanged: (String) -> Unit,
  onSearchCodeOrLink: (String) -> Unit,
  onShowElSalvadorPlaces: () -> Unit,
  onSelectElSalvadorPlace: (ElSalvadorPlace) -> Unit,
  onMapTap: (Double, Double) -> Unit,
  onDismissPlaceSuggestions: () -> Unit,
  onSelectTravelMode: (TravelMode) -> Unit,
  onDismissUpdatedBanner: () -> Unit,
  onStopTracking: () -> Unit,
  onDeleteSavedLink: (String) -> Unit,
  onOpenShareTab: () -> Unit,
  modifier: Modifier = Modifier
) {
  val clipboard = LocalClipboardManager.current
  val focusManager = LocalFocusManager.current

  var searchInput by remember(trackingState.activeCode, routingState.selectedPlace) {
    mutableStateOf(
      trackingState.activeCode?.let { ShareCodeCodec.formatForDisplay(it) }
        ?: routingState.selectedPlace?.name
        ?: ""
    )
  }
  var recenterSignal by remember { mutableIntStateOf(0) }
  var precacheSignal by remember { mutableIntStateOf(0) }
  var cacheMessage by remember { mutableStateOf<String?>(null) }

  val targetBeacon = (trackingState.beaconState as? UiState.Success)?.data
  val hasActiveTarget =
    targetBeacon != null || routingState.selectedPlace != null || trackingState.activeCode != null

  LaunchedEffect(trackingState.showUpdatedBanner) {
    if (trackingState.showUpdatedBanner) {
      delay(4500L)
      onDismissUpdatedBanner()
    }
  }

  LaunchedEffect(cacheMessage) {
    if (cacheMessage != null) {
      delay(4000L)
      cacheMessage = null
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    LiveTrackingMap(
      myLocation = myLocation,
      targetBeacon = targetBeacon,
      selectedPlace = routingState.selectedPlace,
      activeRoute = routingState.activeRoute,
      trafficAlert = routingState.trafficAlert,
      travelMode = routingState.travelMode,
      offlineCacheOnly = optimizationSettings.offlineMapCacheOnly,
      recenterSignal = recenterSignal,
      precacheSignal = precacheSignal,
      onMapTap = onMapTap,
      onPrecacheStatus = { msg -> cacheMessage = msg },
      modifier = Modifier.fillMaxSize()
    )

    // Sleek floating top bar: Search + En Auto / A pie segmented switch + quick SV destinations
    Column(
      modifier =
        Modifier.align(Alignment.TopCenter)
          .widthIn(max = 620.dp)
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            OutlinedTextField(
              value = searchInput,
              onValueChange = {
                searchInput = it
                onQueryChanged(it)
              },
              placeholder = {
                Text(
                  text = "¿A dónde vas en El Salvador o código?",
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              },
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              textStyle = MaterialTheme.typography.bodyMedium,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions =
                KeyboardActions(
                  onSearch = {
                    focusManager.clearFocus()
                    onSearchCodeOrLink(searchInput)
                  }
                ),
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = MaterialTheme.colorScheme.primary,
                  unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                ),
              trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  IconButton(
                    onClick = { onShowElSalvadorPlaces() },
                    modifier = Modifier.testTag("el_salvador_places_button")
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Place,
                      contentDescription = "Ver lugares de El Salvador",
                      tint = MaterialTheme.colorScheme.primary
                    )
                  }
                  if (searchInput.isBlank()) {
                    IconButton(
                      onClick = {
                        val clip = clipboard.getText()?.text
                        if (!clip.isNullOrBlank()) {
                          searchInput = clip
                          focusManager.clearFocus()
                          onSearchCodeOrLink(clip)
                        }
                      },
                      modifier = Modifier.testTag("paste_code_button")
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = "Pegar código o enlace"
                      )
                    }
                  } else {
                    IconButton(
                      onClick = {
                        searchInput = ""
                        onQueryChanged("")
                      }
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Limpiar búsqueda"
                      )
                    }
                  }
                }
              },
              modifier = Modifier.weight(1f).testTag("search_code_input")
            )

            Surface(
              onClick = {
                focusManager.clearFocus()
                onSearchCodeOrLink(searchInput)
              },
              color = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.size(50.dp).testTag("search_code_button")
            ) {
              Box(contentAlignment = Alignment.Center) {
                if (routingState.isSearchingPlaces) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Buscar",
                    modifier = Modifier.size(22.dp)
                  )
                }
              }
            }
          }

          // Clean segmented mode toggle with built-in rule badge
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            TravelModePill(
              selected = routingState.travelMode == TravelMode.VEHICLE,
              icon = Icons.Rounded.DirectionsCar,
              title = "En Auto",
              subtitle = "Sin contra vía ni giros prohibidos",
              activeColor = MaterialTheme.colorScheme.primary,
              onClick = { onSelectTravelMode(TravelMode.VEHICLE) },
              modifier = Modifier.weight(1.35f).testTag("mode_vehicle_chip")
            )
            TravelModePill(
              selected = routingState.travelMode == TravelMode.WALKING,
              icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
              title = "A pie",
              subtitle = "Libre",
              activeColor = Color(0xFF16A34A),
              onClick = { onSelectTravelMode(TravelMode.WALKING) },
              modifier = Modifier.weight(0.85f).testTag("mode_walking_chip")
            )
          }

          if (trackingState.inputError != null) {
            Text(
              text = trackingState.inputError,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(horizontal = 4.dp)
            )
          }
        }
      }

      // Quick El Salvador destinations & saved codes strip when map is idle
      if (!hasActiveTarget && routingState.placeSuggestions.isEmpty()) {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
          if (savedLinksState is UiState.Success) {
            items(savedLinksState.data.take(4), key = { "saved_${it.shareCode}" }) { saved ->
              SavedLinkChip(
                item = saved,
                onSelect = {
                  searchInput = ShareCodeCodec.formatForDisplay(saved.shareCode)
                  onSearchCodeOrLink(saved.shareCode)
                },
                onDelete = { onDeleteSavedLink(saved.shareCode) }
              )
            }
          }
          items(ElSalvadorPlaces.builtInPlaces.take(8), key = { it.name }) { place ->
            Surface(
              onClick = {
                focusManager.clearFocus()
                searchInput = place.name
                onSelectElSalvadorPlace(place)
              },
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
              shape = RoundedCornerShape(50),
              shadowElevation = 4.dp,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
              ) {
                Icon(
                  imageVector = Icons.Rounded.Place,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(15.dp)
                )
                Text(
                  text = place.name.substringBefore(" ("),
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1
                )
              }
            }
          }
        }
      }

      // El Salvador Place Suggestions dropdown
      if (routingState.placeSuggestions.isNotEmpty()) {
        Card(
          colors =
            CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
            ),
          elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "Lugares en El Salvador",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
              )
              IconButton(
                onClick = onDismissPlaceSuggestions,
                modifier = Modifier.size(32.dp)
              ) {
                Icon(Icons.Rounded.Close, contentDescription = "Cerrar sugerencias")
              }
            }
            HorizontalDivider()
            LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
              items(routingState.placeSuggestions) { place ->
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .clickable {
                        focusManager.clearFocus()
                        searchInput = place.name
                        onSelectElSalvadorPlace(place)
                      }
                      .padding(horizontal = 14.dp, vertical = 11.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = place.name,
                      style = MaterialTheme.typography.bodyLarge,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      text = place.department,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
              }
            }
          }
        }
      }

      // Wrong-way / Restricted vehicle alert with 1-tap "Cambiar a A pie"
      val alert = routingState.trafficAlert
      AnimatedVisibility(
        visible = alert != null && routingState.travelMode == TravelMode.VEHICLE,
        enter = fadeIn() + slideInVertically(),
        exit = fadeOut() + slideOutVertically()
      ) {
        Surface(
          color = MaterialTheme.colorScheme.error,
          contentColor = MaterialTheme.colorScheme.onError,
          shape = RoundedCornerShape(16.dp),
          shadowElevation = 8.dp,
          modifier = Modifier.fillMaxWidth().testTag("traffic_infraction_alert")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
              )
              Column {
                Text(
                  text =
                    when (alert) {
                      is TrafficAlert.WrongWay -> "¡Sentido contrario detectado!"
                      is TrafficAlert.PedestrianOnlyAccess ->
                        "Zona peatonal o giro restringido (${alert.gapMeters} m)"
                      null -> ""
                    },
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold
                )
                Text(
                  text = "Evita infracciones o cambia si vas caminando.",
                  style = MaterialTheme.typography.labelSmall
                )
              }
            }
            Spacer(Modifier.width(8.dp))
            Button(
              onClick = { onSelectTravelMode(TravelMode.WALKING) },
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.surface,
                  contentColor = MaterialTheme.colorScheme.onSurface
                ),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              modifier = Modifier.testTag("switch_to_walking_button")
            ) {
              Text("Cambiar a A pie", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }

      // Next Spanish turn-by-turn instruction pill
      val firstManeuver = routingState.activeRoute?.maneuvers?.firstOrNull()
      if (firstManeuver != null && routingState.trafficAlert == null) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          shape = RoundedCornerShape(14.dp),
          shadowElevation = 6.dp,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Rounded.Navigation,
              contentDescription = null,
              modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = firstManeuver.instruction,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
              )
              if (routingState.travelMode == TravelMode.VEHICLE) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Icon(
                    imageVector = Icons.Rounded.GppGood,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp)
                  )
                  Text(
                    text = "Ruta legal: sin sentido contrario ni giros prohibidos",
                    style = MaterialTheme.typography.labelSmall
                  )
                }
              }
            }
          }
        }
      }

      AnimatedVisibility(
        visible = trackingState.showUpdatedBanner,
        enter = fadeIn() + slideInVertically(),
        exit = fadeOut() + slideOutVertically()
      ) {
        Surface(
          color = MaterialTheme.colorScheme.tertiary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          shape = RoundedCornerShape(14.dp),
          shadowElevation = 6.dp,
          modifier = Modifier.fillMaxWidth().testTag("location_updated_banner")
        ) {
          Row(
            modifier =
              Modifier.clickable {
                  recenterSignal++
                  onDismissUpdatedBanner()
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
              )
              Text(
                text = stringResource(R.string.location_updated_banner),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
              )
            }
            Text(
              text = "Centrar",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }

      if (cacheMessage != null) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          shape = RoundedCornerShape(12.dp)
        ) {
          Text(
            text = cacheMessage ?: "",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
          )
        }
      }
    }

    // Floating map utility buttons (Center / Save offline region)
    Column(
      modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      FilledTonalIconButton(
        onClick = { recenterSignal++ },
        modifier = Modifier.size(48.dp).testTag("recenter_map_button")
      ) {
        Icon(imageVector = Icons.Rounded.MyLocation, contentDescription = "Centrar mapa")
      }

      FilledTonalIconButton(
        onClick = { precacheSignal++ },
        modifier = Modifier.size(48.dp).testTag("precache_map_button")
      ) {
        Icon(
          imageVector = Icons.Rounded.DownloadForOffline,
          contentDescription = "Guardar zona de El Salvador offline"
        )
      }
    }

    // Bottom live telemetry HUD or clean minimal quick-action bar
    Column(
      modifier =
        Modifier.align(Alignment.BottomCenter)
          .widthIn(max = 620.dp)
          .fillMaxWidth()
          .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      if (!hasLocationPermission) {
        Surface(
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
          shape = RoundedCornerShape(16.dp),
          shadowElevation = 6.dp
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = "Activa el GPS para guiarte desde tu ubicación.",
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(
              onClick = onRequestLocationPermission,
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
              modifier = Modifier.testTag("grant_location_permission_button")
            ) {
              Text("Activar GPS")
            }
          }
        }
      }

      if (
        routingState.routeError != null &&
          (routingState.trafficAlert == null || routingState.travelMode != TravelMode.VEHICLE)
      ) {
        Surface(
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
          shape = RoundedCornerShape(14.dp),
          shadowElevation = 4.dp
        ) {
          Text(
            text = routingState.routeError,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(12.dp)
          )
        }
      }

      when (val beaconState = trackingState.beaconState) {
        UiState.Loading -> {
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 6.dp
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
              Text(
                text = "Buscando ubicación en tiempo real...",
                style = MaterialTheme.typography.bodyLarge
              )
            }
          }
        }
        is UiState.Error -> {
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 6.dp
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(
                text = beaconState.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
              )
              IconButton(onClick = onStopTracking) {
                Icon(Icons.Rounded.Close, contentDescription = "Cerrar seguimiento")
              }
            }
          }
        }
        is UiState.Success -> {
          val beacon = beaconState.data
          val selectedPlace = routingState.selectedPlace
          when {
            beacon != null -> {
              ActiveTargetTelemetryCard(
                title = beacon.hostAlias,
                subtitle =
                  "${ShareCodeCodec.formatForDisplay(beacon.shareCode)} • ${ShareCodeCodec.formatRelativeTime(trackingState.lastUpdatedAtMs)}",
                status = beacon.statusEnum(),
                destLat = beacon.lat,
                destLng = beacon.lng,
                accuracyM = beacon.accuracyM,
                myLocation = myLocation,
                activeRoute = routingState.activeRoute,
                isCalculatingRoute = routingState.isCalculating,
                offlineMapOnly = optimizationSettings.offlineMapCacheOnly,
                onCenter = { recenterSignal++ },
                onClose = onStopTracking
              )
            }
            selectedPlace != null -> {
              ActiveTargetTelemetryCard(
                title = selectedPlace.name,
                subtitle = "${selectedPlace.department}, El Salvador",
                status = null,
                destLat = selectedPlace.lat,
                destLng = selectedPlace.lng,
                accuracyM = null,
                myLocation = myLocation,
                activeRoute = routingState.activeRoute,
                isCalculatingRoute = routingState.isCalculating,
                offlineMapOnly = optimizationSettings.offlineMapCacheOnly,
                onCenter = { recenterSignal++ },
                onClose = onStopTracking
              )
            }
            trackingState.activeCode != null -> {
              Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 6.dp
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(16.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text =
                        "No se encontró ${ShareCodeCodec.formatForDisplay(trackingState.activeCode)}",
                      style = MaterialTheme.typography.titleMedium,
                      color = MaterialTheme.colorScheme.error
                    )
                    Text(
                      text = "Verifica el código o enlace compartido.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                  IconButton(onClick = onStopTracking) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                  }
                }
              }
            }
            else -> {
              // Minimal, eye-catching idle bar leaving most of the El Salvador map visible
              Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shape = RoundedCornerShape(50),
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Text(
                    text = "Toca el mapa para trazar ruta",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                  )
                  Button(
                    onClick = onOpenShareTab,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.height(40.dp).testTag("quick_share_cta_button")
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.ShareLocation,
                      contentDescription = null,
                      modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Compartir", style = MaterialTheme.typography.labelLarge)
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TravelModePill(
  selected: Boolean,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  activeColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    onClick = onClick,
    color = if (selected) activeColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    shape = RoundedCornerShape(14.dp),
    border =
      if (selected) BorderStroke(1.5.dp, activeColor)
      else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
    modifier = modifier
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp)
      )
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = if (selected) activeColor else MaterialTheme.colorScheme.onSurface,
          maxLines = 1
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

@Composable
private fun ActiveTargetTelemetryCard(
  title: String,
  subtitle: String,
  status: BeaconStatus?,
  destLat: Double,
  destLng: Double,
  accuracyM: Double?,
  myLocation: GpsReading?,
  activeRoute: ActiveRoute?,
  isCalculatingRoute: Boolean,
  offlineMapOnly: Boolean,
  onCenter: () -> Unit,
  onClose: () -> Unit
) {
  val routeDistance = activeRoute?.totalDistanceMeters
  val straightDistance =
    myLocation?.let { ShareCodeCodec.distanceMeters(it.lat, it.lng, destLat, destLng) }
  val displayDistance = routeDistance ?: straightDistance

  val displayTime =
    when {
      activeRoute != null -> {
        val mins = (activeRoute.totalTimeSeconds / 60).coerceAtLeast(1)
        if (mins < 60) "~$mins min" else "~${mins / 60}h ${mins % 60}m"
      }
      straightDistance != null ->
        ShareCodeCodec.formatEta(straightDistance, myLocation?.speedMps ?: 1.4)
      else -> "--"
    }

  Card(
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)
      ),
    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
    shape = MaterialTheme.shapes.large,
    modifier = Modifier.fillMaxWidth().testTag("active_target_telemetry_card")
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (status != null) {
              val statusColor =
                when (status) {
                  BeaconStatus.LIVE -> MaterialTheme.colorScheme.primary
                  BeaconStatus.PAUSED -> MaterialTheme.colorScheme.tertiary
                  BeaconStatus.ENDED -> MaterialTheme.colorScheme.error
                }
              Surface(
                color = statusColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(8.dp)
              ) {
                Text(
                  text = status.labelEs,
                  color = statusColor,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
            }
          }
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = MonoFontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        IconButton(onClick = onClose, modifier = Modifier.testTag("close_tracking_button")) {
          Icon(Icons.Rounded.Close, contentDescription = "Dejar de seguir")
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        TelemetryMetric(
          label = if (activeRoute != null) "Ruta" else "Distancia",
          value =
            if (isCalculatingRoute) "..."
            else displayDistance?.let { ShareCodeCodec.formatDistance(it) } ?: "Sin GPS"
        )
        TelemetryMetric(
          label = "Tiempo est.",
          value = if (isCalculatingRoute) "..." else displayTime
        )
        TelemetryMetric(
          label = if (accuracyM != null) "Precisión" else "Datos ruta",
          value =
            when {
              accuracyM != null -> "±${accuracyM.toInt()} m"
              activeRoute != null -> ShareCodeCodec.formatBytes(activeRoute.bytesDownloaded)
              else -> "--"
            }
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Icon(
            imageVector = Icons.Rounded.SignalCellularAlt,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
          )
          Text(
            text =
              if (offlineMapOnly) {
                "Mapa en caché (0 B)"
              } else {
                "Datos ruta: ${ShareCodeCodec.formatBytes(activeRoute?.bytesDownloaded ?: 0L)}"
              },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        TextButton(onClick = onCenter, modifier = Modifier.testTag("hud_recenter_button")) {
          Text("Enfocar")
        }
      }
    }
  }
}

@Composable
private fun TelemetryMetric(label: String, value: String) {
  Column {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
      text = value,
      style = MaterialTheme.typography.titleMedium,
      fontFamily = MonoFontFamily,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface
    )
  }
}

@Composable
private fun SavedLinkChip(
  item: SavedBeaconLink,
  onSelect: () -> Unit,
  onDelete: () -> Unit
) {
  Surface(
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
    shape = RoundedCornerShape(50),
    shadowElevation = 4.dp,
    modifier = Modifier.clickable(onClick = onSelect).testTag("saved_link_${item.shareCode}")
  ) {
    Row(
      modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Column {
        Text(
          text = item.label,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = ShareCodeCodec.formatForDisplay(item.shareCode),
          style = MaterialTheme.typography.labelSmall,
          fontFamily = MonoFontFamily,
          color = MaterialTheme.colorScheme.primary
        )
      }
      IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = "Eliminar enlace guardado",
          modifier = Modifier.size(16.dp)
        )
      }
    }
  }
}
