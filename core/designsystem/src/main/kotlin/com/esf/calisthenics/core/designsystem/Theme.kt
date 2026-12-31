package com.esf.calisthenics.core.designsystem

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import kotlinx.coroutines.delay

enum class ThemeMode(val title: String) {
    DARK("Night"), LIGHT("Day"), SYSTEM("Follow phone"), HOURS("By the hour");

    companion object {
        /** Light from 7 in the morning to 7 in the evening. */
        fun daylight(hour: Int): Boolean = hour in 7..18
    }
}

/** What stands behind the pages. */
enum class Backdrop(val title: String) { HALL("The great hall"), YARD("The yard"), PLAIN("Plain") }

/** The colours of the app. Every set has a night and a day version, all readable (ColorContrastTest). */
enum class ColorSet(val title: String, val info: String) {
    AUTO("With the day", "Calm in the morning, neon for the day's training, sunset in the evening, mystery at night."),
    CALM("Calm", "Soft mint and sky on warm grey. Easy on the eyes."),
    NEON("Neon", "Electric lime, cyan and pink. Full energy."),
    SUNSET("Sunset", "Amber and rose with little blue light, for the evening."),
    MYSTERY("Mystery", "Midnight blue, brass and candlelight. For the night."),
    ;

    /** The set shown at [hour]: only [AUTO] changes. */
    fun at(hour: Int): ColorSet = if (this != AUTO) this else when (hour) {
        in 10..16 -> NEON
        in 17..20 -> SUNSET
        in 5..9 -> CALM
        else -> MYSTERY
    }
}

/**
 * Which palette is live. Kept as snapshot state (not a CompositionLocal) so [EsfColors] works
 * everywhere, also inside draw lambdas, and the whole UI recomposes when it changes.
 */
object EsfThemeState {
    var mode by mutableStateOf(ThemeMode.DARK)
    internal var systemDark by mutableStateOf(true)
    var colors by mutableStateOf(ColorSet.AUTO)
    internal var hour by mutableStateOf(java.time.LocalTime.now().hour)
    /** Since midnight, for the clock of the [Hall] and the light of the [Yard]. */
    internal var minutes by mutableStateOf(java.time.LocalTime.now().toSecondOfDay() / 60)
    var backdrop by mutableStateOf(Backdrop.HALL)
        private set
    val dark: Boolean get() = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.HOURS -> !ThemeMode.daylight(hour)
    }
    /** The colours on screen now. */
    val tones: Tones get() = Palette.of(colors.at(hour), dark)

    private const val PREFS = "esf_theme"
    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mode = ThemeMode.entries.firstOrNull { it.name == p.getString("mode", null) } ?: ThemeMode.DARK
        colors = ColorSet.entries.firstOrNull { it.name == p.getString("colors", null) } ?: ColorSet.AUTO
        // "hall" is older than the yard and keeps its meaning: on is the hall, off is plain.
        backdrop = if (p.getBoolean("yard", false)) Backdrop.YARD else if (p.getBoolean("hall", true)) Backdrop.HALL else Backdrop.PLAIN
    }
    fun save(context: Context, b: Backdrop) {
        backdrop = b
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("yard", b == Backdrop.YARD).putBoolean("hall", b != Backdrop.PLAIN).apply()
    }
    fun save(context: Context, m: ThemeMode) {
        mode = m
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("mode", m.name).apply()
    }
    fun save(context: Context, c: ColorSet) {
        colors = c
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("colors", c.name).apply()
    }
}

/** One set of colours. [accent], [cyan], [sakura] and [gold] keep their roles in every set, not their hue. */
class Tones(
    val background: Color, val surface: Color, val surfaceHigh: Color, val on: Color, val muted: Color,
    val accent: Color, val accentDeep: Color, val onAccent: Color,
    val cyan: Color, val sakura: Color, val gold: Color, val win: Color, val loss: Color, val outline: Color,
    /** The light through the window of the [Hall], and how strong it may be before text gets hard to read. */
    val light: Color, val glow: Float,
)

/**
 * Four sets. Neon: deep navy-violet with electric lime, cyan and sakura pink. Calm: warm grey-green with mint and sky,
 * low contrast between areas, high for text. Sunset: warm dark brown with amber and rose, little blue light.
 * Mystery: midnight blue with brass, by day old paper and ink.
 * Day versions keep the hues, darkened until text passes WCAG AA, except Neon, whose lime becomes electric violet by day (checked in ColorContrastTest).
 */
