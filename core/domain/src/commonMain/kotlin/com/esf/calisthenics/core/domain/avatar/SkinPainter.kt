package com.esf.calisthenics.core.domain.avatar

import com.esf.calisthenics.core.model.AthleteLook
import com.esf.calisthenics.core.model.Beard
import com.esf.calisthenics.core.model.HairCut
import com.esf.calisthenics.core.model.Headwear
import kotlin.math.floor

/** Mixes the picture of the skin with tone, short hair and beard. Works on plain ARGB pixels, so it is tested off the phone. */
object SkinPainter {
    /** A picture of [w] x [h] ARGB pixels. */
    class Picture(val w: Int, val h: Int, val px: IntArray)

    /**
     * The skin of the whole body without hair: fills the [rows] of [out], a picture as large as the skins, so that it can be
     * painted in parts at the same time. [paintHair] comes after it.
     *
     * @param skins the African, Asian and Caucasian photo skins; null for one that [tone] does not use
     */
    fun paint(rows: IntRange, out: IntArray, skins: List<Picture?>, tone: SkinTone) {
        val part = floatArrayOf(tone.african, tone.asian, tone.caucasian)
        val used = part.indices.filter { part[it] > 0f && skins[it] != null }
        val photos = used.map { skins[it]!!.px }
        val w = skins[used.first()]!!.w
        val total = used.sumOf { part[it].toDouble() }.toFloat()
        val gain = gain(tone)
        for (i in rows.first * w until (rows.last + 1) * w) {
            var argb = 0xff
            for (ch in 0..2) {
                val s = 16 - 8 * ch
                var v = 0f
                for (u in used.indices) v += c(photos[u][i], s) * part[used[u]]
                argb = (argb shl 8) or level(v / total * gain[ch])
            }
            out[i] = argb
        }
    }

    /**
     * Short hair and beard on the skin that [paint] made: fills the [rows] of [out] from [skin], both [size] pixels wide and high.
     *
     * @param hair red: scalp, green: scalp of a fade, blue: beard
     * @param beard red: goatee, green: moustache
     */
    fun paintHair(size: Int, rows: IntRange, out: IntArray, skin: IntArray, hair: Picture, beard: Picture, look: AthleteLook, hairRgb: Int, beardRgb: Int) {
        for (y in rows) for (x in 0 until size) {
            val i = y * size + x
            val a = hair.px[y * hair.h / size * hair.w + x * hair.w / size]
            val b = beard.px[y * beard.h / size * beard.w + x * beard.w / size]
            val scalp = roots(look, c(a, 16), c(a, 8))
            val face = growth(look.beard, c(a, 0), c(b, 16), c(b, 8))
            out[i] = if (scalp + face <= 0f) skin[i] else {
                val hairs = smooth(x / 1.9f, y / 1.3f)
                grown(skin[i], single(scalp, 0.35f + 0.3f * hairs), hairRgb, 0.65f + 0.8f * hairs, single(face, 0.35f + 0.3f * hairs), beardRgb, 0.65f + 0.9f * hairs)
            }
        }
    }

    /**
     * The front of the face, [size] pixels wide, with freckles and natural lips but without hair. It can be painted in
     * parts at the same time: only the rows of [rows] are filled in [out]. [paintFaceHair] comes after it.
     *
     * @param skins close-up photos, like [paint]
     * @param marks red: lips, green: lid edges, blue: nose and cheeks
     */
    fun paintFace(size: Int, rows: IntRange, out: IntArray, skins: List<Picture?>, marks: Picture, tone: SkinTone, look: AthleteLook, female: Boolean) {
        val part = floatArrayOf(tone.african, tone.asian, tone.caucasian)
        val used = part.indices.filter { part[it] > 0f && skins[it] != null }
        val total = used.sumOf { part[it].toDouble() }.toFloat()
        val gain = gain(tone)
        val detail = LookEngine.complexion(look, female)
        val skin = FloatArray(3); val one = FloatArray(3); val m = FloatArray(3)
        for (y in rows) for (x in 0 until size) {
            val u = (x + 0.5f) / size; val v = (y + 0.5f) / size
            skin.fill(0f)
            for (i in used) { skins[i]!!.at(u, v, one); for (k in 0..2) skin[k] += one[k] * part[i] / total * gain[k] }
            marks.at(u, v, m)
            // Skin is never one flat colour.
            val patch = 1f + 0.05f * (smooth(x / 46f, y / 46f) - 0.5f) + 0.045f * (smooth(x / 2.6f, y / 2.6f) - 0.5f)
            val spot = freckle(x, y) * detail.freckles * (m[2] * 1.2f).coerceAtMost(1f)
            val blush = m[2] * detail.blush
            val lid = m[1] * detail.lids
            var argb = 0xff
            for (k in 0..2) {
                skin[k] *= patch * (1f - spot * FRECKLE[k]) * (1f + blush * BLUSH[k]) * (1f - lid)
                val lip = m[0] * detail.lips
                skin[k] = skin[k] * (1 - lip) + skin[k] * ((detail.lipRgb shr (16 - 8 * k)) and 0xff) / 255f * 1.5f * lip
                argb = (argb shl 8) or level(skin[k])
            }
            out[y * size + x] = argb
        }
    }

