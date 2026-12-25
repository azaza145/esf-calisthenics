package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PauseReason { INJURY, ILLNESS }

/**
 * Days the athlete could not train. [fromDay] is the first one, [untilDay] the day they were ready again
 * (not part of the pause), both epoch days. [untilDay] null: still paused.
 */
@Serializable
data class Pause(val reason: PauseReason, val fromDay: Long, val untilDay: Long? = null)
