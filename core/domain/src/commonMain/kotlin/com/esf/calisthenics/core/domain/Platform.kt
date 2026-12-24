package com.esf.calisthenics.core.domain

import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Random unique id (Kotlin's own UUID: same on Android, iOS and the JVM). */
@OptIn(ExperimentalUuidApi::class)
fun newId(): String = Uuid.random().toString()

@OptIn(ExperimentalTime::class)
fun systemMillis(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()

/** Calendar year (UTC) of a time in milliseconds since 1970, by the usual days-to-date arithmetic. */
fun yearOf(millis: Long): Int {
    val z = millis.floorDiv(86_400_000L) + 719_468
    val era = z.floorDiv(146_097L)
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    // The arithmetic's year starts on 1 March: from day 306 on it is January or February of the next one.
    return (yoe + era * 400 + if (doy >= 306) 1 else 0).toInt()
}

fun currentYear(): Int = yearOf(systemMillis())
