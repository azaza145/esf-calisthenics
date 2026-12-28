package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** How the athlete said they feel. */
enum class Mood(val label: String) { STRONG("Strong"), OK("Normal"), TIRED("Tired"), SHORT("Short on time"), LOW("Not in the mood") }

/** What Kairo, the companion, remembers about the athlete. Everything else he says is read from their log. */
@Serializable
data class KairoState(
    /** Epoch day of the first visit. 0: they haven't met. */
    val metDay: Long = 0,
    /** He trains along: shows the exercises and does his own set in the rest. */
    val partner: Boolean = false,
    /** His words are also spoken by the phone's own voice. */
    val voice: Boolean = false,
    val mood: Mood? = null,
    val moodDay: Long = 0,
    /** Chapters of his story already read. */
    val read: List<Int> = emptyList(),
    /** What he said last, newest first, so that he doesn't repeat himself. */
    val said: List<String> = emptyList(),
)
