package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.PhotoFit
import com.esf.calisthenics.core.domain.avatar.PhotoFrame
import com.esf.calisthenics.core.model.AthletePhoto
import com.esf.calisthenics.core.model.PhotoCrop
import com.esf.calisthenics.core.model.PhotoFace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V25PhotoFitTest {
    private val photo = AthletePhoto(1, 1200, 1600, PhotoFace(700f, 600f, 90f))

    private fun assertInside(p: AthletePhoto, f: PhotoFrame, c: PhotoCrop) = assertTrue(
        "$p $f $c",
        c.left >= -0.01f && c.top >= -0.01f && c.width > 0 && c.left + c.width <= p.width + 0.01f && c.top + c.width / f.aspect <= p.height + 0.01f,
    )

    @Test fun `the face is centred and the head has the size the frame asks for`() {
        for (f in PhotoFrame.entries) {
            val c = PhotoFit.auto(photo, f)
            val h = c.width / f.aspect
            assertEquals(0.5f, (700f - c.left) / c.width, 0.001f)
            assertEquals(f.eyes, (600f - c.top) / h, 0.001f)
            assertEquals(f.head, 90f * 3.65f / h, 0.001f)
        }
        assertTrue("the passport is closer", PhotoFit.auto(photo, PhotoFrame.PASSPORT).width < PhotoFit.auto(photo, PhotoFrame.PROFILE).width)
    }

    @Test fun `the frame is always full, wherever the face is and whatever the fingers do`() {
        val sizes = listOf(1200 to 1600, 1600 to 900, 60 to 1600, 1600 to 40, 500 to 500)
        val faces = listOf(null, PhotoFace(0f, 0f, 200f), PhotoFace(1600f, 1600f, 5f), PhotoFace(300f, 300f, 900f))
        for ((w, h) in sizes) for (face in faces) for (f in PhotoFrame.entries) {
            var p = AthletePhoto(1, w, h, face)
            assertInside(p, f, PhotoFit.crop(p, f))
            for ((dx, dy, z) in listOf(Triple(3f, -2f, 1f), Triple(-9f, 9f, 3f), Triple(0f, 0f, 0.1f), Triple(0.1f, 0.1f, 40f))) {
                p = PhotoFit.moved(p, f, dx, dy, z)
                assertInside(p, f, PhotoFit.crop(p, f))
            }
        }
    }

    @Test fun `moving one picture leaves the other alone, and the app can place it again`() {
        val moved = PhotoFit.moved(photo, PhotoFrame.PASSPORT, 0.1f, 0f, 1.2f)
        assertEquals(PhotoFit.crop(photo, PhotoFrame.PROFILE), PhotoFit.crop(moved, PhotoFrame.PROFILE))
        assertTrue(PhotoFit.crop(moved, PhotoFrame.PASSPORT) != PhotoFit.crop(photo, PhotoFrame.PASSPORT))
        assertEquals(PhotoFit.auto(photo, PhotoFrame.PASSPORT), PhotoFit.crop(PhotoFit.with(moved, PhotoFrame.PASSPORT, null), PhotoFrame.PASSPORT))
    }

    @Test fun `a face far away is told to be blurry, a near one is not`() {
        assertTrue(PhotoFit.sharp(AthletePhoto(1, 1200, 1600, PhotoFace(600f, 500f, 150f))))
        assertTrue(!PhotoFit.sharp(AthletePhoto(1, 1200, 1600, PhotoFace(600f, 300f, 14f))))
    }

    @Test fun `a finger to the right brings the photo to the right, and spreading keeps the middle`() {
        val before = PhotoFit.crop(photo, PhotoFrame.PASSPORT)
        val right = PhotoFit.crop(PhotoFit.moved(photo, PhotoFrame.PASSPORT, 0.1f, 0f, 1f), PhotoFrame.PASSPORT)
        assertEquals(before.left - before.width * 0.1f, right.left, 0.01f)
        val close = PhotoFit.crop(PhotoFit.moved(photo, PhotoFrame.PASSPORT, 0f, 0f, 1.5f), PhotoFrame.PASSPORT)
        assertEquals(before.left + before.width / 2, close.left + close.width / 2, 0.01f)
        assertTrue(close.width < before.width)
    }
}
