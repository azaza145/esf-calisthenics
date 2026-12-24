package com.esf.calisthenics.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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

    @Test fun nightTextPassesAA() = with(Palette) {
        listOf(NightBackground, NightSurface, NightSurfaceHigh).forEach { bg ->
            check("on", NightOn, bg, 4.5); check("muted", NightMuted, bg, 4.5)
            check("lime", Lime, bg, 4.5); check("cyan", Cyan, bg, 4.5); check("sakura", Sakura, bg, 4.5)
            check("gold", Gold, bg, 4.5); check("win", NightWin, bg, 4.5); check("loss", NightLoss, bg, 4.5)
        }
        check("on lime button", Color(0xFF10140A), Lime, 4.5)
    }

    @Test fun dayTextPassesAA() = with(Palette) {
        listOf(DayBackground, DaySurface, DaySurfaceHigh).forEach { bg ->
            check("on", DayOn, bg, 4.5); check("muted", DayMuted, bg, 4.5)
            check("lime", DayLime, bg, 4.5); check("cyan", DayCyan, bg, 4.5); check("sakura", DaySakura, bg, 4.5)
            check("gold", DayGold, bg, 4.5); check("win", DayWin, bg, 4.5); check("loss", DayLoss, bg, 4.5)
        }
        check("on lime button", Color.White, DayLime, 4.5)
    }

    @Test fun tierAndRarityColoursReadableInBothThemes() {
        for (dark in listOf(true, false)) {
            EsfThemeState.mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
            com.esf.calisthenics.core.model.Tier.entries.forEach { check("tier $it dark=$dark", EsfColors.tier(it), EsfColors.Surface, 3.0) }
            com.esf.calisthenics.core.model.Rarity.entries.forEach { check("rarity $it dark=$dark", EsfColors.rarity(it), EsfColors.Surface, 3.0) }
        }
        EsfThemeState.mode = ThemeMode.DARK
    }

    @Test fun whiteTextIsReadableOnEveryTierCard() {
        com.esf.calisthenics.core.model.Tier.entries.forEach { t -> EsfColors.tierCardColors(t).forEach { check("$t card", Color.White, it, 4.5) } }
    }

    @Test fun fixedColoursBecomeReadableInBothThemes() {
        val fixed = listOf(0xFFFFD54F, 0xFFCFD8DC, 0xFFFFAB76, 0xFF8BC34A, 0xFF5C6BC0, 0xFF29B6F6, 0xFF69F0AE, 0xFFE0354B).map { Color(it) }
        for (dark in listOf(true, false)) {
            EsfThemeState.mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
            fixed.forEach { check("$it dark=$dark", EsfColors.readable(it), EsfColors.Surface, 4.5) }
        }
        EsfThemeState.mode = ThemeMode.DARK
    }
}
