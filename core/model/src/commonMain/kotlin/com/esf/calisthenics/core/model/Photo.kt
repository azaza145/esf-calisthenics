package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** Where the face is in the photo, in its pixels: the point between the eyes and how far apart they are. */
@Serializable
data class PhotoFace(val x: Float, val y: Float, val eyes: Float)

/** The part of the photo that shows, in its pixels. The height follows from the shape of the frame. */
@Serializable
data class PhotoCrop(val left: Float, val top: Float, val width: Float)

/** The athlete's own photo. The picture itself is the file `photo/<id>.jpg` on the phone. */
@Serializable
data class AthletePhoto(
    val id: Long,
    val width: Int,
    val height: Int,
    /** Null when no face was found. */
    val face: PhotoFace? = null,
    /** Placed by hand. Null: the app places it. */
    val passport: PhotoCrop? = null,
    val profile: PhotoCrop? = null,
    val onPassport: Boolean = true,
    val onProfile: Boolean = true,
)
