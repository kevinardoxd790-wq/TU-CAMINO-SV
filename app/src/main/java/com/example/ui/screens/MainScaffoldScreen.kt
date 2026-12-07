package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.ShareLocation
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.BeaconRepository
import com.example.data.DataPreferences
import com.example.data.LiveRelayClient
import com.example.location.LocationEngine
import com.example.ui.theme.MonoFontFamily
import com.example.util.ShareCodeCodec
import com.example.viewmodel.RutaVivaViewModel

enum class MainTab {
  MAP,
  SHARE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScaffoldScreen(
  pendingDeepLinkCode: String?,
  onConsumeDeepLink: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current

  val viewModel: RutaVivaViewModel =
    viewModel(
      factory =
        viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY]) {
              "APPLICATION_KEY missing from CreationExtras"
            }
            val prefs = DataPreferences(app)
            val relay = LiveRelayClient(prefs)
            RutaVivaViewModel(
              repository = BeaconRepository(relay, prefs),
              locationEngine = LocationEngine(app),
              dataPreferences = prefs
            )
          }
        }
    )

  val hasPermission by viewModel.hasLocationPermission.collectAsStateWithLifecycle()
  val myLocation by viewModel.myLocation.collectAsStateWithLifecycle()
  val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
  val broadcast by viewModel.broadcast.collectAsStateWithLifecycle()
  val optimizationSettings by viewModel.optimizationSettings.collectAsStateWithLifecycle()
  val savedLinksState by viewModel.savedLinksState.collectAsStateWithLifecycle()
  val trackingState by viewModel.trackingState.collectAsStateWithLifecycle()
  val routingState by viewModel.routingState.collectAsStateWithLifecycle()

  // Open directly on the El Salvador map
  var activeTab by rememberSaveable { mutableStateOf(MainTab.MAP) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
      val granted =
        result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
          result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
      viewModel.onLocationPermissionChanged(granted)
    }

  val requestLocationPermissions = {
    permissionLauncher.launch(
      arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
      )
    )
  }

  LaunchedEffect(Unit) {
    val fineGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarseGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (fineGranted || coarseGranted) {
      viewModel.onLocationPermissionChanged(true)
    }
  }

  LaunchedEffect(pendingDeepLinkCode) {
    if (!pendingDeepLinkCode.isNullOrBlank()) {
      activeTab = MainTab.MAP
      viewModel.openShareCodeOrLink(pendingDeepLinkCode)
      onConsumeDeepLink()
    }
  }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    Scaffold(
      topBar = {
        CenterAlignedTopAppBar(
          title = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Image(
                painter = painterResource(id = R.drawable.tu_camino_sv_logo_1796585623382),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))
              )
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
              )
            }
          },
          navigationIcon = {
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.padding(start = 12.dp)
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                Icon(
                  imageVector = Icons.Rounded.DataSaverOn,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(14.dp)
                )
                Text(
                  text = ShareCodeCodec.formatBytes(telemetry.totalBytes),
                  style = MaterialTheme.typography.labelSmall,
                  fontFamily = MonoFontFamily,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer
                )
              }
            }
          },
          colors =
            TopAppBarDefaults.centerAlignedTopAppBarColors(
              containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
            )
        )
      },
      bottomBar = {
        if (!useRail) {
          NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            NavigationBarItem(
              selected = activeTab == MainTab.MAP,
              onClick = { activeTab = MainTab.MAP },
              icon = { Icon(Icons.Rounded.Map, contentDescription = null) },
              label = { Text("Mapa SV") },
              modifier = Modifier.testTag("nav_tab_map")
            )
            NavigationBarItem(
              selected = activeTab == MainTab.SHARE,
              onClick = { activeTab = MainTab.SHARE },
              icon = { Icon(Icons.Rounded.ShareLocation, contentDescription = null) },
              label = { Text(stringResource(R.string.tab_share)) },
              modifier = Modifier.testTag("nav_tab_share")
            )
          }
        }
      },
      contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
            NavigationRailItem(
              selected = activeTab == MainTab.MAP,
              onClick = { activeTab = MainTab.MAP },
              icon = { Icon(Icons.Rounded.Map, contentDescription = null) },
              label = { Text("Mapa SV") }
            )
            NavigationRailItem(
              selected = activeTab == MainTab.SHARE,
              onClick = { activeTab = MainTab.SHARE },
              icon = { Icon(Icons.Rounded.ShareLocation, contentDescription = null) },
              label = { Text(stringResource(R.string.tab_share)) }
            )
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
          when (activeTab) {
            MainTab.MAP ->
              TrackMapTabScreen(
                trackingState = trackingState,
                routingState = routingState,
                savedLinksState = savedLinksState,
                myLocation = myLocation,
                optimizationSettings = optimizationSettings,
                hasLocationPermission = hasPermission,
                onRequestLocationPermission = requestLocationPermissions,
                onQueryChanged = viewModel::onSearchQueryChanged,
                onSearchCodeOrLink = viewModel::openShareCodeOrLink,
                onShowElSalvadorPlaces = viewModel::showAllElSalvadorPlaces,
                onSelectElSalvadorPlace = viewModel::selectElSalvadorPlace,
                onMapTap = viewModel::selectMapCoordinates,
                onDismissPlaceSuggestions = viewModel::dismissPlaceSuggestions,
                onSelectTravelMode = viewModel::setTravelMode,
                onDismissUpdatedBanner = viewModel::dismissUpdatedBanner,
                onStopTracking = viewModel::stopTracking,
                onDeleteSavedLink = viewModel::deleteSavedLink,
                onOpenShareTab = { activeTab = MainTab.SHARE }
              )
            MainTab.SHARE ->
              ShareTabScreen(
                broadcast = broadcast,
                optimizationSettings = optimizationSettings,
                telemetry = telemetry,
                hasLocationPermission = hasPermission,
                onRequestLocationPermission = requestLocationPermissions,
                onUpdateAlias = viewModel::updateHostAlias,
                onStartSharing = viewModel::startSharingLocation,
                onTogglePause = viewModel::togglePauseSharing,
                onStopSharing = viewModel::stopSharingLocation,
                onSelectEcoMode = viewModel::setEcoMode,
                onToggleOfflineMapOnly = viewModel::setOfflineMapCacheOnly,
                onDismissError = viewModel::dismissBroadcastError
              )
          }
        }
      }
    }
  }
}
