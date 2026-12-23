package com.esf.calisthenics.core.domain

import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Random unique id (Kotlin's own UUID: same on Android, iOS and the JVM). */
@OptIn(ExperimentalUuidApi::class)
fun newId(): String = Uuid.random().toString()

@OptIn(ExperimentalTime::class)
fun systemMillis(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()
