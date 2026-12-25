package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Tier

/** One spoken welcome. The recording, when there is one, is the asset `voice/<level>/<id>.mp3`: every level has its own voice. */
data class WelcomeLine(val id: String, val text: String) {
    /** With the athlete's name after the greeting. A recording can't say it, the phone's own voice can. */
    fun to(name: String): String {
        val who = name.trim()
        val end = text.indexOfFirst { it == '.' || it == '!' }
        return if (who.isEmpty() || end < 0) text else text.substring(0, end) + ", " + who + text.substring(end)
    }
}

/**
 * What the app says when the athlete comes in: it depends on the hour, on how long they were away and on what they did.
 * Coming back after a break is always welcome, and rest counts as training: nobody is told off.
 */
object WelcomeLines {
    /** At most one welcome in this time, however often a phone short of memory closes the app. */
    const val QUIET_MS = 4 * 3_600_000L

    private fun lines(id: String, vararg texts: String) = texts.mapIndexed { i, t -> WelcomeLine("${id}_${i + 1}", t) }

    private val first = lines("first", "Welcome to E S F. No machines, no excuses. Just you against gravity.", "Welcome. Remember this day. This is where your story begins.")
    private val back = lines("back", "You came back. Most people never do. Start light, the strength is still in you.", "Welcome back. The bar remembers you. Let's take back what is yours.")
    private val streak = lines("streak", "Day after day, you show up. That is not luck. That is who you are now.", "You're still here. Discipline has a face, and today it's yours.")
    private val done = lines("done", "The work is done. Rest now. This is when you grow.", "You gave your best today. Now recover like a champion.")
    private val morning = lines("morning", "Good morning. The world is still asleep. You are already rising.", "Good morning. Take the first rep, and the day is yours.")
    private val day = lines("day", "Welcome back. The next move is already inside you. Let's bring it out.", "There you are. The bar is waiting, and gravity is about to lose.")
    private val evening = lines("evening", "Good evening. Leave the day at the door. In here, you make the rules.", "Good evening. One strong session, and the day ends as a victory.")
    private val night = lines("night", "Still awake. Even warriors sleep. Move gently, then rest.", "It's late. Rest is not weakness. Tomorrow you rise stronger.")

    // Said with the new passport, after the level test. tools/welcome/voices.py reads the lines from this file.
    private val beginner = lines("beginner", "Here is your passport. Every legend started on this page. Now it's your turn.", "Your passport is ready. One clean rep at a time, you will surprise everyone.")
    private val intermediate = lines("intermediate", "Here is your passport. The base is built. Now we chase the moves that turn heads.", "Your passport is ready. You are stronger than you think. Let's prove it.")
    private val advanced = lines("advanced", "Here is your passport. Few ever get this far. From here on, only control wins.", "Your passport is ready. The hardest moves were waiting for someone like you.")
    private val legend = lines("legend", "Here is your passport. Rise, Legend. The rarest moves in the world are yours to take.", "Stand tall. Your passport carries the highest level there is. Gravity knows your name.")

    fun forLevel(tier: Tier): List<WelcomeLine> = when (tier) {
        Tier.BEGINNER -> beginner
        Tier.INTERMEDIATE -> intermediate
        Tier.ADVANCED -> advanced
        Tier.LEGEND -> legend
    }

    val all: List<WelcomeLine> = first + back + streak + done + morning + day + evening + night + Tier.entries.flatMap { forLevel(it) }

    /** [day] is today's epoch day, [hour] the hour on the phone's clock. */
    fun pick(athlete: Athlete, day: Long, hour: Int): WelcomeLine {
        val away = athlete.lastWorkoutEpochDay?.let { day - it }
        val group = when {
            athlete.workouts.isEmpty() && away == null -> first
            away == 0L -> done
            away != null && away >= 5 -> back
            hour >= 22 || hour < 5 -> night
            athlete.streakDays >= 3 && day % 2 == 0L -> streak
            hour < 11 -> morning
            hour < 18 -> this.day
            else -> evening
        }
        return group[((day + hour / 6) % group.size).toInt()]
    }
}
