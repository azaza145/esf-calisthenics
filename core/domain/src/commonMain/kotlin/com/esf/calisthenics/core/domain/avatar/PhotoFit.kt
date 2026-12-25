package com.esf.calisthenics.core.domain.avatar

import com.esf.calisthenics.core.model.AthletePhoto
import com.esf.calisthenics.core.model.PhotoCrop

/**
 * A place where the photo shows. [aspect] is width over height, [head] how much of the height the head takes,
 * [eyes] how far down the eyes are.
 */
enum class PhotoFrame(val aspect: Float, val head: Float, val eyes: Float) {
    /** Like a passport photo: the head fills most of it, the eyes a little above the middle. */
    PASSPORT(380f / 470f, 0.70f, 0.46f),

    /** More room around: the shoulders show. */
    PROFILE(200f / 240f, 0.46f, 0.40f),
}

/** Places the athlete's photo in a frame. The frame is always full: a crop never leaves the photo. */
object PhotoFit {
    /** From chin to crown, a head is about this many times as high as the eyes are apart. */
    private const val HEAD_PER_EYES = 3.65f

    /** Closer than this many pixels across, a photo is only blur. */
    private const val MIN_WIDTH = 90f

    /** Under this many pixels across, the passport's picture looks blurry. */
    private const val SHARP_WIDTH = 200f

    fun crop(photo: AthletePhoto, frame: PhotoFrame): PhotoCrop =
        (if (frame == PhotoFrame.PASSPORT) photo.passport else photo.profile)?.let { inside(photo, frame, it) } ?: auto(photo, frame)

    /** The app's own choice: the face where the frame wants it, or the upper middle of the photo when no face was found. */
    fun auto(photo: AthletePhoto, frame: PhotoFrame): PhotoCrop {
        val face = photo.face
        if (face == null) {
            val w = widest(photo, frame)
            return inside(photo, frame, PhotoCrop((photo.width - w) / 2, (photo.height - w / frame.aspect) * 0.25f, w))
        }
        val w = (face.eyes * HEAD_PER_EYES / frame.head * frame.aspect).coerceIn(narrowest(photo, frame), widest(photo, frame))
        return inside(photo, frame, PhotoCrop(face.x - w / 2, face.y - w / frame.aspect * frame.eyes, w))
    }

    /** A finger moved the photo by [dx] and [dy], in widths of the frame, and spread by [zoom]. */
    fun moved(photo: AthletePhoto, frame: PhotoFrame, dx: Float, dy: Float, zoom: Float): AthletePhoto {
        val c = crop(photo, frame)
        val w = (c.width / zoom.coerceIn(0.2f, 5f)).coerceIn(narrowest(photo, frame), widest(photo, frame))
        val grown = w - c.width
        return with(photo, frame, inside(photo, frame, PhotoCrop(c.left - grown / 2 - dx * w, c.top - grown / frame.aspect / 2 - dy * w, w)))
    }

    /** Null gives the placing back to the app. */
    fun with(photo: AthletePhoto, frame: PhotoFrame, crop: PhotoCrop?): AthletePhoto =
        if (frame == PhotoFrame.PASSPORT) photo.copy(passport = crop) else photo.copy(profile = crop)

    /** False when the face takes so few pixels that the passport would only show a blur. */
    fun sharp(photo: AthletePhoto): Boolean = crop(photo, PhotoFrame.PASSPORT).width >= SHARP_WIDTH

    fun shows(photo: AthletePhoto?, frame: PhotoFrame): Boolean =
        photo != null && (if (frame == PhotoFrame.PASSPORT) photo.onPassport else photo.onProfile)

    private fun widest(p: AthletePhoto, f: PhotoFrame) = minOf(p.width.toFloat(), p.height * f.aspect)
    private fun narrowest(p: AthletePhoto, f: PhotoFrame) = minOf(MIN_WIDTH, widest(p, f))

    private fun inside(p: AthletePhoto, f: PhotoFrame, c: PhotoCrop): PhotoCrop {
        val w = c.width.coerceIn(narrowest(p, f), widest(p, f))
        return PhotoCrop(c.left.coerceIn(0f, maxOf(0f, p.width - w)), c.top.coerceIn(0f, maxOf(0f, p.height - w / f.aspect)), w)
    }
}