object Palette {
    val NeonNight = Tones(
        background = Color(0xFF0B0A1A), surface = Color(0xFF16142C), surfaceHigh = Color(0xFF221F3F), on = Color(0xFFF4F2FF), muted = Color(0xFFA9A6CC),
        accent = Color(0xFFC6FF3D), accentDeep = Color(0xFF7BD400), onAccent = Color(0xFF10140A),
        cyan = Color(0xFF2BE4FF), sakura = Color(0xFFFF6FB5), gold = Color(0xFFFFC94D), win = Color(0xFF3DDC84), loss = Color(0xFFFF5C7A), outline = Color(0xFF4A4670),
        light = Color(0xFF8B5CFF), glow = 0.8f,
    )
    val NeonDay = Tones(
        background = Color(0xFFF6F4FF), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFECE8FB), on = Color(0xFF16142C), muted = Color(0xFF55527A),
        accent = Color(0xFF5B2BE0), accentDeep = Color(0xFF4318B8), onAccent = Color(0xFFFFFFFF),
        cyan = Color(0xFF00687A), sakura = Color(0xFFB0145A), gold = Color(0xFF7A4F00), win = Color(0xFF17703A), loss = Color(0xFFB3203A), outline = Color(0xFF8E8AB0),
        light = Color(0xFF8B7BD0), glow = 0.75f,
    )
    val CalmNight = Tones(
        background = Color(0xFF121614), surface = Color(0xFF1B211E), surfaceHigh = Color(0xFF27302B), on = Color(0xFFEEF3EF), muted = Color(0xFFA8B5AD),
        accent = Color(0xFF8FE0B8), accentDeep = Color(0xFF4FAE82), onAccent = Color(0xFF0C1F16),
        cyan = Color(0xFF8CCBEA), sakura = Color(0xFFE8A9C0), gold = Color(0xFFE6C987), win = Color(0xFF86D79A), loss = Color(0xFFF08E8E), outline = Color(0xFF47544C),
        light = Color(0xFF8CCBEA), glow = 0.8f,
    )
    val CalmDay = Tones(
        background = Color(0xFFF5F3EC), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFE9EDE4), on = Color(0xFF1E2622), muted = Color(0xFF505C55),
        accent = Color(0xFF1F6B4A), accentDeep = Color(0xFF154E35), onAccent = Color(0xFFFFFFFF),
        cyan = Color(0xFF1D6180), sakura = Color(0xFF93385A), gold = Color(0xFF74500F), win = Color(0xFF1F6B3A), loss = Color(0xFFA3333D), outline = Color(0xFF87948C),
        light = Color(0xFF7FA9C0), glow = 0.9f,
    )
    val SunsetNight = Tones(
        background = Color(0xFF17100F), surface = Color(0xFF231918), surfaceHigh = Color(0xFF332523), on = Color(0xFFFBF1EA), muted = Color(0xFFC4ABA0),
        accent = Color(0xFFFFB266), accentDeep = Color(0xFFE07B39), onAccent = Color(0xFF2A1405),
        cyan = Color(0xFFF2C79B), sakura = Color(0xFFFF9A9A), gold = Color(0xFFFFD27A), win = Color(0xFFA9D08A), loss = Color(0xFFFF8576), outline = Color(0xFF5E4640),
        light = Color(0xFFFF9A5A), glow = 0.85f,
    )
    val SunsetDay = Tones(
        background = Color(0xFFFBF4EC), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFF6E8DC), on = Color(0xFF2B1B17), muted = Color(0xFF69504A),
        accent = Color(0xFF94420D), accentDeep = Color(0xFF6E2F06), onAccent = Color(0xFFFFFFFF),
        cyan = Color(0xFF7A5220), sakura = Color(0xFFA3304A), gold = Color(0xFF7A4F00), win = Color(0xFF456318), loss = Color(0xFFAE2C22), outline = Color(0xFFA78E84),
        light = Color(0xFFC08A5A), glow = 0.8f,
    )
    val MysteryNight = Tones(
        background = Color(0xFF0C0E14), surface = Color(0xFF151923), surfaceHigh = Color(0xFF212736), on = Color(0xFFF1ECE0), muted = Color(0xFFAEB2C2),
        accent = Color(0xFFE2B66B), accentDeep = Color(0xFFA87B2E), onAccent = Color(0xFF1D1404),
        cyan = Color(0xFF86C5CE), sakura = Color(0xFFE58A98), gold = Color(0xFFF0CC85), win = Color(0xFF8FCF9B), loss = Color(0xFFF47F7F), outline = Color(0xFF4A5266),
        light = Color(0xFF7F9CC9), glow = 0.95f,
    )
    val MysteryDay = Tones(
        background = Color(0xFFF3EDE0), surface = Color(0xFFFFFCF5), surfaceHigh = Color(0xFFE9E0CE), on = Color(0xFF221D14), muted = Color(0xFF5A5142),
        accent = Color(0xFF7A4E12), accentDeep = Color(0xFF563505), onAccent = Color(0xFFFFFFFF),
        cyan = Color(0xFF1E5F6B), sakura = Color(0xFF8E2B3E), gold = Color(0xFF6E4A0C), win = Color(0xFF2B6637), loss = Color(0xFFA32D2D), outline = Color(0xFF9C8F78),
        light = Color(0xFF8A7A5C), glow = 0.75f,
    )

    fun of(set: ColorSet, dark: Boolean): Tones = when (set) {
        ColorSet.CALM -> if (dark) CalmNight else CalmDay
        ColorSet.SUNSET -> if (dark) SunsetNight else SunsetDay
        ColorSet.MYSTERY -> if (dark) MysteryNight else MysteryDay
        else -> if (dark) NeonNight else NeonDay
    }
}

