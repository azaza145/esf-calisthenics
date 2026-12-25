package com.esf.calisthenics.core.domain.avatar

import com.esf.calisthenics.core.model.AthleteLook
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.Beard
import com.esf.calisthenics.core.model.Bottom
import com.esf.calisthenics.core.model.EyeColor
import com.esf.calisthenics.core.model.HairCut
import com.esf.calisthenics.core.model.Headwear
import com.esf.calisthenics.core.model.Presentation
import com.esf.calisthenics.core.model.Top
import kotlin.random.Random

/** One skin tone: how much of each of the three photographed skins, and how light. */
data class SkinTone(val african: Float, val asian: Float, val caucasian: Float, val light: Float, /** For swatches. */ val rgb: Int)

/** Makes looks: one number in, one complete athlete out. The same number always gives the same athlete. */
object LookEngine {
    /** From dark to fair. */
    val skins = listOf(
        SkinTone(1f, 0f, 0f, 0.78f, 0x4A2E20), SkinTone(1f, 0f, 0f, 1f, 0x633F2C), SkinTone(0.85f, 0.15f, 0f, 1.12f, 0x7B5038),
        SkinTone(0.6f, 0.2f, 0.2f, 1.05f, 0x95674B), SkinTone(0.4f, 0.4f, 0.2f, 1f, 0xAA7A5B), SkinTone(0.2f, 0.5f, 0.3f, 0.98f, 0xC2926F),
        SkinTone(0f, 0.7f, 0.3f, 0.92f, 0xD3A584), SkinTone(0f, 1f, 0f, 0.95f, 0xE0B596), SkinTone(0f, 0.2f, 0.8f, 0.91f, 0xE3B59C), SkinTone(0f, 0f, 1f, 0.98f, 0xF0C8B2),
    )

    /** Hair: natural colours first, then dyed ones from [DYED] on. */
    val hairColors = listOf(0x151212, 0x33241A, 0x5C3D27, 0x7D3A1E, 0xA3855C, 0xCFC3AC, 0x8E8E91, 0xB21E1E, 0x244FA8, 0x7A2FC0, 0x167F80, 0xD0608F)
    val hairColorNames = listOf("Black", "Dark brown", "Brown", "Auburn", "Blond", "Platinum", "Grey", "Red", "Blue", "Violet", "Teal", "Pink")
    const val DYED = 7

    /** The first six are the favourite colours of `AvatarPrefs.color`. */
    val clothColors = listOf(
        0xC6F135, 0x29B6F6, 0xFF5470, 0xFFB300, 0xB388FF, 0x26C6A8, 0xF1F1F3, 0x1D1E23, 0xB3232E, 0x24386B,
        0x3E5C46, 0xD9A441, 0x8C8F99, 0x6B4A35, 0xE7D9C3, 0xE06A8C,
    )
    val clothColorNames = listOf(
        "Lime", "Sky blue", "Coral", "Amber", "Violet", "Mint", "White", "Black", "Dark red", "Navy",
        "Forest", "Mustard", "Grey", "Brown", "Sand", "Rose",
    )
    const val WHITE = 6
    const val BLACK = 7
    private val neutrals = listOf(BLACK, BLACK, WHITE, 9, 12, 14)

    private fun <T> Random.pick(vararg o: Pair<T, Double>): T {
        var x = nextDouble() * o.sumOf { it.second }
        for ((v, w) in o) { x -= w; if (x < 0) return v }
        return o.last().first
    }

    /** How the three ancestries mix in the face of [face]. */
    private fun ancestry(face: Int): FloatArray {
        val r = Random(face * 31 + 7)
        val a = FloatArray(3)
        val main = r.nextInt(3)
        val other = r.nextFloat() * 0.45f
        a[main] += 0.95f * (1 - other)
        a[r.nextInt(3)] += 0.95f * other
        return a
    }

