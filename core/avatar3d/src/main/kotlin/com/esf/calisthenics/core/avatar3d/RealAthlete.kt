package com.esf.calisthenics.core.avatar3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.esf.calisthenics.core.domain.avatar.AthleteAssembler
import com.esf.calisthenics.core.domain.avatar.AthleteParts
import com.esf.calisthenics.core.domain.avatar.AvatarPose
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.avatar.LookEngine
import com.esf.calisthenics.core.domain.avatar.SkinPainter
import com.esf.calisthenics.core.model.AthleteLook
import java.lang.ref.SoftReference
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.stream.IntStream

/**
 * The model and pictures of one realistic athlete, ready for the 3D engine. Making them is plain computing, so
 * [prepare] can run off the main thread ahead of time; the last few athletes are kept.
 */
internal class RealAthlete private constructor(
    private val glb: ByteArray,
    /** By material name. */
    val pictures: Map<String, Bitmap>,
    /** Linear colour that the picture of a material is multiplied with. */
    val tints: Map<String, FloatArray>,
    /** Pores and lines of the face, and how much each part of it shines. The same for all men and for all women. */
    val pores: Bitmap,
    val shine: Bitmap,
) {
    fun model(): ByteBuffer = ByteBuffer.allocateDirect(glb.size).order(ByteOrder.nativeOrder()).put(glb).apply { rewind() }

    private data class Key(val look: AthleteLook, val female: Boolean, val hair: Int, val beard: Int, val grey: Float)

    private class Skin(val body: Bitmap, val face: Bitmap)

    companion object {
        private const val DIR = "athlete/look"
        /** About 12 MB each. */
        private val ready = LruCache<Key, RealAthlete>(3)
        private val relief = HashMap<String, SoftReference<Bitmap>>()
        private val skins = LruCache<Key, Skin>(3)
        private val parts = HashMap<Boolean, SoftReference<AthleteParts>>()

        /** One at a time, so that a screen that asks while it is still being prepared waits instead of doing it twice. */
        @Synchronized
        fun prepare(context: Context, s: AvatarSpec): RealAthlete {
            val look = if (s.pose == AvatarPose.STANDING) s.look else LookEngine.tiedUp(s.look)
            val female = LookEngine.isFemale(s.prefs, s.seed)
            val key = Key(look, female, LookEngine.hairRgb(look, s.shape.grey), LookEngine.beardRgb(look, s.shape.grey), s.shape.grey)
            return ready.get(key) ?: make(context, key).also { ready.put(key, it) }
        }

        private fun make(context: Context, k: Key): RealAthlete {
            val sex = if (k.female) "female" else "male"
            val p = parts[k.female]?.get() ?: AthleteParts(context.assets.open("$DIR/parts_$sex.bin").use { it.readBytes() })
                .also { parts[k.female] = SoftReference(it) }
            val look = k.look
            val hair = AthleteAssembler.hairPart(look)
            // Clothes change more often than skin, which takes the longest to paint.
            val skinKey = k.copy(look = AthleteLook(face = look.face, skin = look.skin, hair = look.hair, beard = look.beard, head = look.head))
            val painted = skins.get(skinKey) ?: Skin(skin(context, k, sex), face(context, k, sex)).also { skins.put(skinKey, it) }
            fun strands(name: String) = decode(context, "$name.webp", straightAlpha = true)
            return RealAthlete(
                AthleteAssembler(p).build(look, k.female),
                listOfNotNull(
                    AthleteAssembler.BODY to painted.body,
                    AthleteAssembler.FACE to painted.face,
                    AthleteAssembler.EYES to decode(context, "eye_${look.eyes.file}.jpg"),
                    AthleteAssembler.BROWS to strands(AthleteAssembler.browPart(look)),
                    AthleteAssembler.LASHES to strands(AthleteAssembler.lashPart(k.female)),
                    hair?.let { AthleteAssembler.HAIR to strands(it) },
                    (AthleteAssembler.CROP to crop).takeIf { AthleteAssembler.hasCrop(look) },
                ).toMap(),
                mapOf(
                    AthleteAssembler.CROP to AthleteAssembler.tint(LookEngine.rootsRgb(look, k.grey), AthleteAssembler.CROP_GAIN),
                    AthleteAssembler.HAIR to AthleteAssembler.tint(k.hair, AthleteAssembler.HAIR_GAIN),
                    AthleteAssembler.BROWS to AthleteAssembler.tint(k.beard, AthleteAssembler.BROW_GAIN),
                    AthleteAssembler.LASHES to floatArrayOf(0.02f, 0.02f, 0.02f),
                ),
                relief(context, "facenormal_$sex.jpg"), relief(context, "facerough_$sex.jpg"),
            )
        }

        private fun skin(context: Context, k: Key, sex: String): Bitmap {
            val tone = LookEngine.skins[k.look.skin.coerceIn(LookEngine.skins.indices)]
            fun photo(name: String, used: Float) = if (used > 0f) pixels(decode(context, "skin_${name}_$sex.jpg")) else null
            val skins = listOf(photo("african", tone.african), photo("asian", tone.asian), photo("caucasian", tone.caucasian))
            val size = skins.firstNotNullOf { it }
            val hair = pixels(decode(context, "hairmask_$sex.jpg")); val beard = pixels(decode(context, "beardmask_$sex.jpg"))
            val px = IntArray(size.w * size.h)
            inStrips(size.h) { SkinPainter.paint(it, px, skins, tone, hair, beard, k.look, LookEngine.rootsRgb(k.look, k.grey), k.beard) }
            return Bitmap.createBitmap(px, size.w, size.h, Bitmap.Config.ARGB_8888)
        }

        private const val FACE_PIXELS = 1024

        private fun face(context: Context, k: Key, sex: String): Bitmap {
            val tone = LookEngine.skins[k.look.skin.coerceIn(LookEngine.skins.indices)]
            fun photo(name: String, used: Float) = if (used > 0f) pixels(decode(context, "face_${name}_$sex.jpg")) else null
            val skins = listOf(photo("african", tone.african), photo("asian", tone.asian), photo("caucasian", tone.caucasian))
            val marks = pixels(decode(context, "facemask_$sex.jpg"))
            val hair = pixels(decode(context, "hairmask_$sex.jpg")); val beard = pixels(decode(context, "beardmask_$sex.jpg"))
            val px = IntArray(FACE_PIXELS * FACE_PIXELS)
            inStrips(FACE_PIXELS) {
                SkinPainter.paintFace(FACE_PIXELS, it, px, skins, marks, tone, hair, beard, k.look, k.female, LookEngine.rootsRgb(k.look, k.grey), k.beard)
            }
            return Bitmap.createBitmap(px, FACE_PIXELS, FACE_PIXELS, Bitmap.Config.ARGB_8888)
        }

        private const val CROP_PIXELS = 512

        /** The strands of short hair, the same for everyone. */
        private val crop: Bitmap by lazy {
            // Not see-through to Android: the materials expect the colours as they are.
            Bitmap.createBitmap(CROP_PIXELS, CROP_PIXELS, Bitmap.Config.ARGB_8888).apply {
                isPremultiplied = false
                setPixels(SkinPainter.strands(CROP_PIXELS), 0, CROP_PIXELS, 0, 0, CROP_PIXELS, CROP_PIXELS)
            }
        }

        /** Painting is the slowest step, so all processor cores share it. */
        private fun inStrips(rows: Int, paint: (IntRange) -> Unit) {
            val strips = 8
            IntStream.range(0, strips).parallel().forEach { i -> paint(rows * i / strips until rows * (i + 1) / strips) }
        }

        private fun relief(context: Context, file: String): Bitmap =
            relief[file]?.get() ?: decode(context, file).also { relief[file] = SoftReference(it) }

        private fun pixels(b: Bitmap): SkinPainter.Picture {
            val px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            return SkinPainter.Picture(b.width, b.height, px).also { b.recycle() }
        }

        /** [straightAlpha]: colours are kept as they are where the picture is see-through, which the materials expect. */
        private fun decode(context: Context, file: String, straightAlpha: Boolean = false): Bitmap {
            val o = BitmapFactory.Options().apply { inPremultiplied = !straightAlpha }
            return context.assets.open("$DIR/$file").use { BitmapFactory.decodeStream(it, null, o) } ?: error("Can't read $file")
        }
    }
}
