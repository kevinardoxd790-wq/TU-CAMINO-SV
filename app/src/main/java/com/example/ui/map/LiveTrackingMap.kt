package com.example.ui.map

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.ActiveRoute
import com.example.model.ElSalvadorPlace
import com.example.model.GpsReading
import com.example.model.LiveBeacon
import com.example.model.TrafficAlert
import com.example.model.TravelMode
import com.example.routing.ElSalvadorPlaces
import java.io.File
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun LiveTrackingMap(
  myLocation: GpsReading?,
  targetBeacon: LiveBeacon?,
  selectedPlace: ElSalvadorPlace?,
  activeRoute: ActiveRoute?,
  trafficAlert: TrafficAlert?,
  travelMode: TravelMode,
  offlineCacheOnly: Boolean,
  recenterSignal: Int,
  precacheSignal: Int,
  onMapTap: (Double, Double) -> Unit,
  onPrecacheStatus: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val mapView = remember {
    configureOsmdroid(context)
    MapView(context).apply {
      setTileSource(TileSourceFactory.MAPNIK)
      setMultiTouchControls(true)
      zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
      minZoomLevel = 8.0
      maxZoomLevel = 19.0
      // Confine panning to El Salvador territory so no mobile data is wasted outside the country
      setScrollableAreaLimitLatitude(14.55, 13.05, 0)
      setScrollableAreaLimitLongitude(-90.20, -87.60, 0)
      controller.setZoom(13.0)
      controller.setCenter(GeoPoint(ElSalvadorPlaces.DEFAULT_LAT, ElSalvadorPlaces.DEFAULT_LNG))
      isHorizontalMapRepetitionEnabled = false
      isVerticalMapRepetitionEnabled = false
    }
  }

  val tapOverlay = remember(mapView) {
    MapEventsOverlay(
      object : MapEventsReceiver {
        override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
          onMapTap(p.latitude, p.longitude)
          return true
        }

        override fun longPressHelper(p: GeoPoint): Boolean {
          onMapTap(p.latitude, p.longitude)
          return true
        }
      }
    )
  }

  val targetMarker = remember(mapView) {
    Marker(mapView).apply {
      setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
      icon = createPinDrawable(context, AndroidColor.parseColor("#00D1B2"))
    }
  }

  val myMarker = remember(mapView) {
    Marker(mapView).apply {
      setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
      icon = createDotDrawable(context, AndroidColor.parseColor("#38BDF8"))
      title = "Tu ubicación"
    }
  }

  val routeCasing = remember(mapView) {
    Polyline(mapView).apply {
      outlinePaint.strokeWidth = 17f
      outlinePaint.strokeCap = Paint.Cap.ROUND
      outlinePaint.strokeJoin = Paint.Join.ROUND
      outlinePaint.isAntiAlias = true
    }
  }

  val routeLine = remember(mapView) {
    Polyline(mapView).apply {
      outlinePaint.strokeWidth = 10.5f
      outlinePaint.strokeCap = Paint.Cap.ROUND
      outlinePaint.strokeJoin = Paint.Join.ROUND
      outlinePaint.isAntiAlias = true
    }
  }

  var lastAutoFramedKey by remember { mutableIntStateOf(0) }

  DisposableEffect(lifecycleOwner, mapView) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> mapView.onResume()
        Lifecycle.Event.ON_PAUSE -> mapView.onPause()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      mapView.onDetach()
    }
  }

  LaunchedEffect(offlineCacheOnly) {
    mapView.setUseDataConnection(!offlineCacheOnly)
  }

  LaunchedEffect(myLocation, targetBeacon, selectedPlace, activeRoute, trafficAlert, travelMode) {
    mapView.overlays.clear()
    mapView.overlays.add(tapOverlay)

    val myPoint = myLocation?.let { GeoPoint(it.lat, it.lng) }
    val targetPoint =
      when {
        targetBeacon != null && (targetBeacon.lat != 0.0 || targetBeacon.lng != 0.0) ->
          GeoPoint(targetBeacon.lat, targetBeacon.lng)
        selectedPlace != null -> GeoPoint(selectedPlace.lat, selectedPlace.lng)
        else -> null
      }

    // Draw high-contrast street-following route with outer casing
    val streetPoints = activeRoute?.points?.map { GeoPoint(it.lat, it.lng) }.orEmpty()
    if (streetPoints.size >= 2) {
      val (casingColor, innerColor) =
        when {
          trafficAlert is TrafficAlert.WrongWay ->
            AndroidColor.parseColor("#7F1D1D") to AndroidColor.parseColor("#EF4444")
          travelMode == TravelMode.WALKING ->
            AndroidColor.parseColor("#14532D") to AndroidColor.parseColor("#22C55E")
          else ->
            AndroidColor.parseColor("#0F172A") to AndroidColor.parseColor("#00E5C3")
        }
      routeCasing.outlinePaint.color = casingColor
      routeCasing.setPoints(streetPoints)
      routeLine.outlinePaint.color = innerColor
      routeLine.setPoints(streetPoints)
      mapView.overlays.add(routeCasing)
      mapView.overlays.add(routeLine)
    } else if (myPoint != null && targetPoint != null) {
      routeLine.outlinePaint.color = AndroidColor.parseColor("#64748B")
      routeLine.setPoints(listOf(myPoint, targetPoint))
      mapView.overlays.add(routeLine)
    }

    if (myPoint != null) {
      myMarker.position = myPoint
      mapView.overlays.add(myMarker)
    }

    if (targetPoint != null) {
      targetMarker.position = targetPoint
      targetMarker.title = targetBeacon?.hostAlias ?: selectedPlace?.name ?: "Destino"
      targetMarker.snippet =
        targetBeacon?.let { "Código: ${it.shareCode}" } ?: selectedPlace?.department
      mapView.overlays.add(targetMarker)
    }

    val frameKey =
      (targetBeacon?.shareCode?.hashCode() ?: selectedPlace?.let { "${it.lat},${it.lng}".hashCode() } ?: 0) +
        (if (myPoint != null) 1 else 0) +
        (if (streetPoints.isNotEmpty()) 2 else 0)
    if (frameKey != 0 && lastAutoFramedKey != frameKey) {
      lastAutoFramedKey = frameKey
      focusMapOnPoints(mapView, myPoint, targetPoint, streetPoints)
    }

    mapView.invalidate()
  }

  LaunchedEffect(recenterSignal) {
    if (recenterSignal > 0) {
      val myPoint = myLocation?.let { GeoPoint(it.lat, it.lng) }
      val targetPoint =
        when {
          targetBeacon != null && (targetBeacon.lat != 0.0 || targetBeacon.lng != 0.0) ->
            GeoPoint(targetBeacon.lat, targetBeacon.lng)
          selectedPlace != null -> GeoPoint(selectedPlace.lat, selectedPlace.lng)
          else -> null
        }
      val streetPoints = activeRoute?.points?.map { GeoPoint(it.lat, it.lng) }.orEmpty()
      focusMapOnPoints(mapView, myPoint, targetPoint, streetPoints)
    }
  }

  LaunchedEffect(precacheSignal) {
    if (precacheSignal > 0) {
      if (offlineCacheOnly) {
        onPrecacheStatus("Desactiva 'Solo caché' un momento para descargar esta zona.")
        return@LaunchedEffect
      }
      val center =
        targetBeacon?.let { GeoPoint(it.lat, it.lng) }
          ?: selectedPlace?.let { GeoPoint(it.lat, it.lng) }
          ?: myLocation?.let { GeoPoint(it.lat, it.lng) }
          ?: GeoPoint(ElSalvadorPlaces.DEFAULT_LAT, ElSalvadorPlaces.DEFAULT_LNG)
      try {
        val delta = 0.02
        val box =
          BoundingBox(
            center.latitude + delta,
            center.longitude + delta,
            center.latitude - delta,
            center.longitude - delta
          )
        val cacheManager = CacheManager(mapView)
        cacheManager.downloadAreaAsync(
          context,
          box,
          12,
          15,
          object : CacheManager.CacheManagerCallback {
            override fun onTaskComplete() {
              onPrecacheStatus("Zona de El Salvador guardada para usar sin datos.")
            }

            override fun updateProgress(
              progress: Int,
              currentZoomLevel: Int,
              zoomMin: Int,
              zoomMax: Int
            ) = Unit

            override fun downloadStarted() {
              onPrecacheStatus("Guardando mapa de la zona en caché...")
            }

            override fun setPossibleTilesInArea(total: Int) = Unit

            override fun onTaskFailed(errors: Int) {
              onPrecacheStatus("Zona guardada parcialmente ($errors bloques pendientes).")
            }
          }
        )
      } catch (e: Exception) {
        Log.w("LiveTrackingMap", "Precache error", e)
        onPrecacheStatus("No se pudo iniciar la descarga de caché.")
      }
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
  }
}

