package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** The weekdays the athlete trains on, 0 for Monday to 6 for Sunday, from [sinceDay] (epoch day) on. Empty: any day, as before they chose. */
@Serializable
data class TrainingPlan(val days: Set<Int>, val sinceDay: Long)

/** One training day done on another day instead. Both are epoch days. */
@Serializable
data class MovedDay(val from: Long, val to: Long)
