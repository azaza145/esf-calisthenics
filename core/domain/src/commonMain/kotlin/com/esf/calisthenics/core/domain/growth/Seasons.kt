package com.esf.calisthenics.core.domain.growth

import kotlin.math.PI
import kotlin.math.sin

/**
 * A season of the year with a typical day: when the sun rises and sets (minutes since midnight), and how high it climbs.
 * One day stands for the whole season, so the light is a picture of the hour, not a sunrise table.
 */
enum class YearSeason(val title: String, val sunrise: Int, val sunset: Int, val noonHeight: Float) {
    SPRING("Spring", 6 * 60 + 40, 19 * 60 + 40, 52f),
    SUMMER("Summer", 5 * 60 + 50, 20 * 60 + 40, 64f),
    AUTUMN("Autumn", 7 * 60 + 10, 18 * 60 + 20, 44f),
    WINTER("Winter", 8 * 60, 17 * 60 + 10, 27f);

    /** How far through the day it is: 0 at sunrise, 1 at sunset, outside of that at night. */
    fun dayShare(minutes: Int): Float = (minutes - sunrise).toFloat() / (sunset - sunrise)

    /** The height of the sun in degrees, below 0 at night. */
    fun sunHeight(minutes: Int): Float {
        val t = dayShare(minutes)
        if (t in 0f..1f) return noonHeight * sin(t * PI).toFloat()
        // Below the ground: about a degree every five minutes, until the sky is black.
        val since = if (t < 0) sunrise - minutes else minutes - sunset
        return -(minOf(since, 24 * 60 - since) / 5f).coerceIn(0f, 24f)
    }
}

/** Which season it is where the athlete lives, from the date and the time zone of the phone. No position is needed. */
object Seasons {
    /** Clearly south of the equator, with cold and warm halves of the year. */
    private val south = listOf(
        "Australia/", "Antarctica/", "America/Argentina/", "America/Buenos_Aires", "America/Santiago", "America/Punta_Arenas", "America/Montevideo",
        "America/Asuncion", "America/Sao_Paulo", "Africa/Johannesburg", "Africa/Maseru", "Africa/Mbabane", "Africa/Maputo", "Africa/Harare",
        "Africa/Gaborone", "Africa/Windhoek", "Pacific/Auckland", "Pacific/Chatham", "NZ",
    )
    /** Green all year. */
    private val warm = listOf(
        "Australia/Darwin", "Asia/Singapore", "Asia/Jakarta", "Asia/Kuala_Lumpur", "Asia/Manila", "Asia/Bangkok", "Asia/Colombo", "Africa/Lagos", "Africa/Abidjan",
        "Africa/Accra", "Africa/Dakar", "Africa/Douala", "Africa/Kinshasa", "Africa/Libreville", "America/Bogota", "America/Caracas", "America/Panama", "America/Manaus",
    )

    fun of(month: Int, zone: String): YearSeason {
        if (warm.any { zone.startsWith(it) }) return YearSeason.SUMMER
        val here = if (south.any { zone.startsWith(it) }) (month + 5) % 12 + 1 else month
        return when (here) {
            in 3..5 -> YearSeason.SPRING
            in 6..8 -> YearSeason.SUMMER
            in 9..11 -> YearSeason.AUTUMN
            else -> YearSeason.WINTER
        }
    }
}