private fun focusMapOnPoints(
  mapView: MapView,
  myPoint: GeoPoint?,
  targetPoint: GeoPoint?,
  streetPoints: List<GeoPoint>
) {
  val allPoints = buildList {
    if (myPoint != null) add(myPoint)
    if (targetPoint != null) add(targetPoint)
    if (streetPoints.size >= 2) {
      add(streetPoints.first())
      add(streetPoints[streetPoints.size / 2])
      add(streetPoints.last())
    }
  }
  when {
    allPoints.size >= 2 -> {
      val north = allPoints.maxOf { it.latitude } + 0.0025
      val south = allPoints.minOf { it.latitude } - 0.0025
      val east = allPoints.maxOf { it.longitude } + 0.0025
      val west = allPoints.minOf { it.longitude } - 0.0025
      val box = BoundingBox(north, east, south, west)
      mapView.post {
        try {
          mapView.zoomToBoundingBox(box, true, 120)
        } catch (_: Exception) {
          mapView.controller.animateTo(targetPoint ?: myPoint)
        }
      }
    }
    targetPoint != null -> {
      mapView.controller.setZoom(16.0)
      mapView.controller.animateTo(targetPoint)
    }
    myPoint != null -> {
      mapView.controller.setZoom(15.5)
      mapView.controller.animateTo(myPoint)
    }
    else -> {
      mapView.controller.setZoom(13.0)
      mapView.controller.animateTo(
        GeoPoint(ElSalvadorPlaces.DEFAULT_LAT, ElSalvadorPlaces.DEFAULT_LNG)
      )
    }
  }
}

