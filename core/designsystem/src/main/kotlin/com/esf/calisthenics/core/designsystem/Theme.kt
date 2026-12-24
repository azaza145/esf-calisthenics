package com.esf.calisthenics.core.designsystem

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.model.Rarity
import com.esf.calisthenics.core.model.Tier

enum class ThemeMode(val title: String) { DARK("Night"), LIGHT("Day"), SYSTEM("Follow phone") }

/**
 * Which palette is live. Kept as snapshot state (not a CompositionLocal) so [EsfColors] works
 * everywhere, also inside draw lambdas, and the whole UI recomposes when it changes.
 */
object EsfThemeState {
    var mode by mutableStateOf(ThemeMode.DARK)
    internal var systemDark by mutableStateOf(true)
    val dark: Boolean get() = when (mode) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.SYSTEM -> systemDark }

    private const val PREFS = "esf_theme"
    fun load(context: Context) {
        val v = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("mode", null)
        mode = ThemeMode.entries.firstOrNull { it.name == v } ?: ThemeMode.DARK
    }
    fun save(context: Context, m: ThemeMode) {
        mode = m
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("mode", m.name).apply()
    }
}

/**
 * Brand palette "Neon Night". Night: deep navy-violet base, electric lime brand accent, neon cyan and
 * sakura pink for anime energy, gold for legendary. Day: the same hues darkened until text passes
 * WCAG AA on the light surfaces (checked in ColorContrastTest).
 */
object Palette {
    // Night
    val NightBackground = Color(0xFF0B0A1A)
    val NightSurface = Color(0xFF16142C)
    val NightSurfaceHigh = Color(0xFF221F3F)
    val NightOn = Color(0xFFF4F2FF)
    val NightMuted = Color(0xFFA9A6CC)
    val Lime = Color(0xFFC6FF3D)
    val LimeDeep = Color(0xFF7BD400)
    val Cyan = Color(0xFF2BE4FF)
    val Sakura = Color(0xFFFF6FB5)
    val Gold = Color(0xFFFFC94D)
    val NightWin = Color(0xFF3DDC84)
    val NightLoss = Color(0xFFFF5C7A)

    // Day
    val DayBackground = Color(0xFFF6F4FF)
    val DaySurface = Color(0xFFFFFFFF)
    val DaySurfaceHigh = Color(0xFFECE8FB)
    val DayOn = Color(0xFF16142C)
    val DayMuted = Color(0xFF55527A)
    val DayLime = Color(0xFF3B6600)
    val DayLimeDeep = Color(0xFF2C4D00)
    val DayCyan = Color(0xFF00687A)
    val DaySakura = Color(0xFFB0145A)
    val DayGold = Color(0xFF7A4F00)
    val DayWin = Color(0xFF17703A)
    val DayLoss = Color(0xFFB3203A)
}

object EsfColors {
    private val d get() = EsfThemeState.dark
    val Background get() = if (d) Palette.NightBackground else Palette.DayBackground
    val Surface get() = if (d) Palette.NightSurface else Palette.DaySurface
    val SurfaceHigh get() = if (d) Palette.NightSurfaceHigh else Palette.DaySurfaceHigh
    /** Main text on backgrounds and surfaces. */
    val OnBackground get() = if (d) Palette.NightOn else Palette.DayOn
    val TextMuted get() = if (d) Palette.NightMuted else Palette.DayMuted
    /** Brand accent: electric lime at night, deep lime by day (readable as text on both). */
    val Accent get() = if (d) Palette.Lime else Palette.DayLime
    val AccentDeep get() = if (d) Palette.LimeDeep else Palette.DayLimeDeep
    /** Text / icons on top of an Accent fill. */
    val OnAccent get() = if (d) Color(0xFF10140A) else Color.White
    val Cyan get() = if (d) Palette.Cyan else Palette.DayCyan
    val Sakura get() = if (d) Palette.Sakura else Palette.DaySakura
    val Gold get() = if (d) Palette.Gold else Palette.DayGold
    val Win get() = if (d) Palette.NightWin else Palette.DayWin
    val Loss get() = if (d) Palette.NightLoss else Palette.DayLoss

    /** [color] as text on the current theme: a fixed colour darkened by day, or lightened at night, until it can be read. */
    fun readable(color: Color): Color {
        val bg = if (d) Palette.NightSurface else Palette.DaySurfaceHigh
        val toward = if (d) Color.White else Color.Black
        var f = 0f
        var c = color
        while (contrast(c, bg) < 4.5f && f < 1f) { f += 0.05f; c = lerp(color, toward, f) }
        return c
    }

    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance(); val y = b.luminance()
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    /** Anime energy gradient (cyan → violet → sakura) for hero cards and the power-up effect. */
    val energyBrush get() = Brush.linearGradient(listOf(Cyan, Color(0xFF8B5CFF), Sakura))

    fun tier(tier: Tier): Color = when (tier) {
        Tier.BEGINNER -> if (d) Color(0xFF9BE15D) else Color(0xFF3D7A12)
        Tier.INTERMEDIATE -> if (d) Palette.Cyan else Palette.DayCyan
        Tier.ADVANCED -> if (d) Color(0xFFB98CFF) else Color(0xFF6A32C9)
        Tier.LEGEND -> if (d) Palette.Gold else Palette.DayGold
    }

