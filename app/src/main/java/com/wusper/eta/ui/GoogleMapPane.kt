package com.wusper.eta.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.onemorethink.liquidglass.components.GlassButtonGroup
import com.onemorethink.liquidglass.components.GlassButtonGroupItem
import com.onemorethink.liquidglass.components.GlassButtonGroupOrientation
import com.onemorethink.liquidglass.components.GlassButtonGroupSeparator
import com.onemorethink.liquidglass.components.GlassButtonGroupSize
import com.onemorethink.liquidglass.engine.GlassMaterial
import com.wusper.eta.R
import com.wusper.eta.data.AppModel

@Composable
fun GoogleMapPane(model: AppModel) {
    val context = LocalContext.current
    val lifecycleOwner = context as? LifecycleOwner
    var map by remember { mutableStateOf<GoogleMap?>(null) }
    var framed by remember { mutableStateOf(false) }
    val initialPos = remember {
        if (model.lat != 0.0 && model.lng != 0.0) LatLng(model.lat, model.lng) else LatLng(22.3193, 114.1694)
    }
    val squareIcon = remember { markerIcon(filled = false) }
    val dotIcon = remember { markerIcon(filled = true) }
    val mapView = remember {
        val options = GoogleMapOptions().camera(CameraPosition.fromLatLngZoom(initialPos, 16f))
        MapView(context, options).apply {
            onCreate(Bundle())
            getMapAsync { google ->
                google.uiSettings.apply {
                    isZoomControlsEnabled = false
                    isMapToolbarEnabled = false
                    isCompassEnabled = false
                    isMyLocationButtonEnabled = false
                }
                google.moveCamera(CameraUpdateFactory.newLatLngZoom(initialPos, 16f))
                if (model.lat != 0.0 && model.lng != 0.0) framed = true
                google.setOnMarkerClickListener { marker ->
                    val key = marker.tag as? String
                    if (key != null && !key.startsWith("mtr:") && key != "here") model.open(key)
                    true
                }
                map = google
            }
        }
    }
    DisposableEffect(lifecycleOwner, mapView) {
        var destroyed = false
        fun teardown() {
            if (destroyed) return
            destroyed = true
            runCatching { mapView.onPause() }
            runCatching { mapView.onStop() }
            runCatching { mapView.onDestroy() }
        }
        val owner = lifecycleOwner
        if (owner == null) {
            mapView.onStart()
            mapView.onResume()
            onDispose { teardown() }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> if (!destroyed) mapView.onStart()
                    Lifecycle.Event.ON_RESUME -> if (!destroyed) mapView.onResume()
                    Lifecycle.Event.ON_PAUSE -> if (!destroyed) mapView.onPause()
                    Lifecycle.Event.ON_STOP -> if (!destroyed) mapView.onStop()
                    Lifecycle.Event.ON_DESTROY -> teardown()
                    else -> Unit
                }
            }
            owner.lifecycle.addObserver(observer)
            // Sync to the current lifecycle state (MapView was created without start/resume).
            val state = owner.lifecycle.currentState
            if (state.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
            if (state.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
            onDispose {
                owner.lifecycle.removeObserver(observer)
                teardown()
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        if (Ink.isLiquidGlass) {
            val palette = LocalLiquidGlassPalette.current
            GlassButtonGroup(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 14.dp, bottom = LiquidBottomOverlayPadding),
                orientation = GlassButtonGroupOrientation.Vertical,
                size = GlassButtonGroupSize.Md,
                material = GlassMaterial.Clear,
                contentColor = palette.foreground,
                tint = if (palette.isDark) 0.34f else 0.30f,
                blur = 0f,
                optics = LiquidGlassOpticalPresets.ControlPill,
            ) {
                GlassButtonGroupItem(
                    onClick = { map?.animateCamera(CameraUpdateFactory.zoomIn()) },
                    icon = { Glyph(Glyphs.zoomIn, stringResource(R.string.cd_zoom_in), palette.foreground, 18.dp) },
                )
                GlassButtonGroupSeparator()
                GlassButtonGroupItem(
                    onClick = { map?.animateCamera(CameraUpdateFactory.zoomOut()) },
                    icon = { Glyph(Glyphs.zoomOut, stringResource(R.string.cd_zoom_out), palette.foreground, 18.dp) },
                )
                GlassButtonGroupSeparator()
                GlassButtonGroupItem(
                    onClick = {
                        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(model.lat, model.lng), 16f))
                    },
                    icon = { Glyph(Glyphs.center, stringResource(R.string.cd_center), palette.foreground, 18.dp) },
                )
            }
        } else {
            Column(
                Modifier.align(Alignment.BottomEnd).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.End,
            ) {
                InkButton(Glyphs.zoomIn, stringResource(R.string.cd_zoom_in), label = stringResource(R.string.cd_zoom_in)) {
                    map?.animateCamera(CameraUpdateFactory.zoomIn())
                }
                InkButton(Glyphs.zoomOut, stringResource(R.string.cd_zoom_out), label = stringResource(R.string.cd_zoom_out)) {
                    map?.animateCamera(CameraUpdateFactory.zoomOut())
                }
                InkButton(Glyphs.center, stringResource(R.string.cd_center), label = stringResource(R.string.cd_center)) {
                    map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(model.lat, model.lng), 16f))
                }
            }
        }
    }
    LaunchedEffect(map, model.stops, model.mtr, model.lat, model.lng) {
        val google = map ?: return@LaunchedEffect
        google.clear()
        model.stops.filter { it.lat != 0.0 && it.lng != 0.0 }.forEach { stop ->
            google.addMarker(
                MarkerOptions().position(LatLng(stop.lat, stop.lng)).icon(squareIcon).anchor(0.5f, 0.5f).title(stop.name),
            )?.apply { tag = stop.key }
        }
        model.mtr.filter { it.lat != 0.0 }.forEach { station ->
            google.addMarker(
                MarkerOptions().position(LatLng(station.lat, station.lng)).icon(dotIcon).anchor(0.5f, 0.5f).title(station.name),
            )?.apply { tag = "mtr:${station.sta}" }
        }
        if (!framed && model.lat != 0.0) {
            google.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(model.lat, model.lng), 16f))
            framed = true
        }
    }
}

private fun markerIcon(filled: Boolean): BitmapDescriptor = BitmapDescriptorFactory.fromBitmap(
    Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (filled) android.graphics.Color.rgb(11, 11, 12) else android.graphics.Color.WHITE
            style = Paint.Style.FILL
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(11, 11, 12)
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
        }
        if (filled) {
            canvas.drawCircle(16f, 16f, 10f, bg)
            canvas.drawCircle(16f, 16f, 8.5f, stroke.apply { color = android.graphics.Color.WHITE })
        } else {
            canvas.drawCircle(16f, 16f, 9f, bg)
            canvas.drawCircle(16f, 16f, 9f, stroke)
        }
    },
)