private fun configureOsmdroid(context: Context) {
  val appCtx = context.applicationContext
  val config = Configuration.getInstance()
  config.userAgentValue = appCtx.packageName
  val baseDir = File(appCtx.cacheDir, "osmdroid").apply { mkdirs() }
  val tileDir = File(baseDir, "tiles").apply { mkdirs() }
  config.osmdroidBasePath = baseDir
  config.osmdroidTileCache = tileDir
  config.tileFileSystemCacheMaxBytes = 40L * 1024L * 1024L
  config.tileFileSystemCacheTrimBytes = 32L * 1024L * 1024L
}

private fun createPinDrawable(context: Context, colorInt: Int): Drawable {
  val size = 84
  val bitmap = createBitmap(size, size)
  val canvas = Canvas(bitmap)

  val haloPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = colorInt
      alpha = 70
    }
  canvas.drawCircle(size / 2f, size * 0.42f, 32f, haloPaint)

  val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt }
  canvas.drawCircle(size / 2f, size * 0.42f, 22f, bodyPaint)

  val borderPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = AndroidColor.WHITE
      style = Paint.Style.STROKE
      strokeWidth = 5f
    }
  canvas.drawCircle(size / 2f, size * 0.42f, 22f, borderPaint)

  val innerDot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
  canvas.drawCircle(size / 2f, size * 0.42f, 7f, innerDot)

  return BitmapDrawable(context.resources, bitmap)
}

private fun createDotDrawable(context: Context, colorInt: Int): Drawable {
  val size = 64
  val bitmap = createBitmap(size, size)
  val canvas = Canvas(bitmap)

  val haloPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = colorInt
      alpha = 65
    }
  canvas.drawCircle(size / 2f, size / 2f, 26f, haloPaint)

  val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt }
  canvas.drawCircle(size / 2f, size / 2f, 14f, dotPaint)

  val strokePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = AndroidColor.WHITE
      style = Paint.Style.STROKE
      strokeWidth = 4f
    }
  canvas.drawCircle(size / 2f, size / 2f, 14f, strokePaint)

  return BitmapDrawable(context.resources, bitmap)
}