    private val traits = listOf(
        "jaw", "narrow", "long", "round", "cheeks", "nose_wide", "nose_long", "nose_snub", "lips", "mouth_wide", "eyes_big", "eyes_tilt", "brow_heavy",
    )

    /** Weights of the face shapes in the parts file, by name. */
    fun face(face: Int, female: Boolean): Map<String, Float> {
        val r = Random(face)
        val a = ancestry(face)
        val w = linkedMapOf("african" to a[0], "asian" to a[1], "caucasian" to a[2])
        traits.shuffled(r).take(4 + r.nextInt(4)).forEach { t ->
            w[t] = (0.2f + 0.55f * r.nextFloat()) * if (t == "brow_heavy") 0.4f else 1f
        }
        // Pairs that pull the face both ways only cancel out or look odd.
        if ("narrow" in w && "jaw" in w) w.remove(if (female) "jaw" else "narrow")
        if ("long" in w) w.remove("round")
        if ("nose_long" in w) w.remove("nose_snub")
        if (female) {
            // Finer features: these four would pull the face back towards the male one.
            listOf("jaw", "brow_heavy", "nose_wide", "nose_long").forEach { t -> w[t]?.let { w[t] = it * 0.35f } }
            w["narrow"] = maxOf(w["narrow"] ?: 0f, 0.3f); w["eyes_big"] = maxOf(w["eyes_big"] ?: 0f, 0.35f)
        } else w["power"] = r.nextFloat() * 0.25f
        return w.filterValues { it > 0f }
    }

    /** Small things of the skin, each 0..1; [lips] is how much of [lipRgb] they take. */
    class Complexion(val freckles: Float, val blush: Float, val lids: Float, val lips: Float, val lipRgb: Int)

    fun complexion(look: AthleteLook, female: Boolean): Complexion {
        val r = Random(look.face * 13 + 5)
        val fair = skins[look.skin.coerceIn(skins.indices)].let { it.caucasian * 0.9f + it.asian * 0.25f }
        val freckles = if (r.nextFloat() < 0.35f) (0.35f + 0.65f * r.nextFloat()) * fair else 0f
        val lips = listOf(0xC98A84, 0xC4767A, 0xB9655F, 0xD08F80)[r.nextInt(4)]
        return Complexion(freckles, (0.4f + 0.6f * r.nextFloat()) * if (female) 1f else 0.5f, if (female) 0.22f + 0.14f * r.nextFloat() else 0.10f, if (female) 0.30f + 0.30f * r.nextFloat() else 0.10f, lips)
    }

