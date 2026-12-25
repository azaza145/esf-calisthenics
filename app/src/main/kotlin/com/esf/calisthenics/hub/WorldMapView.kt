package com.esf.calisthenics.hub

import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.esf.calisthenics.core.domain.events.GeoPoint
import com.esf.calisthenics.core.domain.events.MapArea
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

enum class PinKind { PARK, SPOT, EVENT, ME }

data class Pin(val id: String, val kind: PinKind, val at: GeoPoint)

/** Where the map looks. */
data class MapEye(val at: GeoPoint, val zoom: Double)

private const val PINS = "esf-pins"

/** Free world map: OpenFreeMap tiles, no key and no account. Its (i) button names the sources, as their licences ask. */
private const val STYLE = "https://tiles.openfreemap.org/styles/liberty"

/**
 * The map itself. [eye] is only read at the start; [goTo] moves it later (a new object each time).
 * [onIdle] tells what is in view after every move.
 */
@Composable
fun WorldMapView(
    eye: MapEye, goTo: MapEye?, pins: List<Pin>, chosen: String?,
    onIdle: (MapEye, MapArea) -> Unit, onPin: (String?) -> Unit, onProblem: (Boolean) -> Unit, modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val idle by rememberUpdatedState(onIdle)
    val pick by rememberUpdatedState(onPin)
    val problem by rememberUpdatedState(onProblem)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    val view = remember {
        MapLibre.getInstance(context)
        // Drawn like any other view, so that it doesn't show through while screens change.
        val options = MapLibreMapOptions.createFromAttributes(context).textureMode(true).camera(eye.camera())
        MapView(context, options).apply { onCreate(null) }
    }
    DisposableEffect(view, owner) {
        var gone = false
        view.addOnDidFailLoadingMapListener { if (!gone) problem(true) }
        view.addOnDidFinishLoadingStyleListener { if (!gone) problem(false) }
        view.getMapAsync { m ->
            if (gone) return@getMapAsync
            map = m
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            m.uiSettings.isLogoEnabled = false
            val edge = (10 * context.resources.displayMetrics.density).toInt()
            m.uiSettings.setAttributionMargins(edge, edge, edge, edge)
            m.addOnCameraIdleListener {
                val p = m.cameraPosition
                val at = p.target ?: return@addOnCameraIdleListener
                val b = m.projection.visibleRegion.latLngBounds
                if (!gone) idle(MapEye(GeoPoint(at.latitude, at.longitude), p.zoom), MapArea(b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast))
            }
            m.addOnMapClickListener { at ->
                val c = m.projection.toScreenLocation(at)
                val slop = 22 * context.resources.displayMetrics.density
                val hits = m.queryRenderedFeatures(RectF(c.x - slop, c.y - slop, c.x + slop, c.y + slop), PINS)
                pick(hits.firstOrNull { it.getStringProperty("kind") != PinKind.ME.name }?.getStringProperty("id"))
                true
            }
            m.setStyle(Style.Builder().fromUri(STYLE)) { s ->
                if (gone) return@setStyle
                s.addSource(GeoJsonSource(PINS))
                s.addLayer(
                    CircleLayer(PINS, PINS).withProperties(
                        PropertyFactory.circleRadius(Expression.match(Expression.get("kind"), Expression.literal(9f), Expression.stop("CHOSEN", 13f), Expression.stop(PinKind.ME.name, 7f))),
                        PropertyFactory.circleColor(
                            Expression.match(
                                Expression.get("colour"), Expression.color(0xFF3D6B00.toInt()),
                                Expression.stop(PinKind.SPOT.name, Expression.color(0xFFC2185B.toInt())),
                                Expression.stop(PinKind.EVENT.name, Expression.color(0xFFB26A00.toInt())),
                                Expression.stop(PinKind.ME.name, Expression.color(0xFF1A73E8.toInt())),
                            ),
                        ),
                        PropertyFactory.circleStrokeColor(androidx.compose.ui.graphics.Color.White.toArgb()),
                        PropertyFactory.circleStrokeWidth(2.5f),
                    ),
                )
                style = s
            }
        }
        // Follows the screen: an observer added now is told every step up to the present one.
        var started = false
        var resumed = false
        fun pause() { if (resumed) { view.onPause(); resumed = false } }
        fun stop() { pause(); if (started) { view.onStop(); started = false } }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (!started) { view.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> if (!resumed) { view.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> pause()
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            gone = true
            owner.lifecycle.removeObserver(observer)
            stop()
            view.onDestroy()
        }
    }
    LaunchedEffect(map, goTo) { val m = map; if (m != null && goTo != null) m.animateCamera(CameraUpdateFactory.newCameraPosition(goTo.camera()), 900) }
    LaunchedEffect(style, pins, chosen) {
        val s = style?.takeIf { it.isFullyLoaded } ?: return@LaunchedEffect
        s.getSourceAs<GeoJsonSource>(PINS)?.setGeoJson(
            FeatureCollection.fromFeatures(
                pins.map { p ->
                    Feature.fromGeometry(Point.fromLngLat(p.at.lon, p.at.lat)).apply {
                        addStringProperty("id", p.id)
                        addStringProperty("kind", if (p.id == chosen) "CHOSEN" else p.kind.name)
                        addStringProperty("colour", p.kind.name)
                    }
                },
            ),
        )
    }
    AndroidView({ view }, modifier)
}

private fun MapEye.camera() = CameraPosition.Builder().target(LatLng(at.lat, at.lon)).zoom(zoom).build()
