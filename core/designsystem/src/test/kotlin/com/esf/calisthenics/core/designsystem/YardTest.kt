package com.esf.calisthenics.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.esf.calisthenics.core.domain.growth.YearSeason
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The park behind the pages: text is readable on it in every season, at every hour, with all colours. */
class YardTest {
    private val sets = ColorSet.entries.filter { it != ColorSet.AUTO }

    private fun ratio(a: Double, b: Double) = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    private fun mean(p: IntArray, part: (Int) -> Int = { it shr 8 and 255 }) = p.map(part).average()

    @Test fun textIsReadableOnEveryPartOfTheYard() {
        for (season in YearSeason.entries) for (minutes in listOf(0, 7 * 60 + 15, 13 * 60, 17 * 60 + 30, 19 * 60 + 40, 22 * 60)) {
            val scene = Yard.paint(180, 390, season, minutes)
            for (set in sets) for (dark in listOf(true, false)) {
                val t = Palette.of(set, dark)
                val light = Yard.veil(scene, t, dark).toSet().map { Color(it).luminance().toDouble() }
                val lowest = light.min(); val highest = light.max()
                listOf("on" to t.on, "muted" to t.muted, "accent" to t.accent, "cyan" to t.cyan, "sakura" to t.sakura, "gold" to t.gold, "win" to t.win, "loss" to t.loss).forEach { (name, c) ->
                    val l = c.luminance().toDouble()
                    val worst = minOf(ratio(l, lowest), ratio(l, highest))
                    assertTrue("$season at $minutes, $set dark=$dark, $name: ${"%.2f".format(worst)}", worst >= 4.5)
                }
            }
        }
    }

    @Test fun everyShapeOfScreenIsFilled() {
        for ((w, h) in listOf(360 to 780, 360 to 480, 360 to 400, 780 to 360, 576 to 360, 360 to 90, 40 to 300, 1 to 1)) for (season in YearSeason.entries) {
            val pixels = Yard.paint(w, h, season, 600)
            assertEquals(w * h, pixels.size)
            assertTrue(pixels.all { it ushr 24 == 0xFF })
        }
    }

    @Test fun thePictureStaysTheSameAndFollowsTheHourAndTheSeason() {
        fun at(season: YearSeason, hour: Int) = Yard.paint(120, 260, season, hour * 60)
        assertArrayEquals(at(YearSeason.SPRING, 9), at(YearSeason.SPRING, 9))
        for (s in YearSeason.entries) assertTrue("$s", mean(at(s, 13)) > 2 * mean(at(s, 1)))
        // The ground of winter is white, the trees of autumn are more red than green, those of summer are not.
        fun lower(p: IntArray) = p.copyOfRange(p.size * 7 / 10, p.size)
        assertTrue(mean(lower(at(YearSeason.WINTER, 12))) > 1.2 * mean(lower(at(YearSeason.SUMMER, 12))))
        val warmth = YearSeason.entries.associateWith { s -> at(s, 12).let { p -> mean(p) { it shr 16 and 255 } - mean(p) } }
        assertTrue("$warmth", warmth.getValue(YearSeason.AUTUMN) > 0 && warmth.getValue(YearSeason.SUMMER) < 0)
    }

    /** No jump in the light from one picture to the next, all through the day. */
    @Test fun theDayPassesSmoothly() {
        for (s in YearSeason.entries) {
            val light = (0 until 24 * 60 step 10).map { mean(Yard.paint(60, 130, s, it)) }
            for (i in light.indices) assertEquals("$s ${i * 10 / 60}:${i * 10 % 60}", light[i], light[(i + 1) % light.size], 14.0)
        }
    }

    /** Pictures to look at: `ESF_YARD=<folder>`. */
    @Test fun pictures() {
        val dir = System.getenv("ESF_YARD")?.let(::File) ?: return
        for (s in YearSeason.entries) for (hour in listOf(7, 13, 18, 22)) for ((w, h) in listOf(360 to 780, 780 to 360)) {
            val scene = Yard.paint(w, h, s, hour * 60)
            for ((name, pixels) in listOf("" to scene, "_night" to Yard.veil(scene, Palette.MysteryNight, true), "_day" to Yard.veil(scene, Palette.CalmDay, false))) {
                val bytes = ByteArray(pixels.size * 3) { (pixels[it / 3] shr (16 - it % 3 * 8)).toByte() }
                File(dir, "yard_${s}_${hour}_$w$name.ppm").writeBytes("P6 $w $h 255\n".encodeToByteArray() + bytes)
            }
        }
    }
}
