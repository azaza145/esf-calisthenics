package com.esf.calisthenics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.PointF
import android.media.ExifInterface
import android.media.FaceDetector
import android.net.Uri
import com.esf.calisthenics.core.model.AthletePhoto
import com.esf.calisthenics.core.model.PhotoFace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The athlete's own photo. A smaller copy without its hidden data (place, camera, date) stays in the app's private
 * folder; the face is looked for on the phone and nothing is sent anywhere.
 */
class PhotoStore(context: Context) {
    private val context = context.applicationContext
    private val folder = File(context.filesDir, "photo")
    private var shown: Pair<Long, Bitmap>? = null

    private fun file(id: Long) = File(folder, "$id.jpg")

    /** Copies a chosen picture into the app, upright. Null when it can't be read. */
    suspend fun import(uri: Uri, now: Long): AthletePhoto? = withContext(Dispatchers.IO) {
        runCatching {
            val upright = read(uri) ?: return@withContext null
            folder.mkdirs()
            val part = File(folder, "$now.part")
            part.outputStream().use { check(upright.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
            check(part.renameTo(file(now)))
            shown = now to upright
            AthletePhoto(now, upright.width, upright.height, face(upright))
        }.onFailure { android.util.Log.w("PhotoStore", "The picture could not be read", it) }.getOrNull()
    }

    suspend fun load(photo: AthletePhoto): Bitmap? = withContext(Dispatchers.IO) {
        shown?.takeIf { it.first == photo.id }?.second
            ?: runCatching { BitmapFactory.decodeFile(file(photo.id).path) }.getOrNull()?.also { shown = photo.id to it }
    }

    /** Removes every photo but this one. */
    suspend fun keepOnly(id: Long?) = withContext(Dispatchers.IO) {
        if (shown?.first != id) shown = null
        folder.listFiles().orEmpty().forEach { if (it.name != "$id.jpg") it.delete() }
    }

    private fun read(uri: Uri): Bitmap? {
        fun open() = context.contentResolver.openInputStream(uri)
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, size) }
        if (size.outWidth <= 0 || size.outHeight <= 0) return null
        val options = BitmapFactory.Options()
        while (max(size.outWidth, size.outHeight) / (options.inSampleSize.coerceAtLeast(1) * 2) >= LONGEST) options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
        val raw = open()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val turn = Matrix()
        val scale = LONGEST / max(raw.width, raw.height).toFloat()
        if (scale < 1f) turn.postScale(scale, scale)
        when (runCatching { open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrNull()) {
            2 -> turn.postScale(-1f, 1f)
            3 -> turn.postRotate(180f)
            4 -> turn.postScale(1f, -1f)
            5 -> { turn.postRotate(90f); turn.postScale(-1f, 1f) }
            6 -> turn.postRotate(90f)
            7 -> { turn.postRotate(270f); turn.postScale(-1f, 1f) }
            8 -> turn.postRotate(270f)
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, turn, true)
    }

    /** The biggest face. Android's own detector sees faces from the front; small and large copies find near and far ones. */
    private fun face(photo: Bitmap): PhotoFace? = listOf(480, 960, 240).firstNotNullOfOrNull { width ->
        runCatching {
            val w = width / 2 * 2
            val h = (photo.height * w.toFloat() / photo.width).roundToInt().coerceAtLeast(1)
            val small = Bitmap.createScaledBitmap(photo, w, h, true).copy(Bitmap.Config.RGB_565, false)
            val found = arrayOfNulls<FaceDetector.Face>(5)
            FaceDetector(w, h, found.size).findFaces(small, found)
            found.filterNotNull().filter { it.confidence() >= 0.4f }.maxByOrNull { it.eyesDistance() }?.let { f ->
                val middle = PointF().also { f.getMidPoint(it) }
                val k = photo.width / w.toFloat()
                PhotoFace(middle.x * k, middle.y * k, f.eyesDistance() * k)
            }
        }.getOrNull()
    }

    private companion object {
        const val LONGEST = 1600
    }
}
