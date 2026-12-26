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

/** A city of the list in the app. [others]: there are more of that name. */
data class City(val name: String, val country: String, val at: GeoPoint, val others: Boolean = false)

/** Part of the map, in degrees. */
data class MapArea(val south: Double, val west: Double, val north: Double, val east: Double)

/**
 * The map inside the app. Parks come from OpenStreetMap, which anyone can add to, in a file made for each release
 * (`tools/parks/parks.py`): finding them needs no internet and tells nobody where the athlete looks.
 */
object WorldMap {
    /** Wider than this there are too many parks to show at once. */
    private const val MAX_SPAN = 2.0
    private const val GRID = 0.05
    const val MAX_FOUND = 400

    /** The area to look in, rounded outward to a grid so that small moves don't look again; null when the map is zoomed out too far or crosses the date line. */
    fun searchArea(visible: MapArea): MapArea? {
        val height = visible.north - visible.south
        val width = visible.east - visible.west
        if (height !in 0.0..MAX_SPAN || width !in 0.0..MAX_SPAN) return null
        fun down(x: Double) = round5(floor(x / GRID + 1e-9) * GRID)
        fun up(x: Double) = round5(ceil(x / GRID - 1e-9) * GRID)
        return MapArea(down(visible.south).coerceAtLeast(-90.0), down(visible.west).coerceAtLeast(-180.0), up(visible.north).coerceAtMost(90.0), up(visible.east).coerceAtMost(180.0))
    }

    /** The parks of [area] in the park list, one per line: latitude and longitude times 100,000, equipment, name. The middle ones when there are too many. */
    fun parks(lines: Sequence<String>, area: MapArea): List<Park> {
        val found = lines.mapNotNull { line ->
            val a = line.indexOf('\t')
            val b = line.indexOf('\t', a + 1)
            val c = line.indexOf('\t', b + 1)
            if (a < 0 || b < 0 || c < 0) return@mapNotNull null
            // The latitude first: it rules out nearly the whole world without reading further.
            val lat = (line.substring(0, a).toIntOrNull() ?: return@mapNotNull null) / 100_000.0
            if (lat !in area.south..area.north) return@mapNotNull null
            val lon = (line.substring(a + 1, b).toIntOrNull() ?: return@mapNotNull null) / 100_000.0
            if (lon !in area.west..area.east) return@mapNotNull null
            val equipment = line.substring(b + 1, c).split(',').filter { it.isNotEmpty() }.map { it.replaceFirstChar(Char::uppercase) }
            Park("park/${line.substring(0, b).replace('\t', '/')}", line.substring(c + 1).ifEmpty { null }, GeoPoint(lat, lon), equipment)
        }.toList()
        val middle = GeoPoint((area.south + area.north) / 2, (area.west + area.east) / 2)
        return if (found.size <= MAX_FOUND) found else found.sortedBy { distance(middle, it.at) }.take(MAX_FOUND)
    }

    /**
     * The city somebody typed, as "Casablanca" or "Paris, Texas", in the city list (`tools/cities/cities.py`), one per line:
     * its names, the name to show, the country, names of the country or state, latitude and longitude times 1,000, people.
     * The biggest one wins; a city's own name counts more than how others call it. [typed] and the list have their accents
     * apart from the letters (Unicode NFKD). Null when it isn't there.
     */
    fun city(lines: Sequence<String>, typed: String): City? {
        val parts = typed.replace('،', ',') // the Arabic comma
        val name = cityKey(parts.substringBefore(','))
        val where = cityKey(parts.substringAfter(',', ""))
        if (name.isEmpty()) return null
        var best: City? = null
        var most = -1.0
        var count = 0
        for (line in lines) {
            // Looked for as a whole first: that rules out nearly every line without cutting it up.
            if (name !in line) continue
            val part = line.split('\t')
            if (part.size < 7) continue
            val names = part[0].split('|')
            if (name !in names || where.isNotEmpty() && where !in part[3].split('|')) continue
            val people = part[6].toDoubleOrNull() ?: continue
            val weight = if (names[0] == name) people else people / 10
            if (names[0] == name) count++
            if (weight <= most) continue
            val at = GeoPoint((part[4].toIntOrNull() ?: continue) / 1000.0, (part[5].toIntOrNull() ?: continue) / 1000.0)
            best = City(part[1], part[2], at)
            most = weight
        }
        return best?.copy(others = where.isEmpty() && count > 1)
    }

    /** Letters and digits only, small, without the accents that stand apart after Unicode NFKD. */
    fun cityKey(text: String): String = buildString {
        for (c in text) if (c.isLetter() || c.category == CharCategory.DECIMAL_DIGIT_NUMBER) append(c.lowercase())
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