    /** Single hairs on the face that [paintFace] made. [hair] and [beard] as in [paintHair]. */
    fun paintFaceHair(size: Int, rows: IntRange, out: IntArray, skin: IntArray, hair: Picture, beard: Picture, look: AthleteLook, hairRgb: Int, beardRgb: Int) {
        val h = FloatArray(3); val b = FloatArray(3)
        for (y in rows) for (x in 0 until size) {
            val i = y * size + x
            val u = FACE_X + (x + 0.5f) / size * FACE_SIZE; val v = FACE_Y + (y + 0.5f) / size * FACE_SIZE
            hair.at(u, v, h)
            beard.at(u, v, b)
            // Hair grows back from the forehead, the beard down.
            val scalp = roots(look, h[0], h[1])
            val chin = growth(look.beard, h[2], b[0], b[1])
            out[i] = if (scalp + chin <= 0f) skin[i] else {
                val strand = smooth(x / 10f + 5f + y / 60f, y / 1.6f)
                grown(skin[i], single(scalp, strand), hairRgb, 0.65f + 0.8f * strand, single(chin, smooth(x / 13f + 40f - y / 60f, y / 1.9f)), beardRgb, 0.65f + 0.9f * strand)
            }
        }
    }

    /** [skin] with [scalp] of the hair colour over it, then [chin] of the beard colour, each made lighter or darker. */
    private fun grown(skin: Int, scalp: Float, hairRgb: Int, hairLight: Float, chin: Float, beardRgb: Int, beardLight: Float): Int {
        var argb = 0xff
        for (k in 0..2) {
            val s = 16 - 8 * k
            val v = c(skin, s) * (1 - scalp) + c(hairRgb, s) * hairLight * scalp
            argb = (argb shl 8) or level(v * (1 - chin) + c(beardRgb, s) * beardLight * chin)
        }
        return argb
    }