    /** A complete, good looking athlete. [favourite] is a colour they always wear. */
    fun random(seed: Int, female: Boolean, favourite: Int? = null): AthleteLook {
        val r = Random(seed * 17 + 3)
        val a = ancestry(seed)
        val dark = a[0] + a[1] > 0.5f
        val skin = ((a[0] * 1f + a[1] * 6.5f + a[2] * 8.2f) / 0.95f + (r.nextFloat() - 0.5f) * 2.4f).toInt().coerceIn(0, skins.lastIndex)
        val hair = if (female) r.pick(
            HairCut.PONYTAIL to 4.0, HairCut.BRAID to 2.5, HairCut.LONG to 3.0, HairCut.BOB to 0.8, HairCut.AFRO to (if (a[0] > 0.5f) 3.0 else 0.2),
            HairCut.TEXTURED to 0.8, HairCut.SLICK to 1.0,
        ) else r.pick(
            HairCut.SHAVED to 1.0, HairCut.BUZZ to 2.0, HairCut.FADE to 3.0, HairCut.TEXTURED to 3.0, HairCut.SLICK to 2.6,
            HairCut.AFRO to (if (a[0] > 0.5f) 3.0 else 0.2), HairCut.PONYTAIL to 0.6, HairCut.LONG to 0.3,
        )
        val hairColor = when {
            r.nextFloat() < 0.07f -> DYED + r.nextInt(hairColors.size - DYED)
            dark -> r.pick(0 to 3.0, 1 to 1.4)
            else -> r.pick(0 to 0.8, 1 to 3.0, 2 to 3.0, 3 to 0.9, 4 to 1.6)
        }
        val top = if (female) r.pick(
            Top.SPORTS_TOP to 3.0, Top.TANK to 2.5, Top.TEE to 1.6, Top.LONG_SLEEVE to 1.4, Top.HOODIE to 1.6, Top.JACKET to 1.0, Top.STRINGER to 0.6,
        ) else r.pick(
            Top.TANK to 1.8, Top.STRINGER to 1.8, Top.TEE to 2.4, Top.HOODIE to 2.0, Top.SLEEVELESS_HOODIE to 1.2, Top.LONG_SLEEVE to 1.0, Top.JACKET to 1.0, Top.NONE to 1.0,
        )
        val bottom = if (female) r.pick(
            Bottom.LEGGINGS to 4.0, Bottom.SHORT_TIGHTS to 1.6, Bottom.JOGGERS to 1.5, Bottom.SHORTS to 1.3, Bottom.SKIRT to 0.9, Bottom.TRACK_PANTS to 0.8,
        ) else r.pick(
            Bottom.SHORTS to 2.6, Bottom.LONG_SHORTS to 1.8, Bottom.LAYERED to 1.6, Bottom.JOGGERS to 2.4, Bottom.TRACK_PANTS to 1.2,
        )
        val main = favourite ?: r.nextInt(clothColors.size)
        // One strong colour with a quiet one: on top, or on the legs.
        val quiet = neutrals[r.nextInt(neutrals.size)].let { if (it == main) (if (main == BLACK) WHITE else BLACK) else it }
        val strongTop = top != Top.NONE && r.nextFloat() < 0.72f
        // A headband disappears under hair that falls over the forehead.
        val band = if (hair in listOf(HairCut.SHAVED, HairCut.BUZZ, HairCut.FADE, HairCut.PONYTAIL, HairCut.SLICK, HairCut.TEXTURED)) 1.5 else 0.0
        val head = if (female) r.pick(Headwear.NONE to 7.0, Headwear.HEADBAND to band, Headwear.HEADSCARF to 1.2)
        else r.pick(Headwear.NONE to 8.0, Headwear.HEADBAND to band)
        return AthleteLook(
            face = seed, skin = skin,
            eyes = if (dark) r.pick(EyeColor.BROWN to 4.0, EyeColor.HAZEL to 1.0) else EyeColor.entries[r.nextInt(EyeColor.entries.size)],
            brows = 1 + r.nextInt(BROWS), hair = hair, hairColor = hairColor,
            beard = if (female) Beard.NONE else r.pick(
                Beard.NONE to 4.0, Beard.STUBBLE to 3.0, Beard.SHORT to 2.5, Beard.FULL to 1.4, Beard.GOATEE to 0.9, Beard.MOUSTACHE to 0.5,
            ),
            top = top, topColor = if (strongTop) main else quiet, bottom = bottom,
            bottomColor = if (strongTop) quiet else main,
            accent = if (bottom == Bottom.LAYERED || bottom == Bottom.SKIRT) BLACK else if (quiet == WHITE || strongTop && quiet == BLACK) main.takeIf { it != quiet } ?: WHITE else WHITE,
            head = head, headColor = if (head == Headwear.HEADSCARF) quiet else main,
            shoes = r.nextFloat() < 0.85f, shoeColor = r.pick(WHITE to 3.0, BLACK to 1.5, main to 2.0),
        )
    }

    /** Someone who just installed the app: a man or a woman with a face of their own, to change as they like. */
    fun newcomer(seed: Int): AvatarPrefs {
        val female = Random(seed).nextBoolean()
        return wear(AvatarEngine.defaultPrefs(seed).copy(presentation = if (female) Presentation.FEM else Presentation.MASC), random(seed, female))
    }

