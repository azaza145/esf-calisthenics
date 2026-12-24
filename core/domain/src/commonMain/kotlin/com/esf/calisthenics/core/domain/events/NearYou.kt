package com.esf.calisthenics.core.domain.events

import com.esf.calisthenics.core.domain.growth.Hash
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Spot

/**
 * Places, groups and competitions near the athlete, without a server, a map key or the location permission: the app only
 * writes the search, and the phone's own map app or browser, which already knows where it is, answers it.
 * What the athlete finds can be saved here.
 */
object NearYou {
    const val MAX_CITY = 60
    const val MAX_SPOTS = 30

    /** What to look for on the map. "Street workout" is also what these parks are called in French, Spanish and German. */
    enum class Place(val label: String, val query: String) {
        PARK("Workout park", "street workout park"),
        BARS("Pull-up bars", "outdoor pull up bars"),
        CALISTHENICS_GYM("Calisthenics gym", "calisthenics gym"),
        RINGS("Rings", "gymnastics gym rings"),
        WEIGHTS("Weights", "weightlifting gym"),
    }

    /** What to look for on the web: maps know places, not people. */
    enum class Web(val label: String, val detail: String, private val words: String) {
        GROUPS("Training groups", "Clubs and teams that train together", "calisthenics street workout group"),
        FACEBOOK("Facebook groups", "Public groups; you ask to join there", "site:facebook.com/groups calisthenics street workout"),
        INSTAGRAM("Instagram teams", "Local teams often announce their meetings here", "site:instagram.com calisthenics street workout team"),
        COMPETITIONS("Competitions and challenges", "Contests you can enter or watch", "upcoming street workout calisthenics competition"),
        ;

        /** Without a city the search engine uses the area it already knows. */
        fun query(city: String): String = cleanCity(city).let { c ->
            when {
                c.isNotEmpty() -> "$words $c"
                words.startsWith("site:") -> words
                else -> "$words near me"
            }
        }
    }

    fun cleanCity(s: String): String = clean(s, MAX_CITY)

    /** Without a city, map apps search around the phone. */
    fun mapQuery(place: Place, city: String): String = listOf(place.query, cleanCity(city)).filter { it.isNotEmpty() }.joinToString(" ")

    private val MAP_LINKS = listOf("https://maps.app.goo.gl/", "https://goo.gl/maps/", "https://www.google.com/maps/", "https://maps.google.com/")

    /**
     * A spot typed by hand, or pasted from the Share button of Google Maps: the name, sometimes the address, then a link.
     * Links to any other page are dropped. Null when no name is left.
     */
    fun spot(text: String, city: String = ""): Spot? {
        val words = text.split(Regex("\\s+"))
        val link = words.firstOrNull { w -> w.length <= 300 && MAP_LINKS.any { w.startsWith(it) && w.length > it.length } }
        val name = text.lines().map { l -> clean(l.replace(Regex("\\S+://\\S+"), ""), OwnEvents.MAX_PLACE) }.firstOrNull { it.isNotEmpty() } ?: return null
        val c = cleanCity(city)
        val full = if (c.isEmpty() || name.contains(c, ignoreCase = true) || name.length + c.length + 2 > OwnEvents.MAX_PLACE) name else "$name, $c"
        return Spot(Hash.fnv("spot|${full.lowercase()}").toUInt().toString(36), full, link)
    }

    /** Newest first; the same place saved again replaces the old one. */
    fun save(g: GrowthState, s: Spot): GrowthState = g.copy(spots = (listOf(s) + g.spots.filter { it.id != s.id }).take(MAX_SPOTS))

    fun remove(g: GrowthState, id: String): GrowthState = g.copy(spots = g.spots.filter { it.id != id })

    private fun clean(s: String, max: Int) = s.filter { it >= ' ' }.trim().take(max).trim()
}