    /**
     * Short hair seen from above, a tile of [size] x [size] pixels that repeats: how high each strand reaches is in alpha,
     * its lightness in the colour.
     */
    fun strands(size: Int): IntArray {
        val cells = size / 7
        val out = IntArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            val u = (x + 0.5f) / size * cells; val v = (y + 0.5f) / size * cells
            var high = 0f; var tone = 0.7f
            for (dy in -1..1) for (dx in -1..1) {
                val cx = floor(u).toInt() + dx; val cy = floor(v).toInt() + dy
                val gx = (cx + cells) % cells; val gy = (cy + cells) % cells
                val px = cx + 0.15f + 0.7f * grain(gx, gy) - u; val py = cy + 0.15f + 0.7f * grain(gx + 311, gy) - v
                val tall = 0.55f + 0.45f * grain(gx, gy + 173)
                val h = tall * (1f - (px * px + py * py) / 0.62f)
                if (h > high) { high = h; tone = 0.55f + 0.45f * grain(gx + 97, gy + 59) }
            }
            val c = (tone * 255).toInt()
            out[y * size + x] = ((high.coerceIn(0f, 1f) * 255).toInt() shl 24) or (c shl 16) or (c shl 8) or c
        }
        return out
    }

    /** Where the close-up lies on the picture of the whole skin; the same numbers as in tools/makehuman/face.py. */
    private const val FACE_X = 780f / 1024
    private const val FACE_Y = 408f / 1024
    private const val FACE_SIZE = 244f / 1024
    private val FRECKLE = floatArrayOf(0.22f, 0.36f, 0.44f)
    private val BLUSH = floatArrayOf(0.05f, -0.10f, -0.08f)

    /** Darker skins are a little warmer than lighter ones. */
    private fun gain(tone: SkinTone) = (1f - tone.light).let { floatArrayOf(tone.light, tone.light * (1f + 0.15f * it), tone.light * (1f + 0.35f * it)) }

    private fun roots(look: AthleteLook, whole: Float, fade: Float) = if (look.head == Headwear.HEADSCARF) 0f else when (look.hair) {
        HairCut.SHAVED -> whole * 0.10f
        HairCut.BUZZ -> whole * 0.80f
        HairCut.FADE -> fade
        else -> whole * 0.90f
    }

    private fun growth(style: Beard, edge: Float, goatee: Float, lip: Float) = when (style) {
        Beard.NONE -> 0f
        Beard.STUBBLE -> maxOf(edge, lip) * 0.30f
        Beard.SHORT -> maxOf(edge * 0.72f, lip * 0.75f)
        Beard.FULL -> maxOf(edge, lip)
        Beard.GOATEE -> goatee * 0.95f + edge * 0.12f
        Beard.MOUSTACHE -> lip + edge * 0.10f
    }

    /** Single hairs where there are few, a closed surface where there are many. */
    private fun single(amount: Float, strand: Float): Float {
        val t = ((amount * 1.25f - strand * 0.85f) / 0.35f).coerceIn(0f, 1f)
        return (amount * 0.45f + 0.55f * t * t * (3 - 2 * t) * amount.coerceAtMost(0.5f) * 2f).coerceIn(0f, 0.97f)
    }

    /** Colour at [u], [v] between the pixels. */
    private fun Picture.at(u: Float, v: Float, to: FloatArray) {
        val x = (u * w - 0.5f).coerceIn(0f, w - 1.001f); val y = (v * h - 0.5f).coerceIn(0f, h - 1.001f)
        val x0 = x.toInt(); val y0 = y.toInt(); val fx = x - x0; val fy = y - y0
        val a = px[y0 * w + x0]; val b = px[y0 * w + x0 + 1]; val c = px[(y0 + 1) * w + x0]; val d = px[(y0 + 1) * w + x0 + 1]
        for (k in 0..2) {
            val s = 16 - 8 * k
            to[k] = (c(a, s) * (1 - fx) + c(b, s) * fx) * (1 - fy) + (c(c, s) * (1 - fx) + c(d, s) * fx) * fy
        }
    }

    /** Soft noise 0..1. */
    private fun smooth(x: Float, y: Float): Float {
        val x0 = floor(x).toInt(); val y0 = floor(y).toInt()
        var fx = x - x0; var fy = y - y0
        fx *= fx * (3 - 2 * fx); fy *= fy * (3 - 2 * fy)
        return (grain(x0, y0) * (1 - fx) + grain(x0 + 1, y0) * fx) * (1 - fy) + (grain(x0, y0 + 1) * (1 - fx) + grain(x0 + 1, y0 + 1) * fx) * fy
    }

    /** One small round spot in some of the cells of a grid. */
    private fun freckle(x: Int, y: Int): Float {
        val cx = x / FRECKLES; val cy = y / FRECKLES
        val r = 1.6f + 3.2f * grain(cx + 7, cy + 3)
        val dx = x % FRECKLES - r - grain(cx, cy) * (FRECKLES - 2 * r); val dy = y % FRECKLES - r - grain(cx + 50, cy) * (FRECKLES - 2 * r)
        return (1.25f - (dx * dx + dy * dy) / (r * r)).coerceIn(0f, 1f) * grain(cx, cy + 90)
    }

    private const val FRECKLES = 15

    private fun c(p: Int, shift: Int) = ((p shr shift) and 0xff) / 255f

    private fun level(v: Float) = (v * 255f + 0.5f).toInt().coerceIn(0, 255)

    /** The same speckle every time: 0..1 for each pixel. */
    private fun grain(x: Int, y: Int): Float {
        var n = x * 374761393 + y * 668265263
        n = (n xor (n ushr 13)) * 1274126177
        return ((n xor (n ushr 16)) and 0xffff) / 65535f
    }

}
