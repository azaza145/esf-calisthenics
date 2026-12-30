package com.esf.calisthenics.core.designsystem

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntSize
import com.esf.calisthenics.core.domain.growth.Seasons
import com.esf.calisthenics.core.domain.growth.YearSeason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The yard: the same corner of a park with bars, in every season and at every hour ([YardPainter] draws it).
 * Behind the pages it lies under a veil, so that text can be read on every part of it (YardTest).
 */
object Yard {
    private const val WIDTH = 360

    private data class Scene(val size: IntSize, val season: YearSeason, val fiveMinutes: Int)

    private val lock = Mutex()
    private var scene: Scene? = null
    private var pixels = IntArray(0)
    private var veiled: Triple<Scene, Tones, Boolean>? = null
    internal var image by mutableStateOf<ImageBitmap?>(null)
        private set

    /** Today's season, from the clock and the time zone of the phone. */
    fun season(): YearSeason = Seasons.of(java.time.LocalDate.now().monthValue, java.util.TimeZone.getDefault().id)

    /** Minutes since midnight. A page that reads it is drawn again when the minute changes. */
    fun minutes(): Int = EsfThemeState.minutes

    /** The picture without a veil, for cards and headers. Not on the main thread. Small, made to be drawn larger. */
    fun picture(width: Int, height: Int, season: YearSeason = season(), minutes: Int = minutes()): Bitmap {
        val scale = min(min(1f, WIDTH * 1.2f / min(width, height)), sqrt(390_000f / (width.toFloat() * height)))
        val w = max(1, (width * scale).toInt())
        val h = max(1, (height * scale).toInt())
        return Bitmap.createBitmap(paint(w, h, season, minutes), w, h, Bitmap.Config.ARGB_8888)
    }

    /** The pixels, from the top left. The same numbers always give the same picture. */
    internal fun paint(w: Int, h: Int, season: YearSeason, minutes: Int): IntArray = YardPainter(w, h, season, minutes).paint()

    /** Makes the picture for a page of [page] pixels, unless it is already there. New colours only need a new veil. */
    internal suspend fun prepare(page: IntSize, tones: Tones, dark: Boolean, season: YearSeason, minutes: Int) {
        if (page.width <= 0 || page.height <= 0) return
        val scale = min(1f, WIDTH.toFloat() / min(page.width, page.height))
        val size = IntSize(max(1, (page.width * scale).toInt()), max(1, (page.height * scale).toInt()))
        val wanted = Scene(size, season, minutes / 5)
        lock.withLock {
            if (veiled == Triple(wanted, tones, dark)) return
            image = withContext(Dispatchers.Default) {
                if (scene != wanted) pixels = paint(size.width, size.height, season, minutes)
                scene = wanted
                Bitmap.createBitmap(veil(pixels, tones, dark), size.width, size.height, Bitmap.Config.ARGB_8888).asImageBitmap()
            }
            veiled = Triple(wanted, tones, dark)
        }
    }

    /**
     * The picture as a background for the colours of [t]: every pixel keeps its hue, but none is lighter (at night) or darker
     * (by day) than the text of the app allows, which is a contrast of 4.5 for its weakest colour.
     */
    internal fun veil(source: IntArray, t: Tones, dark: Boolean): IntArray {
        val texts = listOf(t.on, t.muted, t.accent, t.cyan, t.sakura, t.gold, t.win, t.loss).map { it.luminance() }
        val paper = floatArrayOf(linear(t.background.red), linear(t.background.green), linear(t.background.blue))
        val paperLight = light(paper[0], paper[1], paper[2])
        // The brightest places of this picture, so that a night uses the whole range too.
        val steps = IntArray(256)
        for (p in source) steps[(light(LINEAR[p shr 16 and 255], LINEAR[p shr 8 and 255], LINEAR[p and 255]) * 255).toInt()]++
        var left = source.size / 25; var top = 255
        while (top > 12 && left > steps[top]) left -= steps[top--]
        val bright = top / 255f
        val limit = if (dark) (texts.min() + 0.05f) / 4.62f - 0.05f else 4.62f * (texts.max() + 0.05f) - 0.05f
        val c = FloatArray(3)
        return IntArray(source.size) { i ->
            val p = source[i]
            c[0] = LINEAR[p shr 16 and 255]; c[1] = LINEAR[p shr 8 and 255]; c[2] = LINEAR[p and 255]
            val l = max(0.0015f, light(c[0], c[1], c[2]))
            val share = min(1f, l / bright)
            if (dark) {
                val goal = limit * (0.10f + 0.90f * CURVE[(share * 255).toInt()])
                for (k in 0..2) c[k] = c[k] * goal / l * 0.84f + paper[k] * goal / paperLight * 0.16f
            } else {
                // A washed drawing on paper: the hue of the pixel, thinned until it is light enough.
                val white = 0.5f + 0.5f * paperLight
                val goal = limit + (white - limit) * CURVE[(share * 255).toInt()]
                val strong = 0.5f / max(c[0], max(c[1], max(c[2], 0.0015f)))
                val a = ((white - goal) / (white - light(c[0], c[1], c[2]) * strong)).coerceIn(0f, 1f)
                for (k in 0..2) c[k] = (0.5f + 0.5f * paper[k]) * (1 - a) + c[k] * strong * a
            }
            (0xFF shl 24) or (coded(c[0]) shl 16) or (coded(c[1]) shl 8) or coded(c[2])
        }
    }

    private fun light(r: Float, g: Float, b: Float) = 0.2126f * r + 0.7152f * g + 0.0722f * b
    private fun linear(v: Float) = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    private fun coded(v: Float) = CODED[(v.coerceIn(0f, 1f) * 8191).toInt()]

    private val LINEAR = FloatArray(256) { linear(it / 255f) }
    private val CURVE = FloatArray(256) { (it / 255f).pow(0.7f) }
    private val CODED = IntArray(8192) { val v = it / 8191f; ((if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1 / 2.4f) - 0.055f) * 255 + 0.5f).toInt() }
}
