package com.esf.calisthenics.core.avatar3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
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
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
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

    /** The slow parts, for [AthleteFile]. */
    fun kept() = AthleteFile.Kept(glb, pictures.getValue(AthleteAssembler.BODY), pictures.getValue(AthleteAssembler.FACE), pictures[AthleteAssembler.CROP])

    private data class Key(val look: AthleteLook, val female: Boolean, val hair: Int, val beard: Int, val grey: Float)

    private class Skin(val body: Bitmap, val face: Bitmap)

    /** Skin before hair and beard grow on it, [width] pixels wide for the body, and the pictures that say where they grow. */
    private class Bare(
        val tone: Int, val number: Int, val female: Boolean, val body: IntArray, val width: Int, val face: IntArray,
        val hair: SkinPainter.Picture, val beard: SkinPainter.Picture,
    )

    companion object {
        private const val DIR = "athlete/look"
        /** About 20 MB each. */
        private val ready = LruCache<Key, RealAthlete>(3)
        private val relief = ConcurrentHashMap<String, SoftReference<Bitmap>>()
        private val skins = LruCache<Key, Skin>(3)
        /** The last one, 10 MB: another haircut or beard is then painted in a fraction of the time. */
        private var bare = SoftReference<Bare>(null)
        private val parts = HashMap<Boolean, SoftReference<AthleteParts>>()

        /**
         * One at a time, so that a screen that asks while it is still being prepared waits instead of doing it twice.
         * An athlete who is ready comes at once, also while another one is being painted: the main thread asks too.
         */
        fun prepare(context: Context, s: AvatarSpec): RealAthlete {
            val key = key(s)
            return ready.get(key) ?: synchronized(this) { ready.get(key) ?: make(context, key, null).also { ready.put(key, it) } }
        }

        /** Like [prepare], but takes what [keep] left on the phone. */
        @Synchronized
        fun restore(context: Context, s: AvatarSpec) {
            val key = key(s)
            if (ready.get(key) != null) return
            ready.put(key, make(context, key, AthleteFile.read(context, key.toString())))
        }

        /** Gets what every look of this athlete has in common, before the first one is chosen. */
        @Synchronized
        fun startEditing(context: Context, s: AvatarSpec) {
            val key = key(s)
            parts(context, key.female)
            bare(context, key)
        }

        /** Keeps the painted athlete for the next time the app opens. Only for the athlete of this phone: it takes about 15 MB. */
        fun keep(context: Context, s: AvatarSpec) {
            val key = key(s)
            // Without [Synchronized], because writing must not hold up a screen. The cache has its own lock.
            if (AthleteFile.has(context, key.toString())) return
            ready.get(key)?.let { AthleteFile.write(context, key.toString(), it.kept()) }
        }

        private fun key(s: AvatarSpec): Key {
            val look = if (s.pose == AvatarPose.STANDING) s.look else LookEngine.tiedUp(s.look)
            val female = LookEngine.isFemale(s.prefs, s.seed)
            return Key(look, female, LookEngine.hairRgb(look, s.shape.grey), LookEngine.beardRgb(look, s.shape.grey), s.shape.grey)
        }

        /** The model is put together and the pictures are read while the skin is painted. */
        private fun make(context: Context, k: Key, kept: AthleteFile.Kept?): RealAthlete {
            val startedAt = SystemClock.elapsedRealtime()
            val sex = if (k.female) "female" else "male"
            val look = k.look
            val glb = later { kept?.glb ?: AthleteAssembler(parts(context, k.female)).build(look, k.female) }
            val hair = AthleteAssembler.hairPart(look)
            // Clothes change more often than skin, which takes the longest to paint.
            val skinKey = k.copy(look = AthleteLook(face = look.face, skin = look.skin, hair = look.hair, beard = look.beard, head = look.head))
            fun strands(name: String) = later { decode(context, "$name.webp", straightAlpha = true) }
            val eyes = later { decode(context, "eye_${look.eyes.file}.jpg") }
            val brows = strands(AthleteAssembler.browPart(look))
            val lashes = strands(AthleteAssembler.lashPart(k.female))
            val hairs = hair?.let(::strands)
            val crops = if (AthleteAssembler.hasCrop(look)) later { kept?.crop ?: crop } else null
            val pores = later { relief(context, "facenormal_$sex.jpg") }
            val shine = later { relief(context, "facerough_$sex.jpg") }
            val painted = kept?.let { Skin(it.body, it.face) } ?: skins.get(skinKey) ?: skin(context, k)
            skins.put(skinKey, painted)
            val paintedAfter = SystemClock.elapsedRealtime() - startedAt
            return RealAthlete(
                glb.join(),
                listOfNotNull(
                    AthleteAssembler.BODY to painted.body,
                    AthleteAssembler.FACE to painted.face,
                    AthleteAssembler.EYES to eyes.join(),
                    AthleteAssembler.BROWS to brows.join(),
                    AthleteAssembler.LASHES to lashes.join(),
                    hairs?.let { AthleteAssembler.HAIR to it.join() },
                    crops?.let { AthleteAssembler.CROP to it.join() },
                ).toMap(),
                mapOf(
                    AthleteAssembler.CROP to AthleteAssembler.tint(LookEngine.rootsRgb(look, k.grey), AthleteAssembler.CROP_GAIN),
                    AthleteAssembler.HAIR to AthleteAssembler.tint(k.hair, AthleteAssembler.HAIR_GAIN),
                    AthleteAssembler.BROWS to AthleteAssembler.tint(k.beard, AthleteAssembler.BROW_GAIN),
                    AthleteAssembler.LASHES to floatArrayOf(0.02f, 0.02f, 0.02f),
                ),
                pores.join(), shine.join(),
            ).also {
                val how = if (kept != null) "read" else "painted"
                Log.i("Avatar3D", "Skin $how in $paintedAfter ms, model and pictures ready after ${SystemClock.elapsedRealtime() - startedAt} ms")
            }
        }

        private fun <T> later(make: () -> T): CompletableFuture<T> = CompletableFuture.supplyAsync(make)

        private fun parts(context: Context, female: Boolean): AthleteParts = parts[female]?.get()
            ?: AthleteParts(context.assets.open("$DIR/parts_${if (female) "female" else "male"}.bin").use { it.readBytes() }).also { parts[female] = SoftReference(it) }

        private fun skin(context: Context, k: Key): Skin {
            val b = bare(context, k)
            val roots = LookEngine.rootsRgb(k.look, k.grey)
            fun picture(size: Int, paint: (IntRange, IntArray) -> Unit): Bitmap {
                val px = IntArray(size * size)
                inStrips(size) { paint(it, px) }
                return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
            }
            return Skin(
                picture(b.width) { rows, px -> SkinPainter.paintHair(b.width, rows, px, b.body, b.hair, b.beard, k.look, roots, k.beard) },
                picture(FACE_PIXELS) { rows, px -> SkinPainter.paintFaceHair(FACE_PIXELS, rows, px, b.face, b.hair, b.beard, k.look, roots, k.beard) },
            )
        }

        private const val FACE_PIXELS = 1024

        private fun bare(context: Context, k: Key): Bare {
            bare.get()?.let { if (it.tone == k.look.skin && it.number == k.look.face && it.female == k.female) return it }
            val sex = if (k.female) "female" else "male"
            val tone = LookEngine.skins[k.look.skin.coerceIn(LookEngine.skins.indices)]
            fun picture(name: String) = pixels(decode(context, "${name}_$sex.jpg"))
            fun photos(of: String) = listOf("african" to tone.african, "asian" to tone.asian, "caucasian" to tone.caucasian)
                .map { (skin, used) -> if (used > 0f) picture("${of}_$skin") else null }
            val skins = photos("skin")
            val width = skins.firstNotNullOf { it }.w
            val body = IntArray(width * width)
            inStrips(width) { SkinPainter.paint(it, body, skins, tone) }
            val close = photos("face"); val marks = picture("facemask")
            val face = IntArray(FACE_PIXELS * FACE_PIXELS)
            inStrips(FACE_PIXELS) { SkinPainter.paintFace(FACE_PIXELS, it, face, close, marks, tone, k.look, k.female) }
            return Bare(k.look.skin, k.look.face, k.female, body, width, face, picture("hairmask"), picture("beardmask")).also { bare = SoftReference(it) }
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
