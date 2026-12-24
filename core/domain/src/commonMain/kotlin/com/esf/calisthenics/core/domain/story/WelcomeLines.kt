package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.model.Athlete

/** One spoken welcome. The recording, when there is one, is the asset `voice/<id>.mp3`. */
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

    private val first = lines("first", "Welcome to E S F. Your story starts with one clean rep.", "Welcome. From today, your body is your gym.")
    private val back = lines("back", "Welcome back. It's good to see you again. Start light, your strength remembers.", "You're back. That is the hardest rep, and it's already done.")
    private val streak = lines("streak", "Welcome back. Day after day, you show up. That is how rare skills are made.", "Good to see you. Your streak is alive, and so are you.")
    private val done = lines("done", "Good work today. Now let your body build what you earned.", "Hello again. Today's training is done. Rest is part of the plan.")
    private val morning = lines("morning", "Good morning. A quiet hour, a clear head, a strong body.", "Good morning. Win the first rep, and the day follows.")
    private val day = lines("day", "Welcome back. Your next level is waiting.", "Good to see you. Pick your session, I'll count with you.")
    private val evening = lines("evening", "Good evening. Leave the day at the door. This time is yours.", "Good evening. One strong session, then a good night's sleep.")
    private val night = lines("night", "Still awake. Move gently tonight, and sleep well.", "It's late. A little stretching is enough. Tomorrow you'll be stronger.")

    val all: List<WelcomeLine> = first + back + streak + done + morning + day + evening + night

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
