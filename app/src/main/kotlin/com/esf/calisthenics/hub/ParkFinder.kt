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
import com.esf.calisthenics.core.domain.events.GeoPoint
import com.esf.calisthenics.core.domain.events.MapArea
import com.esf.calisthenics.core.domain.events.Park
import com.esf.calisthenics.core.domain.events.WorldMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Normalizer
import java.util.zip.GZIPInputStream
import kotlin.coroutines.resume

/** The world's workout parks, from the list inside the app (see `tools/parks/parks.py`). No internet needed. */
object ParkFinder {
    private val known = LinkedHashMap<MapArea, List<Park>>()

    suspend fun find(context: Context, area: MapArea): List<Park> = synchronized(known) { known[area] } ?: withContext(Dispatchers.IO) {
        val start = SystemClock.elapsedRealtime()
        val found = GZIPInputStream(context.assets.open("parks.bin")).bufferedReader().useLines { WorldMap.parks(it, area) }
        Log.i("EsfMap", "${found.size} parks in ${SystemClock.elapsedRealtime() - start} ms")
        synchronized(known) {
            known[area] = found
            if (known.size > 20) known.remove(known.keys.first())
        }
        found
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
        val place = recent ?: withTimeoutOrNull(12_000) {
            // All at once: the first answer wins, and a silent one doesn't hold up the others.
            channelFlow { sources.forEach { source -> launch { now(context, manager, source)?.let { send(it) } } } }.firstOrNull()
        } ?: last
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

}

/** Where a typed city is, or why it isn't known. */
sealed interface CitySearch {
    data class Found(val at: GeoPoint, val note: String? = null) : CitySearch
    data object Unknown : CitySearch
    /** Not in the list, and the phone's address service didn't answer. */
    data object NoAnswer : CitySearch
    /** Not in the list, and this phone has no address service (some phones without Google). */
    data object ListOnly : CitySearch
}

/** Cities come from the list in the app (`tools/cities/cities.py`): no internet, and nobody is asked. Only what isn't there goes to the phone's address service. */
object CityFinder {
    suspend fun find(context: Context, typed: String): CitySearch = withContext(Dispatchers.IO) {
        val plain = Normalizer.normalize(typed, Normalizer.Form.NFKD)
        val city = GZIPInputStream(context.assets.open("cities.bin")).bufferedReader().useLines { WorldMap.city(it, plain) }
        if (city != null) return@withContext CitySearch.Found(
            city.at, if (city.others) "This is ${city.name}, ${city.country}. For another one, add its country after a comma." else null,
        )
        if (!Geocoder.isPresent()) return@withContext CitySearch.ListOnly
        try {
            @Suppress("DEPRECATION") // the newer call needs Android 13
            val found = Geocoder(context).getFromLocationName(typed, 1)?.firstOrNull()
            if (found != null) CitySearch.Found(GeoPoint(found.latitude, found.longitude)) else CitySearch.Unknown
        } catch (e: Exception) { // no internet, or the service is broken
            Log.w("EsfMap", "address service: $e")
            CitySearch.NoAnswer
        }
    }
}
