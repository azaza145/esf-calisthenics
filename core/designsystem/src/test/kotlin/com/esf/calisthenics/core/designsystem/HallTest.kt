package com.esf.calisthenics.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

/** The scene behind the pages: text is readable on its darkest and its brightest point, on every shape of screen. */
class HallTest {
    private val sets = ColorSet.entries.filter { it != ColorSet.AUTO }

    private fun ratio(a: Double, b: Double) = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)

    @Test fun textIsReadableOnEveryPartOfTheHall() {
        for (set in sets) for (dark in listOf(true, false)) for (minutes in listOf(0, 8 * 60 + 5, 14 * 60 + 20, 22 * 60 + 50)) {
            val t = Palette.of(set, dark)
            val light = Hall.paint(180, 390, t, dark, minutes).toSet().map { Color(it).luminance().toDouble() }
            val lowest = light.min(); val highest = light.max()
            listOf("on" to t.on, "muted" to t.muted, "accent" to t.accent, "cyan" to t.cyan, "sakura" to t.sakura, "gold" to t.gold, "win" to t.win, "loss" to t.loss).forEach { (name, c) ->
                val l = c.luminance().toDouble()
                val worst = minOf(ratio(l, lowest), ratio(l, highest))
                assertTrue("$set dark=$dark at $minutes, $name: ${"%.2f".format(worst)}", worst >= 4.5)
            }
        }
    }

    @Test fun everyShapeOfScreenIsFilled() {
        for ((w, h) in listOf(360 to 780, 360 to 480, 360 to 400, 780 to 360, 576 to 360, 1 to 1)) {
            val pixels = Hall.paint(w, h, Palette.MysteryNight, true, 600)
            assertEquals(w * h, pixels.size)
            assertTrue(pixels.all { it ushr 24 == 0xFF })
        }
    }

    @Test fun theHandsShowTheTime() {
        val t = Palette.MysteryNight
        // Straight up from the middle of the window, a third of the way: only a hand can be there.
        fun up(minutes: Int): Int = Hall.paint(360, 780, t, true, minutes)[(0.45f * 360).toInt() * 360 + 180]
        assertTrue(Color(up(6 * 60)).luminance() < Color(up(6 * 60 + 25)).luminance())
    }

    /** Pictures to look at: `ESF_HALL=<folder>`. */
    @Test fun pictures() {
        val dir = System.getenv("ESF_HALL")?.let(::File) ?: return
        for (set in sets) for (dark in listOf(true, false)) for ((w, h) in listOf(360 to 780, 780 to 360)) {
            val image = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            image.setRGB(0, 0, w, h, Hall.paint(w, h, Palette.of(set, dark), dark, 22 * 60 + 10), 0, w)
            ImageIO.write(image, "png", File(dir, "hall_${set}_${if (dark) "night" else "day"}_$w.png"))
        }
    }
}
