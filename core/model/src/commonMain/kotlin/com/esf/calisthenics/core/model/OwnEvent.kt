package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** An event an athlete made for friends or a gym: one test, open for some days, with its own ranking. */
@Serializable
data class OwnEvent(
    val id: String,
    val name: String,
    val test: AssessmentTest,
    val organizer: String,
    val startsAtMillis: Long,
    val endsAtMillis: Long,
    /** Made on this phone. */
    val mine: Boolean = false,
    /** Best result of each athlete. */
    val results: List<OwnEventResult> = emptyList(),
    /** Athletes the organizer took out: their results are refused. */
    val banned: List<OwnEventResult> = emptyList(),
    /** The group where they talk (WhatsApp, Telegram or Discord), if the organizer gave one. */
    val chat: String? = null,
    /** Where they meet, as one would type it in a map: "Parc de la Ligue Arabe, Casablanca". Empty: anywhere. */
    val place: String = "",
    /** Names waiting for their turn in front of the organizer's phone, in order. Stays on this phone. */
    val queue: List<String> = emptyList(),
    /** What sponsors gave and what it was spent on (see Sponsors). Null: no sponsor. */
    val book: SponsorBook? = null,
    /** Where the event can be watched: a live video of the organizer on YouTube, Twitch, Instagram and so on. */
    val live: String? = null,
    /** Who said yes to the organizer's camera, as [OwnEventResult.who]. Stays on this phone. */
    val filmed: List<String> = emptyList(),
    /** The phone of the organizer, which [id] is made from (see OwnEvents). Empty: made before links were signed. */
    val key: String = "",
    /** When the organizer sent the ranking that is here. */
    val sentAtMillis: Long = 0,
)

@Serializable
data class OwnEventResult(
    /** Tells two athletes with the same name apart. */
    val who: String,
    val name: String,
    val value: Int,
    val atMillis: Long,
    /** Counted by the camera, not by tapping. */
    val measured: Boolean = false,
    /** Done in front of the organizer's phone, which counted it. */
    val judged: Boolean = false,
    /** The phone that sent it. Empty: this one, or the ranking of the organizer. */
    val key: String = "",
)
