package com.esf.calisthenics.core.domain.avatar

import com.esf.calisthenics.core.model.AthleteLook
import com.esf.calisthenics.core.model.AthletePhoto
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.Beard
import com.esf.calisthenics.core.model.HairCut
import com.esf.calisthenics.core.model.Presentation
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Two colours read from the athlete's own photo: the skin and the hair, as the closest ones the 3D athlete can have. Null: not to be
 * seen well enough, so the athlete chooses. It measures no face and keeps nothing but the two numbers. Light and the camera change
 * colours, so this is a first guess to correct, never a statement about somebody.
 */
data class PhotoColors(val skin: Int?, val hair: Int?) {
    companion object {
        /** Below this distance in pixels the eyes are too close together: a cheek is only a few pixels. */
        private const val MIN_EYES = 14f

        /** [rgb] gives the colour of a pixel of the photo, 0xRRGGBB. */
        fun read(photo: AthletePhoto, rgb: (Int, Int) -> Int): PhotoColors? {
            val f = photo.face ?: return null
            if (f.eyes < MIN_EYES) return null
            /** The pixels of a small square, [dx] and [dy] eye distances from the point between the eyes. */
            fun patch(dx: Float, dy: Float, half: Float = 0.1f): List<Lab> = buildList {
                for (j in -3..3) for (i in -3..3) {
                    val x = (f.x + f.eyes * (dx + half * i / 3)).roundToInt(); val y = (f.y + f.eyes * (dy + half * j / 3)).roundToInt()
                    if (x in 0 until photo.width && y in 0 until photo.height) add(Lab.of(rgb(x, y)))
                }
            }
            // Cheeks beside the nose and the forehead. A beard, a fringe or a shadow can cover one of them, so the middle of all places counts.
            val places = listOf(patch(-0.55f, 0.55f), patch(0.55f, 0.55f), patch(-0.2f, -0.55f), patch(0.2f, -0.55f), patch(0f, 0.45f)).filter { it.size >= 20 }.map(::middle)
            if (places.size < 3) return null
            val face = middle(places)
            // A black and white photo, or coloured light: nothing human has these hues.
            val skin = face.takeIf { it.chroma > 6 && it.a > -2 && it.b > 1 && it.l in 12f..96f }
                ?.let { s -> LookEngine.skins.indices.minBy { s.away(Lab.of(LookEngine.skins[it].rgb), light = 0.8f) } }

            // The hair from the hairline to the crown. What looks like the face is skin, what looks like the wall behind is the wall.
            val wall = listOf(patch(-1.9f, -2.3f), patch(1.9f, -2.3f), patch(0f, -2.9f)).filter { it.size >= 20 }.map(::middle)
            val tops = listOf(-0.6f, -0.3f, 0f, 0.3f, 0.6f).flatMap { x -> listOf(-1.25f, -1.45f, -1.65f).map { y -> patch(x, y) } }.filter { it.size >= 20 }.map(::middle)
            val hairy = tops.filter { h -> h.away(face) > 13 && wall.none { it.away(h) < 5 } }
            val hair = if (skin == null || tops.isEmpty() || hairy.size < tops.size * 0.25f) null else middle(hairy).let { h ->
                LookEngine.hairColors.indices.minBy { h.away(Lab.of(LookEngine.hairColors[it]), light = 0.8f) }
            }
            return if (skin == null && hair == null) null else PhotoColors(skin, hair)
        }

        private fun middle(all: List<Lab>): Lab {
            fun mid(v: List<Float>) = v.sorted()[v.size / 2]
            return Lab(mid(all.map { it.l }), mid(all.map { it.a }), mid(all.map { it.b }))
        }

        /** The athlete they have, in the colours they chose here. Face, clothes and body stay. */
        fun wear(prefs: AvatarPrefs, look: AthleteLook, female: Boolean, skin: Int, hairColor: Int, hair: HairCut, beard: Beard): AvatarPrefs = LookEngine.wear(
            // The face number alone decided until now: written down, so that a new look never changes who they are.
            if (prefs.presentation == Presentation.NEUTRAL) prefs.copy(presentation = if (female) Presentation.FEM else Presentation.MASC) else prefs,
            look.copy(skin = skin, hairColor = hairColor, keepsColor = true, hair = hair, beard = beard),
        )
    }

    /** A colour the way the eye sees it: lightness, green to red, blue to yellow. */
    internal class Lab(val l: Float, val a: Float, val b: Float) {
        val chroma: Float get() = sqrt(a * a + b * b)

        /** [light]: how much a difference in brightness counts. */
        fun away(o: Lab, light: Float = 1f): Float = sqrt(((l - o.l) * light).pow(2) + (a - o.a).pow(2) + (b - o.b).pow(2))

        companion object {
            fun of(rgb: Int): Lab {
                fun lin(s: Int): Double { val c = ((rgb shr s) and 0xff) / 255.0; return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
                val r = lin(16); val g = lin(8); val b = lin(0)
                fun f(t: Double) = if (t > 0.008856) t.pow(1 / 3.0) else 7.787 * t + 16 / 116.0
                val x = f((0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.9505); val y = f(0.2126 * r + 0.7152 * g + 0.0722 * b); val z = f((0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.089)
                return Lab((116 * y - 16).toFloat(), (500 * (x - y)).toFloat(), (200 * (y - z)).toFloat())
            }
        }
    }
}
