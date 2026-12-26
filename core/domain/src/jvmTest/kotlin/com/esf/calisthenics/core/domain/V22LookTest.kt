package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.AthleteAssembler
import com.esf.calisthenics.core.domain.avatar.AthleteParts
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.BodyShape
import com.esf.calisthenics.core.domain.avatar.LookEngine
import com.esf.calisthenics.core.domain.avatar.SkinPainter
import com.esf.calisthenics.core.domain.rivals.RivalSimulator
import com.esf.calisthenics.core.model.AthleteLook
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.Beard
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.Bottom
import com.esf.calisthenics.core.model.HairCut
import com.esf.calisthenics.core.model.Headwear
import com.esf.calisthenics.core.model.Presentation
import com.esf.calisthenics.core.model.Top
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The realistic athletes: looks from numbers, and the 3D model put together from the parts in the app. */
class V22LookTest {
    private val modules = listOf(File("../"), File("core")).first { File(it, "avatar3d/src/main/assets").exists() }
    private val dir = File(modules, "avatar3d/src/main/assets/athlete/look")
    private val men by lazy { AthleteParts(File(dir, "parts_male.bin").readBytes()) }
    private val women by lazy { AthleteParts(File(dir, "parts_female.bin").readBytes()) }

    @Test fun `the same number always gives the same athlete`() {
        assertEquals(LookEngine.random(42, true), LookEngine.random(42, true))
        assertEquals(LookEngine.face(42, false), LookEngine.face(42, false))
    }

    @Test fun `age turns hair grey, but not a colour someone chose`() {
        val brown = AthleteLook(hairColor = 1)
        assertTrue(LookEngine.hairRgb(brown, 1f) != LookEngine.hairRgb(brown))
        assertEquals(LookEngine.hairRgb(brown), LookEngine.hairRgb(brown.copy(keepsColor = true), 1f))
    }

    @Test fun `short hair stands on the scalp in layers`() {
        for ((p, female) in listOf(men to false, women to true)) for (cut in HairCut.entries) for (head in Headwear.entries) {
            val look = AthleteLook(hair = cut, head = head)
            val short = cut in listOf(HairCut.BUZZ, HairCut.FADE, HairCut.SLICK, HairCut.TEXTURED) && head != Headwear.HEADSCARF
            assertEquals("$look", short, AthleteAssembler.hasCrop(look))
            val glb = AthleteAssembler(p).build(look, female)
            assertEquals("$look", short, "\"name\":\"${AthleteAssembler.CROP}\"" in glb.decodeToString(20, 20 + 200_000))
        }
        // The strands have gaps between them and reach different heights.
        val heights = SkinPainter.strands(128).map { it ushr 24 }
        assertTrue(heights.min() < 80 && heights.max() > 230)
    }

    @Test fun `long hair is tied up for training`() {
        assertEquals(HairCut.BUN, LookEngine.tiedUp(AthleteLook(hair = HairCut.LONG)).hair)
        assertEquals(HairCut.FADE, LookEngine.tiedUp(AthleteLook(hair = HairCut.FADE)).hair)
        // The knot is a ponytail that no longer hangs down.
        for (p in listOf(men, women)) {
            fun lowest(cut: HairCut) = AthleteAssembler(p).build(AthleteLook(hair = cut), p === women).decodeToString(20, 20 + 200_000)
                .let { json -> """"min":\[([^]]*)]""".toRegex().findAll(json).map { it.groupValues[1].split(",")[1].toFloat() }.toList() }
            val higher = lowest(HairCut.PONYTAIL).zip(lowest(HairCut.BUN)).filter { (tail, bun) -> tail != bun }
            assertTrue("$higher", higher.any { (tail, bun) -> bun > tail + 0.1f })
        }
    }

    @Test fun `thousands of numbers give thousands of different athletes`() {
        val all = (0 until 4000).map { LookEngine.random(it, it % 2 == 1) }
        assertTrue(all.map { it.copy(face = 0) }.toSet().size > 3500)
        assertEquals(4000, (0 until 4000).map { LookEngine.face(it, false) }.toSet().size)
        assertTrue(all.map { it.hair }.toSet().containsAll(HairCut.entries - HairCut.BUN))
        assertTrue(all.map { it.top }.toSet().containsAll(Top.entries))
        assertTrue(all.map { it.bottom }.toSet().containsAll(Bottom.entries))
        assertEquals(LookEngine.skins.indices.toSet(), all.map { it.skin }.toSet())
    }

    @Test fun `women have no beard and always a top`() {
        (0 until 2000).map { LookEngine.random(it, true) }.forEach { assertEquals(Beard.NONE, it.beard); assertNotEquals(Top.NONE, it.top) }
    }

    @Test fun `an athlete without a chosen look keeps their tone and colour`() {
        val fair = LookEngine.of(AvatarPrefs(color = 3, skin = 0), 7); val dark = LookEngine.of(AvatarPrefs(color = 3, skin = 4), 7)
        assertEquals(LookEngine.skins.lastIndex, fair.skin)
        assertEquals(0, dark.skin)
        assertTrue(3 in listOf(fair.topColor, fair.bottomColor))
    }

    @Test fun `choosing a look also changes the 2D athlete`() {
        val p = LookEngine.wear(AvatarPrefs(), AthleteLook(skin = 0, hair = HairCut.PONYTAIL, topColor = 4))
        assertEquals(4, p.skin); assertEquals(3, p.hair); assertEquals(4, p.color); assertFalse(p.anime)
    }

    @Test fun `a neutral athlete doesn't change body when their id is made after the registration`() {
        val p = LookEngine.wear(AvatarPrefs(presentation = Presentation.NEUTRAL), LookEngine.random(8, false))
        assertEquals(LookEngine.isFemale(p, 1), LookEngine.isFemale(p, 2))
    }