    fun tierBrush(tier: Tier): Brush = Brush.linearGradient(tierColors(tier))

    private fun tierColors(tier: Tier): List<Color> =
        when (tier) {
            Tier.BEGINNER -> listOf(Color(0xFF9BE15D), Color(0xFF2E8B3E))
            Tier.INTERMEDIATE -> listOf(Color(0xFF2BE4FF), Color(0xFF2A4BDB))
            Tier.ADVANCED -> listOf(Color(0xFFB98CFF), Color(0xFF6420C9), Color(0xFFFF6FB5))
            Tier.LEGEND -> listOf(Color(0xFFFFF0A0), Color(0xFFFFC94D), Color(0xFFFF7A00), Color(0xFFB8003D))
        }

    /** The tier's gradient, dark enough for white text on every part of it. */
    fun tierCardBrush(tier: Tier): Brush = Brush.linearGradient(tierCardColors(tier))
    internal fun tierCardColors(tier: Tier): List<Color> = tierColors(tier).map { lerp(it, Color.Black, 0.45f) }

    fun rarity(rarity: Rarity): Color = when (rarity) {
        Rarity.FOUNDATION -> if (d) Color(0xFFB8B6D4) else Color(0xFF5E5C7A)
        Rarity.ICONIC -> if (d) Palette.Cyan else Palette.DayCyan
        Rarity.ELITE -> if (d) Color(0xFFB98CFF) else Color(0xFF6420C9)
        Rarity.RARE -> if (d) Palette.Sakura else Palette.DaySakura
        Rarity.ULTRA_RARE -> if (d) Palette.Gold else Palette.DayGold
    }

    fun rarityBrush(rarity: Rarity): Brush = when (rarity) {
        Rarity.ULTRA_RARE -> Brush.sweepGradient(listOf(Color(0xFFFFC94D), Color(0xFFFF5C7A), Color(0xFFD45CFF), Color(0xFF2BE4FF), Color(0xFFFFC94D)))
        Rarity.RARE -> Brush.linearGradient(listOf(Color(0xFFFF6FB5), Color(0xFF8B5CFF)))
        Rarity.ELITE -> Brush.linearGradient(listOf(Color(0xFFB98CFF), Color(0xFF6420C9)))
        Rarity.ICONIC -> Brush.linearGradient(listOf(Color(0xFF2BE4FF), Color(0xFF2A4BDB)))
        else -> Brush.linearGradient(listOf(rarity(rarity), rarity(rarity).copy(alpha = 0.6f)))
    }
}

private val nightScheme = darkColorScheme(
    primary = Palette.Lime, onPrimary = Color(0xFF10140A),
    primaryContainer = Color(0xFF2E4A00), onPrimaryContainer = Palette.Lime,
    secondary = Palette.Cyan, onSecondary = Color(0xFF00222A),
    tertiary = Palette.Sakura, onTertiary = Color(0xFF3A0020),
    background = Palette.NightBackground, onBackground = Palette.NightOn,
    surface = Palette.NightSurface, onSurface = Palette.NightOn,
    surfaceVariant = Palette.NightSurfaceHigh, onSurfaceVariant = Palette.NightMuted,
    surfaceContainer = Palette.NightSurface, surfaceContainerHigh = Palette.NightSurfaceHigh,
    outline = Color(0xFF4A4670), error = Palette.NightLoss,
)

private val dayScheme = lightColorScheme(
    primary = Palette.DayLime, onPrimary = Color.White,
    primaryContainer = Color(0xFFD8F7A6), onPrimaryContainer = Palette.DayLimeDeep,
    secondary = Palette.DayCyan, onSecondary = Color.White,
    tertiary = Palette.DaySakura, onTertiary = Color.White,
    background = Palette.DayBackground, onBackground = Palette.DayOn,
    surface = Palette.DaySurface, onSurface = Palette.DayOn,
    surfaceVariant = Palette.DaySurfaceHigh, onSurfaceVariant = Palette.DayMuted,
    surfaceContainer = Palette.DaySurfaceHigh, surfaceContainerHigh = Color(0xFFE2DDF7),
    outline = Color(0xFF8E8AB0), error = Palette.DayLoss,
)

private val base = Typography()
private val typography = base.copy(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp),
)

/**
 * Material 3 (1.4, the newest that builds with API 36 / AGP 8): the Expressive theme APIs are public
 * only from material3 1.5, which needs compileSdk 37 and AGP 9.1 — a later upgrade.
 */
@Composable
fun EsfTheme(content: @Composable () -> Unit) {
    val system = isSystemInDarkTheme()
    SideEffect { EsfThemeState.systemDark = system }
    androidx.compose.runtime.CompositionLocalProvider(LocalReducedMotion provides rememberReducedMotion()) {
        MaterialTheme(
            colorScheme = if (EsfThemeState.dark) nightScheme else dayScheme,
            typography = typography,
            content = content,
        )
    }
}
