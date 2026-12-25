package com.esf.calisthenics.core.domain.events

import com.esf.calisthenics.core.model.Spot
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoPoint(val lat: Double, val lon: Double)

/** A workout park found on the map, possibly made of several pieces of equipment mapped one by one. */
data class Park(val id: String, val name: String?, val at: GeoPoint, val equipment: List<String> = emptyList()) {
    val title: String get() = name ?: "Workout park"
}

/** Part of the map, in degrees. */
data class MapArea(val south: Double, val west: Double, val north: Double, val east: Double)

/**
 * The map inside the app. Parks come from OpenStreetMap, which anyone can add to; the map service only learns the area
 * looked at, rounded to about 5 km, never the athlete's exact place.
 */
object WorldMap {
    /** Wider than this there are too many parks to fetch at once. */
    private const val MAX_SPAN = 1.0
    private const val GRID = 0.05
    /** Bars, benches and bikes this close together are one park. */
    private const val SAME_PARK_M = 80.0
    const val MAX_FOUND = 400

    /** The area to look in, rounded outward to a grid; null when the map is zoomed out too far or crosses the date line. */
    fun searchArea(visible: MapArea): MapArea? {
        val height = visible.north - visible.south
        val width = visible.east - visible.west
        if (height !in 0.0..MAX_SPAN || width !in 0.0..MAX_SPAN) return null
        fun down(x: Double) = round5(floor(x / GRID + 1e-9) * GRID)
        fun up(x: Double) = round5(ceil(x / GRID - 1e-9) * GRID)
        return MapArea(down(visible.south).coerceAtLeast(-90.0), down(visible.west).coerceAtLeast(-180.0), up(visible.north).coerceAtMost(90.0), up(visible.east).coerceAtMost(180.0))
    }

    /** Overpass QL: outdoor gyms, and places tagged for calisthenics. */
    fun query(a: MapArea): String {
        val box = listOf(a.south, a.west, a.north, a.east).joinToString(",") { number(it) }
        return "[out:json][timeout:20];(nwr[\"leisure\"=\"fitness_station\"]($box);nwr[\"sport\"~\"calisthenics|street_workout\"]($box););out center $MAX_FOUND;"
    }

    /** Puts pieces of equipment that stand together into one park. */
    fun merge(found: List<Park>): List<Park> {
        val parks = mutableListOf<Park>()
        for (p in found.sortedByDescending { it.name != null }) {
            val i = parks.indexOfFirst { distance(it.at, p.at) < SAME_PARK_M && (p.name == null || p.name == it.name) }
            if (i < 0) parks += p else parks[i] = parks[i].copy(equipment = (parks[i].equipment + p.equipment).distinct())
        }
        return parks
    }

    /** Metres between two points. */
    fun distance(a: GeoPoint, b: GeoPoint): Double {
        fun rad(d: Double) = d * PI / 180
        val h = sin(rad(b.lat - a.lat) / 2).pow(2) + cos(rad(a.lat)) * cos(rad(b.lat)) * sin(rad(b.lon - a.lon) / 2).pow(2)
        return 2 * 6_371_000 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** The phone only gives an approximate place, so neither are the distances exact. */
    fun distanceText(m: Double): String = if (m < 950) "about ${((m / 100).roundToLong() * 100).coerceAtLeast(100)} m" else "about ${(m / 1000).roundToLong()} km"

    // --- a place written as text, so that it fits in an event and its message -----------------------

    private val COORDINATES = Regex("\\((-?\\d{1,2}(?:\\.\\d{1,6})?), (-?\\d{1,3}(?:\\.\\d{1,6})?)\\)$")

    /** "Parc Yasmina (33.58321, -7.62014)": friends open exactly this point, also when no map knows the name. */
    fun spot(name: String, at: GeoPoint): Spot {
        val where = " (${number(at.lat)}, ${number(at.lon)})"
        val label = name.filter { it >= ' ' && it !in "()" }.trim().ifEmpty { "Workout park" }.take(OwnEvents.MAX_PLACE - where.length).trim()
        return NearYou.spot(label + where)!!
    }

    fun coordinates(place: String): GeoPoint? = COORDINATES.find(place)?.let { m ->
        GeoPoint(m.groupValues[1].toDouble(), m.groupValues[2].toDouble()).takeIf { it.lat in -90.0..90.0 && it.lon in -180.0..180.0 }
    }

    /** The place without its coordinates, to read. */
    fun label(place: String): String = if (coordinates(place) == null) place else place.replace(COORDINATES, "").trim()

    private fun round5(x: Double) = (x * 100_000).roundToLong() / 100_000.0

    /** Never in the "1.0E-4" form, which map links don't understand. */
    fun number(x: Double): String {
        val n = (x * 100_000).roundToLong()
        val abs = if (n < 0) -n else n
        return (if (n < 0) "-" else "") + "${abs / 100_000}." + (abs % 100_000).toString().padStart(5, '0')
    }
}