object EsfColors {
    private val d get() = EsfThemeState.dark
    private val t get() = EsfThemeState.tones
    val Background get() = t.background
    val Surface get() = t.surface
    val SurfaceHigh get() = t.surfaceHigh
    /** Main text on backgrounds and surfaces. */
    val OnBackground get() = t.on
    val TextMuted get() = t.muted
    /** Brand accent, readable as text in every set. */
    val Accent get() = t.accent
    val AccentDeep get() = t.accentDeep
    /** Text / icons on top of an Accent fill. */
    val OnAccent get() = t.onAccent
    val Cyan get() = t.cyan
    val Sakura get() = t.sakura
    val Gold get() = t.gold
    val Win get() = t.win
    val Loss get() = t.loss

    /** [color] as text on the current theme: a fixed colour darkened by day, or lightened at night, until it can be read. */
    fun readable(color: Color): Color {
        val bg = if (d) Surface else SurfaceHigh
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
    val energyBrush get() = Brush.linearGradient(listOf(Cyan, lerp(Cyan, Sakura, 0.5f).let { if (EsfThemeState.colors.at(EsfThemeState.hour) == ColorSet.NEON) Color(0xFF8B5CFF) else it }, Sakura))

    fun tier(tier: Tier): Color = when (tier) {
        Tier.BEGINNER -> if (d) Color(0xFF9BE15D) else Color(0xFF3D7A12)
        Tier.INTERMEDIATE -> Cyan
        Tier.ADVANCED -> if (d) Color(0xFFB98CFF) else Color(0xFF6A32C9)
        Tier.LEGEND -> Gold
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
        Rarity.ICONIC -> Cyan
        Rarity.ELITE -> if (d) Color(0xFFB98CFF) else Color(0xFF6420C9)
        Rarity.RARE -> Sakura
        Rarity.ULTRA_RARE -> Gold
    }

    fun rarityBrush(rarity: Rarity): Brush = when (rarity) {
        Rarity.ULTRA_RARE -> Brush.sweepGradient(listOf(Color(0xFFFFC94D), Color(0xFFFF5C7A), Color(0xFFD45CFF), Color(0xFF2BE4FF), Color(0xFFFFC94D)))
        Rarity.RARE -> Brush.linearGradient(listOf(Color(0xFFFF6FB5), Color(0xFF8B5CFF)))
        Rarity.ELITE -> Brush.linearGradient(listOf(Color(0xFFB98CFF), Color(0xFF6420C9)))
        Rarity.ICONIC -> Brush.linearGradient(listOf(Color(0xFF2BE4FF), Color(0xFF2A4BDB)))
        else -> Brush.linearGradient(listOf(rarity(rarity), rarity(rarity).copy(alpha = 0.6f)))
    }
}

private fun scheme(t: Tones, dark: Boolean): ColorScheme {
    val soft = lerp(t.surface, t.accent, if (dark) 0.28f else 0.2f)
    return if (dark) darkColorScheme(
        primary = t.accent, onPrimary = t.onAccent, primaryContainer = soft, onPrimaryContainer = t.on,
        secondary = t.cyan, onSecondary = t.background, secondaryContainer = lerp(t.surfaceHigh, t.accent, 0.18f), onSecondaryContainer = t.on,
        tertiary = t.sakura, onTertiary = t.background,
        background = t.background, onBackground = t.on, surface = t.surface, onSurface = t.on,
        surfaceVariant = t.surfaceHigh, onSurfaceVariant = t.muted, surfaceContainer = t.surface, surfaceContainerHigh = t.surfaceHigh,
        outline = t.outline, error = t.loss,
    ) else lightColorScheme(
        primary = t.accent, onPrimary = t.onAccent, primaryContainer = soft, onPrimaryContainer = t.on,
        secondary = t.cyan, onSecondary = Color.White, secondaryContainer = lerp(t.surfaceHigh, t.accent, 0.18f), onSecondaryContainer = t.on,
        tertiary = t.sakura, onTertiary = Color.White,
        background = t.background, onBackground = t.on, surface = t.surface, onSurface = t.on,
        surfaceVariant = t.surfaceHigh, onSurfaceVariant = t.muted, surfaceContainer = t.surfaceHigh, surfaceContainerHigh = lerp(t.surfaceHigh, t.outline, 0.15f),
        outline = t.outline, error = t.loss,
    )
}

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
    // Colours that follow the day change while the app is open too.
    LaunchedEffect(Unit) { while (true) { java.time.LocalTime.now().let { EsfThemeState.hour = it.hour; EsfThemeState.minutes = it.toSecondOfDay() / 60 }; delay(60_000) } }
    val tones = EsfThemeState.tones
    val dark = EsfThemeState.dark
    androidx.compose.runtime.CompositionLocalProvider(LocalReducedMotion provides rememberReducedMotion()) {
        MaterialTheme(
            colorScheme = remember(tones, dark) { scheme(tones, dark) },
            typography = typography,
            content = content,
        )
    }
}
