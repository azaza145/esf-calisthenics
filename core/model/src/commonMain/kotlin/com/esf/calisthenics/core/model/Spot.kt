package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** A place to train that the athlete saved. Kept on the phone only. */
@Serializable
data class Spot(
    val id: String,
    /** As one would type it in a map: "Parc de la Ligue Arabe, Casablanca". */
    val name: String,
    /** The Google Maps link it was pasted with, if any. */
    val link: String? = null,
)