    @Test fun `rivals look different from each other`() {
        val looks = RivalSimulator.seed().map { AvatarEngine.forRival(it).look }
        assertEquals(looks.size, looks.toSet().size)
        assertTrue(looks.map { it.hair to it.top }.toSet().size > looks.size / 2)
    }

    @Test fun `every ready-made athlete has a picture, drawn for this look`() {
        LookEngine.gallery.forEach { assertTrue(it.name, File(modules, "designsystem/src/main/assets/gallery/${it.name}.webp").exists()) }
        // When this fails, random() gives other people than the pictures show: run tools/makehuman/looks/preview/gallery.sh and update the number.
        assertEquals(GALLERY, LookEngine.gallery.joinToString { "${it.look.toString().substringBefore(", keepsColor")})${LookEngine.face(it.seed, it.female)}" }.hashCode())
    }

    @Test fun `everything that can be chosen is in the parts files`() {
        for (p in listOf(men, women)) {
            HairCut.entries.mapNotNull { it.part }.forEach { assertTrue(it, it in p.parts) }
            Top.entries.mapNotNull { it.part }.forEach { assertTrue(it, it in p.parts) }
            Bottom.entries.forEach { assertTrue(it.part, it.part in p.parts) }
            Headwear.entries.mapNotNull { it.part }.forEach { assertTrue(it, it in p.parts) }
            assertTrue((1..LookEngine.BROWS).all { AthleteAssembler.browPart(AthleteLook(brows = it)) in p.parts })
            LookEngine.face(3, false).keys.forEach { assertTrue(it, it in p.faceShapes) }
        }
        val pictures = HairCut.entries.mapNotNull { it.part } + (1..LookEngine.BROWS).map { AthleteAssembler.browPart(AthleteLook(brows = it)) }
        pictures.forEach { assertTrue(it, File(dir, "$it.webp").exists()) }
        com.esf.calisthenics.core.model.EyeColor.entries.forEach { assertTrue(it.file, File(dir, "eye_${it.file}.jpg").exists()) }
    }

    private fun json(glb: ByteArray): String {
        val b = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x46546C67, b.getInt(0)); assertEquals(2, b.getInt(4)); assertEquals(glb.size, b.getInt(8))
        val n = b.getInt(12)
        assertEquals(glb.size, 28 + n + b.getInt(20 + n))
        return String(glb, 20, n)
    }

    @Test fun `every look makes a whole model`() {
        for (seed in 0 until 60) {
            val female = seed % 2 == 1
            val look = LookEngine.random(seed, female)
            val j = json(AthleteAssembler(if (female) women else men).build(look, female))
            assertFalse("$look", "NaN" in j || "Infinity" in j)
            assertTrue("\"name\":\"${AthleteAssembler.FACE}\"" in j)
            assertEquals("$look", look.hair.part != null && look.head != Headwear.HEADSCARF, "\"name\":\"${AthleteAssembler.HAIR}\"" in j)
            // Age and weight shapes on every piece.
            assertEquals(Regex("\"primitives\"").findAll(j).count(), Regex("\"weights\":\\[0,0,0,0]").findAll(j).count())
        }
    }

    @Test fun `skin painted in parts is the same as in one go`() {
        fun plain(w: Int, rgb: Int) = SkinPainter.Picture(w, w, IntArray(w * w) { 0xff000000.toInt() or rgb })
        val skins = listOf(plain(64, 0x604030), plain(64, 0xC09070), plain(64, 0xE0B090)); val mask = plain(32, 0x808080)
        val look = LookEngine.random(5, false).copy(beard = Beard.FULL, hair = HairCut.BUZZ); val tone = LookEngine.skins[4]
        fun inParts(size: Int, paint: (IntRange, IntArray) -> Unit): IntArray {
            val whole = IntArray(size * size).also { paint(0 until size, it) }
            assertArrayEquals(whole, IntArray(size * size).also { paint(size / 3 until size, it); paint(0 until size / 3, it) })
            assertTrue(whole.all { it ushr 24 == 0xff })
            return whole
        }
        val body = inParts(64) { rows, o -> SkinPainter.paint(rows, o, skins, tone) }
        val face = inParts(128) { rows, o -> SkinPainter.paintFace(128, rows, o, skins, mask, tone, look, false) }
        // Hair and beard come on top, and only where they grow.
        fun hairy(l: AthleteLook, grows: SkinPainter.Picture) = listOf(
            inParts(64) { rows, o -> SkinPainter.paintHair(64, rows, o, body, grows, grows, l, 0x221100, 0x221100) },
            inParts(128) { rows, o -> SkinPainter.paintFaceHair(128, rows, o, face, grows, grows, l, 0x221100, 0x221100) },
        )
        hairy(look, mask).zip(listOf(body, face)).forEach { (grown, bare) -> assertTrue(grown.indices.all { grown[it] != bare[it] }) }
        hairy(look, plain(32, 0)).zip(listOf(body, face)).forEach { (none, bare) -> assertArrayEquals(bare, none) }
        hairy(look.copy(head = Headwear.HEADSCARF, beard = Beard.NONE), mask).zip(listOf(body, face)).forEach { (covered, bare) -> assertArrayEquals(bare, covered) }
    }

    @Test fun `weight alone already changes the body`() {
        val light = BodyShape.of(BodyProfile(weightKg = 55.0), 0.3f, 2026); val heavy = BodyShape.of(BodyProfile(weightKg = 110.0), 0.3f, 2026)
        assertTrue(heavy.weights()[0] > light.weights()[0])
        assertEquals(1f, heavy.height, 0.001f)
    }

    private companion object { const val GALLERY = 331244542 }
}