    /** Hair colour as red, green, blue; natural colours turn grey with age, [grey] 0..1, unless they were chosen. */
    fun hairRgb(look: AthleteLook, grey: Float = 0f): Int {
        val c = look.hairColor.coerceIn(hairColors.indices)
        val g = if (c >= DYED || look.keepsColor) 0f else grey.coerceIn(0f, 1f)
        fun ch(s: Int) = (((hairColors[c] shr s) and 0xff) * (1 - g) + ((0xA9ACB2 shr s) and 0xff) * g).toInt()
        return (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** Hair that is painted on the skin. A shaved head only shows its natural shade. */
    fun rootsRgb(look: AthleteLook, grey: Float = 0f): Int = if (look.hair == HairCut.SHAVED) beardRgb(look, grey) else hairRgb(look, grey)

    /** Brows and beard: nobody grows them in a dyed colour. */
    fun beardRgb(look: AthleteLook, grey: Float = 0f): Int =
        hairRgb(if (look.hairColor >= DYED || look.hairColor == 5) look.copy(hairColor = 1) else look, grey)

    /** The chosen look, or one that belongs to this athlete and keeps the tone, hair colour and colour they already have. */
    fun of(prefs: AvatarPrefs, seed: Int): AthleteLook = prefs.look
        ?: random(seed, isFemale(prefs, seed), prefs.color.coerceIn(0, 5)).copy(skin = OLD_SKINS[prefs.skin.coerceIn(0, 4)])

    fun isFemale(prefs: AvatarPrefs, seed: Int): Boolean = when (prefs.presentation) {
        Presentation.FEM -> true
        Presentation.MASC -> false
        // With a chosen look the athlete stays the same, also when their id is only made after the registration.
        Presentation.NEUTRAL -> (prefs.look?.face ?: seed).mod(2) == 1
    }

    /** Ready-made athletes to start from; `gallery/<name>.webp` shows them, drawn by tools/makehuman/looks/preview/gallery.sh. */
    class Starter(val seed: Int, val female: Boolean) {
        val name get() = (if (female) "w" else "m") + seed
        val look get() = random(seed, female)
    }

    val gallery: List<Starter> = listOf(203, 207, 208, 210, 211, 212, 213, 217, 219, 284, 229, 230)
        .zip(listOf(202, 203, 205, 207, 211, 212, 213, 216, 218, 223, 227, 221))
        .flatMap { (w, m) -> listOf(Starter(w, true), Starter(m, false)) }

    /** [prefs] with this look, and with the closest choices for the 2D and anime athletes, which have fewer. */
    fun wear(prefs: AvatarPrefs, look: AthleteLook): AvatarPrefs = prefs.copy(
        look = look,
        skin = OLD_SKINS.indices.minBy { kotlin.math.abs(OLD_SKINS[it] - look.skin) },
        color = listOf(look.topColor, look.bottomColor, look.accent).firstOrNull { it < 6 } ?: prefs.color,
        hair = simpleHair(look.hair),
        anime = false,
    )

    /** The athlete ready to train: long hair is tied up, as it can't fall to the floor when they are upside down. */
    fun tiedUp(look: AthleteLook): AthleteLook = if (look.hair in FALLS) look.copy(hair = HairCut.BUN) else look

    private val FALLS = setOf(HairCut.PONYTAIL, HairCut.BRAID, HairCut.LONG)

    /** The hair of the 2D athlete that comes closest. */
    fun simpleHair(cut: HairCut): Int = when (cut) {
        HairCut.SHAVED, HairCut.BUZZ, HairCut.FADE -> 0
        HairCut.TEXTURED, HairCut.SLICK, HairCut.AFRO -> 1
        HairCut.LONG, HairCut.BOB -> 2
        HairCut.PONYTAIL, HairCut.BRAID, HairCut.BUN -> 3
    }

    const val BROWS = 12
    /** Tones that stand for the five of `AvatarPrefs.skin`, which go from fair to dark. */
    private val OLD_SKINS = listOf(9, 7, 5, 2, 0)
}
