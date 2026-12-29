package com.esf.calisthenics.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG 2.2 contrast: 4.5:1 for body text, 3:1 for large text, icons and accents. */
class ColorContrastTest {
    private fun ratio(a: Color, b: Color): Double {
        val l1 = a.luminance().toDouble(); val l2 = b.luminance().toDouble()
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun check(name: String, fg: Color, bg: Color, min: Double) {
        val r = ratio(fg, bg)
        assertTrue("$name: ${"%.2f".format(r)} < $min", r >= min)
    }

    private val sets = ColorSet.entries.filter { it != ColorSet.AUTO }

    /** Every colour set, by night and by day. */
    private fun everywhere(block: (String) -> Unit) {
        for (set in sets) for (dark in listOf(true, false)) {
            EsfThemeState.colors = set
            EsfThemeState.mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
            block("$set dark=$dark")
        }
        EsfThemeState.colors = ColorSet.AUTO
        EsfThemeState.mode = ThemeMode.DARK
    }

    @Test fun textPassesAAInEverySet() = everywhere { where ->
        val t = EsfThemeState.tones
        listOf(t.background, t.surface, t.surfaceHigh).forEach { bg ->
            listOf("on" to t.on, "muted" to t.muted, "accent" to t.accent, "cyan" to t.cyan, "sakura" to t.sakura, "gold" to t.gold, "win" to t.win, "loss" to t.loss)
                .forEach { (name, c) -> check("$where $name", c, bg, 4.5) }
        }
        check("$where on accent", t.onAccent, t.accent, 4.5)
        check("$where count button", t.background, t.cyan, 4.5)
    }

    @Test fun coloursFollowTheDay() {
        assertEquals(listOf(ColorSet.CALM, ColorSet.NEON, ColorSet.SUNSET, ColorSet.MYSTERY, ColorSet.MYSTERY), listOf(8, 14, 19, 23, 3).map { ColorSet.AUTO.at(it) })
        assertEquals(ColorSet.NEON, ColorSet.NEON.at(23))
        assertEquals(listOf(false, true, true, false), listOf(6, 7, 18, 19).map { ThemeMode.daylight(it) })
    }

    @Test fun tierAndRarityColoursReadableInBothThemes() {
        everywhere { dark ->
            com.esf.calisthenics.core.model.Tier.entries.forEach { check("tier $it $dark", EsfColors.tier(it), EsfColors.Surface, 3.0) }
            com.esf.calisthenics.core.model.Rarity.entries.forEach { check("rarity $it $dark", EsfColors.rarity(it), EsfColors.Surface, 3.0) }
        }
    }

    @Test fun whiteTextIsReadableOnEveryTierCard() {
        com.esf.calisthenics.core.model.Tier.entries.forEach { t -> EsfColors.tierCardColors(t).forEach { check("$t card", Color.White, it, 4.5) } }
    }

    @Test fun fixedColoursBecomeReadableInBothThemes() {
        val fixed = listOf(0xFFFFD54F, 0xFFCFD8DC, 0xFFFFAB76, 0xFF8BC34A, 0xFF5C6BC0, 0xFF29B6F6, 0xFF69F0AE, 0xFFE0354B).map { Color(it) }
        everywhere { dark ->
            fixed.forEach { check("$it $dark", EsfColors.readable(it), EsfColors.Surface, 4.5) }
        }
    }
}
