package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.body.Anatomy
import com.esf.calisthenics.core.domain.body.FlatBody
import com.esf.calisthenics.core.domain.body.MuscleMesh
import com.esf.calisthenics.core.domain.body.Orbit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs

/** Reads the 3D body that the app ships. */
class V35MuscleMeshTest {
    private val mesh = MuscleMesh.read(File("../avatar3d/src/main/assets/anatomy/muscles.bin").readBytes())
    private val aspect = 0.6f

    private fun touch(o: Orbit, x: Float, y: Float, top: Int = 1) = mesh.hit(o.eye, o.ray(x, y, aspect)) { it.layer == 0 || it.layer >= top }?.id

    /** Where a point of the body is in the picture, 0..1 from the top left. */
    private fun seen(o: Orbit, p: FloatArray): Pair<Float, Float> {
        val m = o.clip(aspect)
        val c = FloatArray(4) { r -> m[r] * p[0] + m[4 + r] * p[1] + m[8 + r] * p[2] + m[12 + r] }
        return (c[0] / c[3] + 1) / 2 to (1 - c[1] / c[3]) / 2
    }

    @Test fun everyMuscleOfTheAtlasIsInTheBodyAndBack() {
        assertEquals(Anatomy.all.map { it.id }.toSet(), mesh.parts.filter { it.muscle }.map { it.id }.toSet())
        assertEquals(setOf("~tendons", "~bones", "~eyes"), mesh.parts.filter { !it.muscle }.map { it.id }.toSet())
        assertTrue("fits 16 bit triangles", mesh.parts.all { it.points < 65_536 })
        assertTrue("the shader has room for 112", mesh.parts.size <= 112)
        assertTrue("light enough for an old phone", mesh.triangles < 200_000 && mesh.bytes.size < 3_000_000)
    }

    @Test fun aFingerFindsTheMuscle() {
        val front = Orbit.whole(aspect)
        fun at(p: FloatArray, o: Orbit) = seen(o, p).let { (x, y) -> touch(o, x, y) }
        assertTrue(at(floatArrayOf(0.08f, 1.24f, 0.1f), front)!!.startsWith("pec_"))
        assertTrue(at(floatArrayOf(-0.03f, 1.02f, 0.1f), front)!! == "abs")
        assertEquals("rectus_femoris", at(floatArrayOf(-0.1f, 0.62f, 0.05f), front))
        val back = Orbit.whole(aspect, PI.toFloat())
        assertEquals("glute_max", at(floatArrayOf(0.08f, 0.83f, -0.1f), back))
        assertEquals("lats", at(floatArrayOf(0.1f, 1.08f, -0.1f), back))
        assertNull("beside the body", touch(front, 0.02f, 0.02f))
    }

    @Test fun everyMuscleCanBeShownFromItsBestSide() {
        // From the middle of the picture outward.
        val tries = (0..13).flatMap { a -> (0..13).map { b -> 0.25f + a * 0.038f to 0.25f + b * 0.038f } }.sortedBy { (x, y) -> abs(x - 0.5f) + abs(y - 0.5f) }
        val hidden = Anatomy.all.filter { m ->
            val f = mesh.frame(m.id)!!
            val o = Orbit.on(f, aspect)
            assertTrue("${m.id} far away: ${o.distance}", o.distance in 0.4f..3.7f)
            val layer = mesh.part(m.id)!!.layer
            // Without what lies above it, a finger somewhere near the middle of the picture meets it.
            tries.none { (x, y) -> touch(o, x, y, layer) == m.id }
        }.map { it.id }
        // It lies between the ribs and the shoulder blade: the atlas shows it through them.
        assertEquals(emptyList<String>(), hidden - "subscapularis")
    }

    @Test fun theEyeTurnsZoomsAndGoesTheShortWay() {
        val o = Orbit()
        assertEquals(0.5f, seen(o, Orbit.HOME).first, 0.001f)
        assertEquals(0.5f, seen(o, Orbit.HOME).second, 0.001f)
        assertTrue("the person's left is on the right", seen(o, floatArrayOf(0.2f, 0.83f, 0f)).first > 0.6f)
        assertTrue("up is up", seen(o, floatArrayOf(0f, 1.2f, 0f)).second < 0.4f)
        assertTrue(o.turned(0f, 9f).pitch < PI / 2)
        assertTrue(o.zoomed(100f).distance >= 0.28f && o.zoomed(0.01f).distance <= 4.6f)
        val a = Orbit(yaw = 3f); val b = Orbit(yaw = -3f)
        assertTrue("over the back, not around the front", abs(a.toward(b, 0.5f).yaw) > 3f)
        val far = o.moved(5f, 5f).center
        assertTrue(far[0] >= -0.35f && far[1] <= 1.65f)
        // The whole body fits in a narrow and in a wide picture.
        for (w in listOf(0.45f, 0.6f, 1f, 1.8f)) {
            val m = Orbit.whole(w)
            val top = seenIn(m, floatArrayOf(0f, 1.65f, 0f), w); val hand = seenIn(m, floatArrayOf(0.33f, 0.8f, 0f), w); val foot = seenIn(m, floatArrayOf(0f, 0f, 0.05f), w)
            assertTrue("$w: $top $hand $foot", top.second > 0.0f && foot.second < 1f && hand.first < 1f)
        }
    }

    private fun seenIn(o: Orbit, p: FloatArray, w: Float): Pair<Float, Float> {
        val m = o.clip(w)
        val c = FloatArray(4) { r -> m[r] * p[0] + m[4 + r] * p[1] + m[8 + r] * p[2] + m[12 + r] }
        return (c[0] / c[3] + 1) / 2 to (1 - c[1] / c[3]) / 2
    }

    private val folder = File("../avatar3d/src/main/assets/anatomy")
    private val names = File(folder, "names.txt").readText().lines().filter { it.isNotBlank() }
    private fun flat(side: String) = javax.imageio.ImageIO.read(File(folder, "$side.png")).let { FlatBody(it.width, it.height, it.getRGB(0, 0, it.width, it.height, null, 0, it.width), names) }

    @Test fun theFlatPicturesKnowTheirMuscles() {
        assertEquals("the numbers are those of the 3D body", mesh.parts.map { it.id }, names)
        val front = flat("front"); val back = flat("back")
        assertTrue(front.at(0.56f, 0.24f)!!.startsWith("pec_"))
        assertEquals("abs", front.at(0.52f, 0.40f))
        assertEquals("lats", back.at(0.62f, 0.33f))
        assertTrue(back.at(0.57f, 0.52f)!!.startsWith("glute"))
        assertNull("beside the body", front.at(0.02f, 0.02f))
        val plain = front.paint { null }; val lit = front.paint { if (it == "abs") floatArrayOf(0f, 1f, 0f, 1f) else null }
        val changed = plain.indices.filter { plain[it] != lit[it] }
        assertTrue(changed.size > 500)
        assertTrue("only the abs change", changed.all { i -> front.at((i % front.width + 0.5f) / front.width, (i / front.width + 0.5f) / front.height) == "abs" })
        assertTrue("green", changed.all { (lit[it] shr 8 and 255) >= (lit[it] shr 16 and 255) })
    }
}
