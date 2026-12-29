package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** What sponsors gave for an event and what it was spent on. Written by the organizer; the app itself never moves money. */
@Serializable
data class SponsorBook(val currency: String = "MAD", val lines: List<MoneyLine> = emptyList())

@Serializable
data class MoneyLine(
    /** True: a sponsor gave it. False: the organizer spent it. */
    val given: Boolean,
    /** The sponsor, or who was paid. */
    val who: String,
    /** "First prize", "T-shirts", "Hall rent". */
    val what: String,
    /** In hundredths of the currency. 0 for goods. */
    val cents: Long,
    val atMillis: Long,
    /** A mistake is never erased: the line stays, with the reason, and no longer counts. */
    val cancelled: String? = null,
)
