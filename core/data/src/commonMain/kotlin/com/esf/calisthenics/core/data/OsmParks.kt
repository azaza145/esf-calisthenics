package com.esf.calisthenics.core.data

import com.esf.calisthenics.core.domain.events.GeoPoint
import com.esf.calisthenics.core.domain.events.Park
import com.esf.calisthenics.core.domain.events.WorldMap
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Reads the answer of an Overpass server (OpenStreetMap) to [WorldMap.query]. */
object OsmParks {
    @Serializable
    private data class Answer(val elements: List<Element> = emptyList(), val remark: String? = null)

    @Serializable
    private data class Element(val type: String, val id: Long, val lat: Double? = null, val lon: Double? = null, val center: Center? = null, val tags: Map<String, String> = emptyMap())

    @Serializable
    private data class Center(val lat: Double, val lon: Double)

    private val json = Json { ignoreUnknownKeys = true }

    /** Null when the server gave up half-way or answered something else, which is not the same as "no parks here". */
    fun parse(text: String): List<Park>? = runCatching {
        val answer = json.decodeFromString<Answer>(text)
        if (answer.elements.isEmpty() && answer.remark != null) return null
        WorldMap.merge(answer.elements.filter { it.tags["access"] !in setOf("private", "no") }.mapNotNull { e ->
            val at = e.center?.let { GeoPoint(it.lat, it.lon) } ?: GeoPoint(e.lat ?: return@mapNotNull null, e.lon ?: return@mapNotNull null)
            val name = e.tags["name"]?.filter { it >= ' ' }?.trim()?.take(60)?.ifEmpty { null }
            Park("${e.type}/${e.id}", name, at, equipment(e.tags))
        })
    }.getOrNull()

    /** "fitness_station=horizontal_bar;parallel_bars" or "fitness_station:rings=yes". */
    private fun equipment(tags: Map<String, String>): List<String> =
        (tags["fitness_station"].orEmpty().split(';') + tags.filterValues { it == "yes" }.keys.filter { it.startsWith("fitness_station:") }.map { it.substringAfter(':') })
            .map { it.trim().replace('_', ' ') }
            .filter { it.length in 3..30 && it != "yes" && it.all { c -> c.isLetter() || c == ' ' || c == '-' } }
            .map { it.replaceFirstChar(Char::uppercase) }.distinct().take(8)
}
