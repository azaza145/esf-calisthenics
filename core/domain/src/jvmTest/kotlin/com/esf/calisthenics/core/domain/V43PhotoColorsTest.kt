package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.LookEngine
import com.esf.calisthenics.core.domain.avatar.PhotoColors
import com.esf.calisthenics.core.model.AthletePhoto
import com.esf.calisthenics.core.model.Beard
import com.esf.calisthenics.core.model.HairCut
import com.esf.calisthenics.core.model.PhotoFace
import com.esf.calisthenics.core.model.Presentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Faces painted with known colours. On pictures of the app's own 24 athletes the tone was mostly 1 to 3 steps of 10 away, which is why the page asks. */
class V43PhotoColorsTest {
    private val photo = AthletePhoto(1, 400, 500, PhotoFace(200f, 200f, 60f))

    /** An oval of skin with hair above the forehead, in front of a wall. */
    private fun painted(skin: Int, hair: Int?, wall: Int = 0x9FB4C8, light: Float = 1f): (Int, Int) -> Int = { x, y ->
        val dx = (x - 200) / 85f; val dy = (y - 220) / 115f
        val c = if (dx * dx + dy * dy > 1 && (hair == null || y > 200 || dx * dx * 0.8f + (y - 205) * (y - 205) / 14000f > 1)) wall
        else if (hair != null && y < 145) hair else skin
        fun ch(s: Int) = (((c shr s) and 0xff) * light).toInt().coerceIn(0, 255)
        (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    @Test fun it_finds_the_colours_a_face_is_painted_with() {
        LookEngine.skins.forEachIndexed { i, s ->
            val r = PhotoColors.read(photo, painted(s.rgb, LookEngine.hairColors[3]))
            assertEquals("skin $i", i, r?.skin)
        }
        LookEngine.hairColors.forEachIndexed { i, h -> assertEquals(LookEngine.hairColorNames[i], i, PhotoColors.read(photo, painted(LookEngine.skins[7].rgb, h))?.hair) }
    }

    @Test fun a_bit_more_or_less_light_stays_close() {
        for (i in LookEngine.skins.indices) for (light in listOf(0.85f, 1.1f)) {
            val r = PhotoColors.read(photo, painted(LookEngine.skins[i].rgb, 0x151212, light = light))!!
            assertTrue("skin $i at $light: ${r.skin}", abs(r.skin!! - i) <= 2)
        }
    }

    @Test fun it_says_nothing_when_it_cannot_see() {
        val skin = LookEngine.skins[5].rgb
        assertNull("no hair", PhotoColors.read(photo, painted(skin, null, wall = skin))?.hair)
        assertNull("hair and wall alike", PhotoColors.read(photo, painted(skin, 0x202024, wall = 0x202024))?.hair)
        assertNull("black and white", PhotoColors.read(photo) { x, y -> (painted(skin, 0x222222)(x, y) and 0xff) * 0x10101 }?.skin)
        assertNull("no face", PhotoColors.read(photo.copy(face = null), painted(skin, 0)))
        assertNull("too small", PhotoColors.read(photo.copy(face = PhotoFace(200f, 200f, 9f)), painted(skin, 0)))
        assertNull("the face is outside the photo", PhotoColors.read(photo.copy(face = PhotoFace(-300f, 200f, 60f)), painted(skin, 0)))
    }

    @Test fun the_athlete_keeps_face_clothes_and_sex() {
        for (seed in 1..40) {
            val prefs = AvatarEngine.defaultPrefs(seed)
            val look = LookEngine.of(prefs, seed); val female = LookEngine.isFemale(prefs, seed)
            val new = PhotoColors.wear(prefs, look, female, 2, 4, HairCut.TEXTURED, Beard.NONE)
            assertEquals(look.copy(skin = 2, hairColor = 4, keepsColor = true, hair = HairCut.TEXTURED, beard = Beard.NONE), new.look)
            assertEquals(female, LookEngine.isFemale(new, seed + 1)); assertTrue(new.presentation != Presentation.NEUTRAL)
            assertNotNull(new.look)
        }
    }
}
