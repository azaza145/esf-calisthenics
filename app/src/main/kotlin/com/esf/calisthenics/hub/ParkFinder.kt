package com.esf.calisthenics.hub

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.esf.calisthenics.BuildConfig
import com.esf.calisthenics.core.data.OsmParks
import com.esf.calisthenics.core.domain.events.GeoPoint
import com.esf.calisthenics.core.domain.events.MapArea
import com.esf.calisthenics.core.domain.events.Park
import com.esf.calisthenics.core.domain.events.WorldMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume

/** Workout parks from OpenStreetMap, through a public server that any project may use. Kept while the app is open. */
object ParkFinder {
    private const val SERVER = "https://overpass.private.coffee/api/interpreter"
    private const val MAX_CHARS = 4_000_000
    private val known = LinkedHashMap<MapArea, List<Park>>()

    fun remembered(area: MapArea): List<Park>? = synchronized(known) { known[area] }

    /** Null when the server can't be reached or is too busy. */
    suspend fun find(area: MapArea): List<Park>? = remembered(area) ?: withContext(Dispatchers.IO) {
        val found = ask(area) ?: run { delay(2_000); ask(area) }
        found?.also {
            synchronized(known) {
                known[area] = it
                if (known.size > 20) known.remove(known.keys.first())
            }
        }
    }

    private fun ask(area: MapArea): List<Park>? = runCatching {
        val connection = URL(SERVER).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 25_000
            connection.doOutput = true
            connection.setRequestProperty("User-Agent", "ESF-Calisthenics-Android/${BuildConfig.VERSION_NAME}")
            connection.outputStream.use { it.write("data=${URLEncoder.encode(WorldMap.query(area), "UTF-8")}".toByteArray()) }
            if (connection.responseCode != 200) error("answer ${connection.responseCode}")
            OsmParks.parse(connection.inputStream.bufferedReader().use { readUpTo(it, MAX_CHARS) }) ?: error("not a full park list")
        } finally {
            connection.disconnect()
        }
    }.onFailure { Log.w("EsfMap", "Parks: $it") }.getOrNull()

    private fun readUpTo(reader: Reader, max: Int): String {
        val out = StringBuilder()
        val part = CharArray(16_384)
        while (true) {
            val n = reader.read(part)
            if (n < 0) return out.toString()
            out.append(part, 0, n)
            check(out.length <= max) { "too long" }
        }
    }
}

/** The approximate place of the phone, asked once when the athlete taps the button. It is never saved. */
object WhereAmI {
    fun allowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isOn(context: Context): Boolean = context.getSystemService(LocationManager::class.java)?.let(LocationManagerCompat::isLocationEnabled) == true

    suspend fun find(context: Context): GeoPoint? {
        if (!allowed(context)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        // Before Android 12, only the network answers an app that may know the approximate place.
        val sources = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.GPS_PROVIDER)
        }.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        val last = sources.mapNotNull { last(manager, it) }.maxByOrNull { it.elapsedRealtimeNanos }
        val recent = last?.takeIf { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < 10 * 60 * 1_000_000_000L }
        val place = recent ?: sources.firstNotNullOfOrNull { withTimeoutOrNull(12_000) { now(context, manager, it) } } ?: last
        return place?.let { GeoPoint(it.latitude, it.longitude) }
    }

    @SuppressLint("MissingPermission") // checked in find; a refusal is an empty answer
    private fun last(manager: LocationManager, source: String): Location? = runCatching { manager.getLastKnownLocation(source) }.getOrNull()

    @SuppressLint("MissingPermission")
    private suspend fun now(context: Context, manager: LocationManager, source: String): Location? = suspendCancellableCoroutine { waiting ->
        val stop = CancellationSignal()
        waiting.invokeOnCancellation { stop.cancel() }
        runCatching {
            LocationManagerCompat.getCurrentLocation(manager, source, stop, ContextCompat.getMainExecutor(context)) { found: Location? -> if (waiting.isActive) waiting.resume(found) }
        }.onFailure { if (waiting.isActive) waiting.resume(null) }
    }

    /** Where a city is, from the phone's own address service. Null when it doesn't know the name or there is no internet. */
    suspend fun city(context: Context, name: String): GeoPoint? = withContext(Dispatchers.IO) {
        @Suppress("DEPRECATION") // the newer call needs Android 13
        runCatching { Geocoder(context).getFromLocationName(name, 1)?.firstOrNull()?.let { GeoPoint(it.latitude, it.longitude) } }.getOrNull()
    }
}
