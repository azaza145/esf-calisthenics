package com.esf.calisthenics.core.designsystem

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.avatar.AvatarPalette
import com.esf.calisthenics.core.designsystem.avatar.drawPortrait
import com.esf.calisthenics.core.domain.avatar.AnimeHair
import com.esf.calisthenics.core.domain.avatar.AnimeLook
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.skills.PictoPoint
import com.esf.calisthenics.core.domain.skills.PictoLimb
import com.esf.calisthenics.core.domain.skills.PictoProp
import com.esf.calisthenics.core.domain.skills.Pictogram
import com.esf.calisthenics.core.domain.skills.SkillPictograms
import com.esf.calisthenics.core.domain.story.ChapterPanel
import com.esf.calisthenics.core.domain.story.WeekChapter
import com.esf.calisthenics.core.model.Bottom
import com.esf.calisthenics.core.model.HairCut
import com.esf.calisthenics.core.model.Headwear
import com.esf.calisthenics.core.model.Top
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private val PAPER = Color(0xFFF5EFE1)
private val INK = Color(0xFF15120F)
private val GOLD = Color(0xFFE8A91F)
private val PENCIL = Color(0xFF8C867B)

/**
 * A training week as a printed manga page: ink, screentone and one spot of gold on the key moment. Everything is drawn from
 * lines and shapes, so a panel can be drawn again larger and stays sharp. Slow (tens of thousands of dots): call it away
 * from the main thread, with a [TextMeasurer] that has no cache.
 */
object MangaArt {
    const val WIDTH = 1080
    const val HEIGHT = 1620
    private const val W = 1080f
    private const val TOP = 172f
    private const val BOTTOM = 1556f

    /** The corners of a panel, clockwise from the top left. */
    private class Quad(val a: Offset, val b: Offset, val c: Offset, val d: Offset) {
        val path = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }
        val box = Rect(min(a.x, d.x), min(a.y, b.y), max(b.x, c.x), max(c.y, d.y))
        /** The largest upright box that is inside for sure: for text. */
        val inner = Rect(max(a.x, d.x), max(a.y, b.y), min(b.x, c.x), min(c.y, d.y))
        fun has(p: Offset): Boolean { val q = listOf(a, b, c, d); return q.indices.all { i -> val s = q[i]; val e = q[(i + 1) % 4]; (e.x - s.x) * (p.y - s.y) - (e.y - s.y) * (p.x - s.x) >= 0 } }
    }

    /** Rows of unequal height with slanted gaps. The key moment always has a row of its own, as wide as the paper. */
    private fun layout(c: WeekChapter): List<Quad> {
        val n = c.panels.size
        val key = c.panels.indexOfFirst { it.importance == 3 }
        val rows: List<Pair<List<Int>, Float>> = when {
            n >= 5 && key == 1 -> listOf(listOf(0) to .18f, listOf(1) to .39f, listOf(2, 3) to .25f, listOf(4) to .18f)
            n >= 5 && key == 2 -> listOf(listOf(0, 1) to .30f, listOf(2) to .41f, listOf(3, 4) to .29f)
            n >= 5 -> listOf(listOf(0) to .16f, listOf(1, 2) to .30f, listOf(3) to .37f, listOf(4) to .17f)
            n == 4 && key == 1 -> listOf(listOf(0) to .21f, listOf(1) to .47f, listOf(2, 3) to .32f)
            n == 4 -> listOf(listOf(0, 1) to .32f, listOf(2) to .46f, listOf(3) to .22f)
            n == 3 -> listOf(listOf(0) to .25f, listOf(1) to .51f, listOf(2) to .24f)
            else -> listOf(listOf(0) to .7f, listOf(1) to .3f)
        }
        val mirror = if (c.weekStartDay / 7 % 2 == 0L) 1f else -1f
        val out = arrayOfNulls<Quad>(n)
        var y = TOP
        var slant = 0f
        rows.forEachIndexed { r, (cells, share) ->
            val end = y + (BOTTOM - TOP) * share
            val next = if (r == rows.lastIndex) 0f else mirror * (if (r % 2 == 0) 26f else -20f)
            val top = y + if (r == 0) 0f else 11f
            val foot = end - if (r == rows.lastIndex) 0f else 11f
            // A line across the page at height [h], leaning by [s].
            fun at(x: Float, h: Float, s: Float) = Offset(x, h + s * (x / W * 2 - 1))
            val wide = c.panels[cells[0]].importance == 3
            val left = if (wide) -14f else 40f
            val right = if (wide) W + 14f else W - 40f
            if (cells.size == 1) out[cells[0]] = Quad(at(left, top, slant), at(right, top, slant), at(right, foot, next), at(left, foot, next))
            else {
                val m = W * if (c.panels[cells[0]].importance >= c.panels[cells[1]].importance) .55f else .44f
                val lean = 34f * mirror
                out[cells[0]] = Quad(at(left, top, slant), at(m + lean - 7, top, slant), at(m - lean - 7, foot, next), at(left, foot, next))
                out[cells[1]] = Quad(at(m + lean + 7, top, slant), at(right, top, slant), at(right, foot, next), at(m - lean + 7, foot, next))
            }
            y = end; slant = next
        }
        return out.map { it!! }
    }

    /** The panel under a point of the page, both from 0 to 1. */
    fun panelAt(chapter: WeekChapter, x: Float, y: Float): Int? = layout(chapter).indexOfFirst { it.has(Offset(x * W, y * HEIGHT)) }.takeIf { it >= 0 }

    fun render(chapter: WeekChapter, spec: AvatarSpec, look: AnimeLook, measurer: TextMeasurer): ImageBitmap =
        picture(Rect(0f, 0f, W, HEIGHT.toFloat()), 1f) { Page(this, chapter, spec, look, measurer).draw(layout(chapter)) }

    /** One panel drawn large. Only the key moment, which leaves its frame, brings a little of its neighbours. */
    fun panel(chapter: WeekChapter, index: Int, spec: AvatarSpec, look: AnimeLook, measurer: TextMeasurer): ImageBitmap {
        val quads = layout(chapter)
        val b = quads[index].box
        val area = Rect(max(0f, b.left - 24), b.top - (if (chapter.panels[index].importance == 3) 74 else 24), min(W, b.right + 24), b.bottom + 24)
        return picture(area, min(1.9f, 1200f / area.width)) {
            if (chapter.panels[index].importance == 3) Page(this, chapter, spec, look, measurer).draw(quads)
            else {
                drawRect(PAPER, area.topLeft, area.size)
                clipPath(quads[index].path) { Page(this, chapter, spec, look, measurer).draw(quads) }
                drawPath(quads[index].path, INK, style = Stroke(6f))
            }
        }
    }

    /** Before the first training: the same paper, still in pencil. */
    fun blank(measurer: TextMeasurer): ImageBitmap = picture(Rect(0f, 0f, W, HEIGHT.toFloat()), 1f) { pencilPage(measurer) }

    private fun picture(area: Rect, k: Float, draw: DrawScope.() -> Unit): ImageBitmap = ImageBitmap((area.width * k).toInt(), (area.height * k).toInt()).also {
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(it.width.toFloat(), it.height.toFloat())) {
            scale(k, Offset.Zero) { translate(-area.left, -area.top) { draw() } }
        }
    }

    // --- the page ---

    private class Page(val s: DrawScope, val c: WeekChapter, val spec: AvatarSpec, val look: AnimeLook, val words: TextMeasurer) {
        private val body = InkAthlete(spec, look)

        fun draw(quads: List<Quad>) = with(s) {
            paper(c.weekStartDay)
            header()
            val figures = c.panels.map { p -> if (p.kind == ChapterPanel.Kind.EFFORT || p.kind == ChapterPanel.Kind.TURN || p.importance == 3) p.moveId?.let { id -> SkillPictograms.forSkill(id)?.let { id to it } } else null }
            val captions = c.panels.indices.map { caption(c.panels[it], quads[it]) }
            val boxes = captions.map { t -> Size((0 until t.lineCount).maxOf { t.getLineRight(it) } + 36f, t.size.height + 22f) }
            val places = c.panels.indices.map { i -> figures[i]?.let { (_, pic) -> place(pic, quads[i], c.panels[i].importance == 3, boxes[i].height) } }
            c.panels.forEachIndexed { i, p ->
                val q = quads[i]
                clipPath(q.path) {
                    scene(p, q, places[i], boxes[i].height, Random(c.weekStartDay * 31 + i))
                    if (p.importance < 3) places[i]?.let { with(body) { athlete(figures[i]!!.second, figures[i]!!.first, it.first, it.second, light(p.hour)) } }
                }
                drawPath(q.path, INK, style = Stroke(6f, join = StrokeJoin.Miter))
            }
            // The key moment breaks out of its frame, over its neighbours.
            c.panels.forEachIndexed { i, p -> if (p.importance == 3) places[i]?.let { props(figures[i]!!.second, it.first, it.second, quads[i].box, false, true); with(body) { athlete(figures[i]!!.second, figures[i]!!.first, it.first, it.second, light(p.hour)) } } }
            c.panels.forEachIndexed { i, p ->
                val busy = places[i]?.let { (k, o) -> figures[i]!!.second.let { f -> f.limbs.flatMap { l -> listOf(l.a, l.b, PictoPoint((l.a.x + l.b.x) / 2, (l.a.y + l.b.y) / 2)) } + f.head + f.head }.map { Offset(o.x + it.x * k, o.y + it.y * k) } }
                letter(p, quads[i], busy.orEmpty(), captions[i], boxes[i])
            }
        }

        /** Where the figure stands: units to pixels and the place of its zero. */
        private fun place(pic: Pictogram, q: Quad, key: Boolean, caption: Float): Pair<Float, Offset> {
            val ps = pic.limbs.flatMap { listOf(it.a, it.b) } + pic.head
            val x0 = ps.minOf { it.x } - 7; val x1 = ps.maxOf { it.x } + 7
            val y0 = ps.minOf { it.y } - 7; val y1 = ps.maxOf { it.y } + 4
            val tall = !grounded(pic) && y1 - y0 > (x1 - x0) * 1.3f
            // Under its caption. A tall figure in the air goes out of the frame at the feet, to be seen from close by.
            val box = if (key) q.box else q.box.copy(top = q.inner.top + caption + 26).let { if (tall) it.copy(bottom = it.bottom + it.height * .45f) else it }
            val k = min(box.width * (if (key) .8f else .86f) / (x1 - x0), box.height * (if (key) 1.04f else .92f) / (y1 - y0)).coerceAtMost(if (key) 15f else 9f)
            // A big figure in a wide frame stands off the middle, so that the caption has air.
            val cx = box.center.x + if (box.width > (x1 - x0) * k * 1.7f) box.width * .1f else 0f
            val foot = box.bottom - box.height * (if (key) .05f else .06f)
            val low = if (grounded(pic)) foot else foot - ((box.height * .94f - (y1 - y0) * k) / 2).coerceAtLeast(0f)
            return k to Offset(cx - (x0 + x1) / 2 * k, low - y1 * k)
        }

        private fun light(hour: Int) = if (hour in 5..12) -1f else 1f

        private fun DrawScope.header() {
            val tag = text("CHAPTER ${c.number}", 34f, FontWeight.Black, PAPER, spread = .08f)
            drawRect(INK, Offset(40f, 44f), Size(tag.size.width + 32f, 50f))
            drawText(tag, topLeft = Offset(56f, 44f + (50 - tag.size.height) / 2f))
            val dates = text(c.dates, 30f, FontWeight.Bold, INK)
            drawText(dates, topLeft = Offset(W - 40 - dates.size.width, 52f))
            drawText(text(c.title.uppercase(), 58f, FontWeight.Black, INK, 1000f), topLeft = Offset(38f, 95f))
            val end = text("ESF CALISTHENICS", 24f, FontWeight.Bold, INK, spread = .14f)
            drawText(end, topLeft = Offset(40f, 1572f))
            val page = text("${c.number}", 26f, FontWeight.Black, INK)
            drawText(page, topLeft = Offset(W - 40 - page.size.width, 1571f))
        }

        /** One line, made smaller until it fits [room]. */
        private fun text(t: String, size: Float, weight: FontWeight, color: Color, room: Float = 4000f, spread: Float = 0f, style: FontStyle = FontStyle.Normal): TextLayoutResult {
            var px = size
            while (true) {
                val r = words.measure(t, TextStyle(color, px.sp, weight, style, letterSpacing = spread.em), softWrap = false, maxLines = 1, layoutDirection = LayoutDirection.Ltr, density = Density(1f))
                if (r.size.width <= room || px < 14f) return r
                px *= .94f
            }
        }

        /** A caption breaks where the sentence does. */
        private fun caption(p: ChapterPanel, q: Quad): TextLayoutResult {
            val line = p.line.replaceFirst(". ", ".\n").replaceFirst(": ", ":\n")
            var px = 38f
            while (true) {
                val t = words.measure(line, TextStyle(INK, px.sp, FontWeight.Bold, lineHeight = (px * 1.18f).sp), constraints = Constraints(maxWidth = min(560f, q.inner.width - 70).toInt()), layoutDirection = LayoutDirection.Ltr, density = Density(1f))
                if (t.lineCount <= 2 || px < 32f) return t
                px -= 1f
            }
        }

        /** The caption and, in two panels, the number: each in the corner with the most room. */
        private fun DrawScope.letter(p: ChapterPanel, q: Quad, busy: List<Offset>, cap: TextLayoutResult, box: Size) {
            val r = q.inner.let { Rect(max(it.left, 40f) + 16, it.top + 16, min(it.right, W - 40) - 16, it.bottom - 16) }
            fun corners(w: Float, h: Float) = listOf(Offset(r.left, r.top), Offset(r.right - w, r.top), Offset(r.left, r.bottom - h), Offset(r.right - w, r.bottom - h)).map { Rect(it, Size(w, h)) }
            fun cost(b: Rect) = busy.sumOf { o -> val dx = max(0f, max(b.left - o.x, o.x - b.right)); val dy = max(0f, max(b.top - o.y, o.y - b.bottom)); exp(-(dx * dx + dy * dy) / 4200.0) }
            val (w, h) = box
            // Read first: at equal room, the upper left.
            val at = if (p.importance < 3) corners(w, h)[0] else corners(w, h).withIndex().minBy { cost(it.value) + it.index * .12 }.value
            val big = p.big?.takeIf { p.importance == 3 || p.importance == 2 && q.box.width > 700 }
            if (big != null) {
                val key = p.importance == 3
                val style = TextStyle(INK, (if (key) 150 else 84).sp, FontWeight.Black, FontStyle.Italic, letterSpacing = (-.03).em)
                val number = big.substringBefore(' ').let { if (it == "×") big else it }
                val unit = if (number == big) "" else big.substringAfter(' ')
                val m = words.measure(number, style, density = Density(1f), layoutDirection = LayoutDirection.Ltr)
                val u = words.measure(unit, style.copy(fontSize = (if (key) 60 else 40).sp), density = Density(1f), layoutDirection = LayoutDirection.Ltr)
                val bw = m.size.width + u.size.width + 24f
                val spot = corners(bw, m.size.height * .86f).filter { !it.overlaps(at.inflate(10f)) }.minByOrNull(::cost)
                if (spot != null) rotate(-5f, spot.center) {
                    listOf(m to spot.topLeft, u to Offset(spot.left + m.size.width + 12, spot.top + m.firstBaseline - u.firstBaseline)).forEach { (t, o) ->
                        drawText(t, INK, o + Offset(5f, 6f), drawStyle = Stroke(if (key) 26f else 18f, join = StrokeJoin.Round))
                        drawText(t, PAPER, o, drawStyle = Stroke(if (key) 16f else 11f, join = StrokeJoin.Round))
                        drawText(t, if (key) GOLD else INK, o)
                        if (key) drawText(t, INK, o, drawStyle = Stroke(3.5f, join = StrokeJoin.Round))
                    }
                }
            }
            drawRect(INK, at.topLeft + Offset(6f, 7f), at.size)
            drawRect(PAPER, at.topLeft, at.size)
            drawRect(INK, at.topLeft, at.size, style = Stroke(4f))
            drawText(cap, topLeft = at.topLeft + Offset(18f, 11f))
        }

        // --- what is behind ---

        private fun DrawScope.scene(p: ChapterPanel, q: Quad, at: Pair<Float, Offset>?, caption: Float, r: Random) {
            val b = q.box
            when {
                at != null -> {
                    val pic = SkillPictograms.forSkill(p.moveId!!)!!
                    val hip = pic.limbs[1]
                    val heart = Offset(at.second.x + (hip.a.x + hip.b.x) / 2 * at.first, at.second.y + (hip.a.y + hip.b.y) / 2 * at.first)
                    val ground = if (grounded(pic)) at.second.y + 91.5f * at.first else b.bottom + 400
                    val night = p.hour !in 6..19
                    drawRect(if (night) INK else PAPER, b.topLeft, b.size)
                    if (p.importance == 3) {
                        // The one warm light of the page.
                        val glow = min(b.width, b.height) * .46f
                        drawCircle(GOLD, glow, heart)
                        dots(Rect(heart, glow * 1.55f), 13f, GOLD) { x, y -> (1.5f - hypot(x - heart.x, y - heart.y) / glow).coerceIn(0f, .5f) * 1.9f }
                        focus(heart, glow * 1.12f, b, r, if (night) PAPER else INK, 150)
                    } else {
                        if (!night) dots(b, 11f, INK) { _, y -> ((b.bottom - y) / b.height - .45f) * .5f }
                        focus(heart, min(b.width, b.height) * .47f, b, r, if (night) PAPER else INK, 90)
                    }
                    if (ground < b.bottom) ground(ground, b, r, night)
                    props(pic, at.first, at.second, b, night, if (p.importance == 3) false else null)
                }
                p.kind == ChapterPanel.Kind.CLOSING -> face(b, p.hour)
                p.kind == ChapterPanel.Kind.REST -> { sky(b, p.hour, r, b.bottom - b.height * .16f); restingBar(b, max(b.top + b.height * .46f, q.inner.top + caption + 52), r) }
                else -> {
                    val ground = b.bottom - b.height * .15f
                    sky(b, p.hour, r, ground); town(b, ground, r, p.hour); arriving(b, ground)
                }
            }
        }

        /** Wedges of ink that point at [to] and leave [clear] around it. */
        private fun DrawScope.focus(to: Offset, clear: Float, b: Rect, r: Random, color: Color, n: Int) {
            val far = hypot(b.width, b.height)
            val lines = Path()
            for (i in 0 until n) {
                val a = (i + r.nextFloat() * .9f) / n * 2 * PI.toFloat()
                val from = clear * (1.05f + r.nextFloat() * r.nextFloat() * 1.2f)
                val half = (.0035f + r.nextFloat() * r.nextFloat() * .018f)
                val tip = to + Offset(cos(a), sin(a)) * from
                lines.moveTo(tip.x, tip.y); (to + Offset(cos(a - half), sin(a - half)) * far).let { lines.lineTo(it.x, it.y) }
                (to + Offset(cos(a + half), sin(a + half)) * far).let { lines.lineTo(it.x, it.y) }; lines.close()
            }
            drawPath(lines, color)
        }

        private fun DrawScope.ground(y: Float, b: Rect, r: Random, night: Boolean) {
            val line = if (night) PAPER else INK
            drawRect(if (night) INK else PAPER, Offset(b.left, y), Size(b.width, b.bottom - y + 30))
            drawLine(line, Offset(b.left, y), Offset(b.right, y), 5f)
            repeat((b.width / 9).toInt()) {
                val x = b.left + r.nextFloat() * b.width; val dy = 6 + r.nextFloat() * (b.bottom - y)
                drawLine(line, Offset(x, y + dy), Offset(x + 14 + r.nextFloat() * 60, y + dy), 1f + r.nextFloat() * 2.5f, StrokeCap.Round)
            }
        }

        /** [bars]: true draws only the bars, which can leave the frame with the figure; false all the rest; null everything. */
        private fun DrawScope.props(pic: Pictogram, k: Float, o: Offset, b: Rect, night: Boolean, bars: Boolean? = null) {
            val edge = if (night) PAPER else INK
            pic.props.filter { bars == null || bars == (it.a != it.b && abs(it.a.x - it.b.x) > 2 && it.a.y < 80) }.forEach { pr ->
                val s = Offset(o.x + pr.a.x * k, o.y + pr.a.y * k); val e = Offset(o.x + pr.b.x * k, o.y + pr.b.y * k)
                when {
                    pr.a.y >= 90 && pr.b.y >= 90 && abs(e.x - s.x) > 30 * k -> Unit // the floor is drawn already
                    pr.a == pr.b -> {
                        // A bar seen from its end, on its post.
                        drawLine(edge, s, Offset(s.x, b.bottom + 200), 3.4f * k); drawLine(if (night) INK else PAPER, s, Offset(s.x, b.bottom + 200), 2.4f * k)
                        dots(Rect(s.x, s.y, s.x + 1.2f * k, b.bottom + 20), 9f, edge) { _, _ -> .5f }
                        drawCircle(PAPER, 2.7f * k, s); drawCircle(INK, 2.1f * k, s); drawCircle(PAPER, .5f * k, s + Offset(-.7f * k, -.7f * k))
                    }
                    else -> {
                        val tall = abs(e.x - s.x) < 2 * k && abs(e.y - s.y) > 60 * k
                        val s2 = if (tall) Offset(s.x, b.top - 40) else s
                        val e2 = if (tall) Offset(e.x, b.bottom + 40) else e
                        val w = max(pr.width, 2.2f) * k
                        drawLine(PAPER, s2, e2, w + 10, StrokeCap.Round); drawLine(INK, s2, e2, w, StrokeCap.Round)
                        val side = if (tall) Offset(-w * .22f, 0f) else Offset(0f, -w * .22f)
                        drawLine(PAPER, s2 + side, e2 + side, w * .18f, StrokeCap.Round)
                    }
                }
            }
        }

        /** The sky of that hour: dots for light, solid ink for the night. */
        private fun DrawScope.sky(b: Rect, hour: Int, r: Random, ground: Float) {
            val night = hour >= 21 || hour < 5
            val low = hour in 5..7 || hour in 17..20
            drawRect(if (night) INK else PAPER, b.topLeft, b.size)
            val sun = Offset(b.left + b.width * (if (hour < 13) .74f else .3f), if (low) ground - b.height * .1f else b.top + b.height * .3f)
            if (night) {
                repeat((b.width * b.height / 5200).toInt()) { drawCircle(PAPER, 1.2f + r.nextFloat().let { it * it * it } * 4, Offset(b.left + r.nextFloat() * b.width, b.top + r.nextFloat() * (ground - b.top))) }
                val m = Offset(sun.x, b.top + b.height * .32f); val mr = b.height * .13f
                drawCircle(PAPER, mr, m); drawCircle(INK, mr * .92f, m + Offset(-mr * .42f, -mr * .2f))
                dots(Rect(b.left, ground - b.height * .5f, b.right, ground), 11f, PAPER) { _, y -> (1 - (ground - y) / (b.height * .5f)) * .55f }
            } else {
                val size = b.height * if (low) .26f else .13f
                dots(b, 11f, INK) { x, y ->
                    val t = (y - b.top) / (ground - b.top)
                    val halo = hypot(x - sun.x, y - sun.y) / (size * 3.4f)
                    (if (low) .42f - .4f * t else .24f - .26f * t) * halo.coerceIn(0f, 1f).let { it * it }
                }
                if (low) for (i in 0 until 26) {
                    val a = PI.toFloat() * (1 + (i + .5f) / 26); val from = size * (1.25f + r.nextFloat() * .3f)
                    drawLine(INK, sun + Offset(cos(a), sin(a)) * from, sun + Offset(cos(a), sin(a)) * (from + size * (.5f + r.nextFloat() * 1.6f)), 2.5f, StrokeCap.Round)
                }
                drawCircle(PAPER, size, sun); drawCircle(INK, size, sun, style = Stroke(4f))
            }
            repeat(if (b.width > 700) 3 else 2) { cloud(Offset(b.left + b.width * (.12f + .38f * it + r.nextFloat() * .1f), b.top + b.height * (.24f + .24f * r.nextFloat())), b.height * (.11f + .07f * r.nextFloat()), r, night) }
        }

        private fun DrawScope.cloud(at: Offset, h: Float, r: Random, night: Boolean) {
            val puffs = List(6) { i -> Rect(at + Offset((i - 2.5f) * h * .62f, -sin((i + .5f) / 6 * PI.toFloat()) * h * .55f), h * (.3f + .24f * sin((i + .5f) / 6 * PI.toFloat()) + r.nextFloat() * .06f)) }
            val base = Rect(puffs.first().left, at.y, puffs.last().right, at.y + h * .3f)
            fun each(grow: Float, c: Color) { puffs.forEach { drawCircle(c, it.width / 2 + grow, it.center) }; drawRoundRect(c, base.topLeft - Offset(grow, grow), Size(base.width + grow * 2, base.height + grow * 2), CornerRadius(h * .2f)) }
            if (!night) each(4f, INK)
            each(0f, PAPER)
            dots(Rect(base.left + h * .2f, at.y - h * .1f, base.right - h * .2f, base.bottom), 9f, INK) { _, y -> (y - at.y + h * .1f) / (h * .4f) * .42f }
        }

        private fun DrawScope.town(b: Rect, ground: Float, r: Random, hour: Int) {
            val night = hour >= 21 || hour < 5
            for (row in 0..1) {
                var x = b.left - 20
                while (x < b.right) {
                    val w = b.width * (.05f + r.nextFloat() * .06f); val h = b.height * ((if (row == 0) .22f else .1f) + r.nextFloat() * .16f)
                    val house = Rect(x, ground - h, x + w, ground)
                    if (row == 0) { drawRect(if (night) INK else PAPER, house.topLeft, house.size); dots(house, 8f, if (night) PAPER else INK) { _, _ -> .2f } }
                    else {
                        drawRect(INK, house.topLeft, house.size)
                        var wy = house.top + 12
                        while (wy < ground - 16) { var wx = house.left + 10; while (wx < house.right - 12) { if (r.nextInt(3) == 0) drawRect(PAPER, Offset(wx, wy), Size(6f, 8f)); wx += 15 }; wy += 19 }
                    }
                    x += w + if (row == 0) 0f else r.nextFloat() * b.width * .09f
                }
            }
            drawRect(PAPER, Offset(b.left, ground), Size(b.width, b.bottom - ground)); drawLine(INK, Offset(b.left, ground), Offset(b.right, ground), 4f)
        }

        /** The athlete, small, walks up to the bar with a bag on the shoulder. */
        private fun DrawScope.arriving(b: Rect, ground: Float) {
            val k = b.height * .0068f
            val bar = b.left + b.width * .92f
            for (x in listOf(bar - 30 * k, bar)) { drawLine(PAPER, Offset(x, ground), Offset(x, ground - 88 * k), 13f); drawLine(INK, Offset(x, ground), Offset(x, ground - 88 * k), 7f) }
            drawLine(PAPER, Offset(bar - 34 * k, ground - 86 * k), Offset(bar + 4 * k, ground - 86 * k), 13f); drawLine(INK, Offset(bar - 34 * k, ground - 86 * k), Offset(bar + 4 * k, ground - 86 * k), 7f)
            val o = Offset(b.left + b.width * .7f - 50 * k, ground - 91.5f * k)
            // The long shadow of a low sun.
            drawOval(INK, Offset(o.x + 2 * k, ground + 2), Size(60 * k, 5f * k))
            with(body) { athlete(WALK, "walk", k, o, 1f, shadowOnly = true) }
            drawOval(PAPER, Offset(o.x + 32 * k, o.y + 40 * k), Size(17 * k, 15 * k)); drawOval(INK, Offset(o.x + 32.7f * k, o.y + 40.7f * k), Size(15.6f * k, 13.6f * k))
            drawLine(INK, Offset(o.x + 38 * k, o.y + 42 * k), Offset(o.x + 54 * k, o.y + 28 * k), 1.6f * k)
        }

        /** The day off: the bar waits, with a towel on it. */
        private fun DrawScope.restingBar(b: Rect, y: Float, r: Random) {
            val ground = b.bottom - b.height * .16f
            drawRect(PAPER, Offset(b.left, ground), Size(b.width, b.bottom - ground + 20)); drawLine(INK, Offset(b.left, ground), Offset(b.right, ground), 4f)
            val x0 = b.left + b.width * .2f; val x1 = b.left + b.width * .8f
            for (x in listOf(x0, x1)) {
                drawLine(INK, Offset(x, ground), Offset(x + b.width * .12f, b.bottom), 12f)
                drawLine(PAPER, Offset(x, y), Offset(x, ground), 24f); drawLine(INK, Offset(x, y), Offset(x, ground), 14f); drawLine(PAPER, Offset(x - 3, y + 8), Offset(x - 3, ground), 2.5f)
            }
            drawLine(PAPER, Offset(x0 - 24, y), Offset(x1 + 24, y), 24f, StrokeCap.Round); drawLine(INK, Offset(x0 - 24, y), Offset(x1 + 24, y), 14f, StrokeCap.Round); drawLine(PAPER, Offset(x0 - 20, y - 3), Offset(x1 + 20, y - 3), 2.5f)
            val w = b.width * .15f; val l = (ground - y) * .56f; val tx = b.left + b.width * .52f
            val towel = Path().apply { moveTo(tx, y - 9); lineTo(tx + w, y - 9); cubicTo(tx + w + 7, y + l * .4f, tx + w - 8, y + l * .7f, tx + w + 3, y + l); quadraticTo(tx + w * .5f, y + l + 11, tx - 4, y + l - 5); cubicTo(tx + 7, y + l * .6f, tx - 7, y + l * .3f, tx, y - 9); close() }
            drawPath(towel, PAPER)
            clipPath(towel) {
                dots(Rect(tx + w * .5f, y, tx + w + 10, y + l + 14), 8f, INK) { x, _ -> (x - tx - w * .5f) / w }
                drawLine(INK, Offset(tx - 9, y + l * .8f), Offset(tx + w + 9, y + l * .83f), 7f)
                for (i in 1..3) drawLine(INK, Offset(tx + w * i * .24f, y + 6), Offset(tx + w * i * .24f + 4, y + l * (.25f + r.nextFloat() * .3f)), 2.5f, StrokeCap.Round)
            }
            drawPath(towel, INK, style = Stroke(4.5f, join = StrokeJoin.Round))
        }

        /** The athlete's own portrait, printed: its dark parts turn to ink, its middle tones to dots. */
        private fun DrawScope.face(b: Rect, hour: Int) {
            val n = 3 // samples in one unit of the portrait
            val img = ImageBitmap(200 * n, 240 * n)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(200f * n, 240f * n)) {
                scale(n.toFloat(), Offset.Zero) { drawPortrait(spec, look.copy(aura = 0, speedLines = false), null, .25f, false) }
            }
            val px = img.toPixelMap()
            fun argb(i: Int) = px.buffer[px.bufferOffset + i % px.width + i / px.width * px.stride]
            val light = FloatArray(px.width * px.height) { argb(it).let { c -> if (c ushr 24 < 128) 2f else ((c shr 16 and 255) * .3f + (c shr 8 and 255) * .59f + (c and 255) * .11f) / 255f } }
            // From the brows to the chin in a low panel, the whole head in a tall one. The caption has the left side.
            val low = b.width > b.height * 2
            val k = b.height / if (low) 88f else 124f
            val o = Offset(b.left + b.width * (if (low) .7f else .56f) - 100 * k, if (low) b.center.y - 110 * k else b.bottom - 176 * k)
            // Ink behind the head, and the hair darkest of all.
            drawRect(INK, b.topLeft, b.size)
            focus(Offset(o.x + 100 * k, b.center.y), 46 * k, b, Random(hour + 7), PAPER, 90)
            fun part(f: (Float) -> Float) = smooth(loops(FloatArray(light.size) { f(light[it]) }, px.width, px.height), k / n, o)
            val head = part { if (it > 1.5f) -1f else 1f }
            drawPath(head, PAPER, style = Stroke(10f, join = StrokeJoin.Round)); drawPath(head, PAPER)
            // The dots leave the pen lines alone: a tone is the lightest one close by.
            val step = n
            fun tone(x: Float, y: Float): Float {
                val i = ((x - o.x) / k * n).toInt(); val j = ((y - o.y) / k * n).toInt()
                var t = 0f
                for (dj in -step..step step n) for (di in -step..step step n) if (i + di in 0 until px.width && j + dj in 0 until px.height) t = max(t, light[(j + dj) * px.width + i + di])
                return t
            }
            val skin = AvatarPalette.skin(spec).let { it.red * .3f + it.green * .59f + it.blue * .11f }
            val base = body.skinTone
            clipPath(head) { dots(b, 7f, INK) { x, y -> tone(x, y).let { t -> if (t > skin * 1.12f) 0f else (base + (skin * .97f - t) * 1.1f).coerceIn(0f, .55f) } } }
            val pen = min(.34f, skin * .66f)
            drawPath(part { pen - it }, INK)
        }
    }

    private fun PictoPoint.to(x: Float, y: Float, a: Float, b: Float) = PictoLimb(this, PictoPoint(x, y), a, b)
    private val WALK = PictoPoint(55f, 33f).let { n ->
        val hip = PictoPoint(52f, 57f)
        Pictogram(PictoPoint(58f, 22.5f), 8.4f, listOf(
            n.to(58f, 22.5f, 8f, 7f), n.to(52f, 57f, 18f, 14.5f),
            n.to(62f, 43f, 9f, 7f), PictoPoint(62f, 43f).to(68f, 52f, 7f, 5.2f), n.to(47f, 44f, 9f, 7f), PictoPoint(47f, 44f).to(51f, 34f, 7f, 5.2f),
            hip.to(63f, 71f, 12.5f, 8.8f), PictoPoint(63f, 71f).to(66f, 89f, 8.6f, 5.4f), hip.to(48f, 74f, 12.5f, 8.8f), PictoPoint(48f, 74f).to(37f, 87f, 8.6f, 5.4f),
        ), listOf(PictoProp(PictoPoint(6f, 92f), PictoPoint(94f, 92f), 2.6f)))
    }

    private fun DrawScope.paper(seed: Long) {
        drawRect(PAPER, Offset.Zero, Size(W, HEIGHT.toFloat()))
        val r = Random(seed)
        repeat(1500) { val p = Offset(r.nextFloat() * W, r.nextFloat() * HEIGHT); drawLine(Color(0xFF8A7650).copy(alpha = .05f + r.nextFloat() * .09f), p, p + Offset(r.nextFloat() * 14 - 7, r.nextFloat() * 8 - 4), 1.4f) }
    }

    private fun DrawScope.pencilPage(words: TextMeasurer) {
        paper(1)
        val r = Random(4)
        fun line(a: Offset, b: Offset, w: Float = 2.6f) = repeat(2) {
            fun j() = Offset(r.nextFloat() * 8 - 4, r.nextFloat() * 8 - 4)
            val d = (b - a) / hypot(b.x - a.x, b.y - a.y) * 10f
            val p = Path().apply { (a - d + j()).let { moveTo(it.x, it.y) }; val m = (a + b) / 2f + j(); (b + d + j()).let { quadraticTo(m.x, m.y, it.x, it.y) } }
            drawPath(p, PENCIL.copy(alpha = .55f), style = Stroke(w, cap = StrokeCap.Round))
        }
        fun frame(p: List<Offset>) = p.indices.forEach { line(p[it], p[(it + 1) % p.size]) }
        frame(listOf(Offset(40f, 172f), Offset(1040f, 172f), Offset(1040f, 470f), Offset(40f, 430f)))
        frame(listOf(Offset(40f, 454f), Offset(1040f, 494f), Offset(1040f, 1130f), Offset(40f, 1170f)))
        frame(listOf(Offset(40f, 1194f), Offset(560f, 1174f), Offset(500f, 1556f), Offset(40f, 1556f)))
        frame(listOf(Offset(584f, 1173f), Offset(1040f, 1154f), Offset(1040f, 1556f), Offset(524f, 1556f)))
        // The first figure, as every drawing starts: balls and lines.
        val pic = SkillPictograms.forSkill("pistol") ?: return
        val k = 8.6f; val o = Offset(290f, 330f)
        fun at(p: PictoPoint) = Offset(o.x + p.x * k, o.y + p.y * k)
        pic.limbs.forEach { l ->
            line(at(l.a), at(l.b), 3.4f)
            for (q in listOf(l.a to l.wa, l.b to l.wb)) repeat(2) { drawCircle(PENCIL.copy(alpha = .5f), q.second * k * .44f + r.nextFloat() * 4, at(q.first), style = Stroke(2.2f)) }
        }
        repeat(3) { drawCircle(PENCIL.copy(alpha = .5f), 44f + r.nextFloat() * 6, at(pic.head) + Offset(r.nextFloat() * 6, r.nextFloat() * 6), style = Stroke(2.4f)) }
        line(Offset(70f, 1112f), Offset(1010f, 1108f))
        line(Offset(90f, 385f), Offset(1000f, 405f)); repeat(3) { drawCircle(PENCIL.copy(alpha = .45f), 60f + it * 3, Offset(800f, 390f), style = Stroke(2f)) }
        for (i in 0..13) line(Offset(70f + i * 30, 1520f), Offset(110f + i * 30, 1450f), 2f)
        val t = words.measure("Chapter 1 starts with your next training", TextStyle(INK, 66.sp, FontWeight.Black, lineHeight = 78.sp), constraints = Constraints(maxWidth = 480), density = Density(1f), layoutDirection = LayoutDirection.Ltr)
        drawText(t, topLeft = Offset(90f, 540f))
        drawText(words.measure("CHAPTER 1", TextStyle(PENCIL, 60.sp, FontWeight.Black), density = Density(1f), layoutDirection = LayoutDirection.Ltr), topLeft = Offset(40f, 70f))
    }
}

private fun grounded(pic: Pictogram) = pic.props.any { it.a.y >= 90 && it.b.y >= 90 && abs(it.a.x - it.b.x) > 30 } || pic.limbs.maxOf { it.b.y } < 0

/** Screentone: dots on a turned grid. [amount]: 0 paper to 1 almost solid. */
private fun DrawScope.dots(area: Rect, pitch: Float, color: Color, amount: (Float, Float) -> Float) {
    val h = pitch * .7071f
    var j = (area.top / h).toInt() - 1
    while (j * h < area.bottom + pitch) {
        var x = ((area.left / (2 * h)).toInt() - 1) * 2 * h + if (j % 2 == 0) 0f else h
        while (x < area.right + pitch) {
            val a = if (x < area.left || j * h < area.top || x > area.right || j * h > area.bottom) 0f else amount(x, j * h)
            if (a > .02f) drawCircle(color, h * sqrt(min(a, 1f)) * .9f, Offset(x, j * h))
            x += 2 * h
        }
        j++
    }
}

/** The lines around the places where [f] is above 0, each closed, in grid steps: x, y, x, y. The inside is on their left. */
private fun loops(f: FloatArray, w: Int, h: Int): List<FloatArray> {
    // Every edge of the grid that is crossed leads to one other: from the edge a line comes in to the edge it leaves by.
    val next = IntArray(w * h * 2) { -1 }
    fun v(i: Int, j: Int) = if (i == 0 || j == 0 || i == w - 1 || j == h - 1) -1f else f[j * w + i]
    for (j in 0 until h - 1) for (i in 0 until w - 1) {
        val c = (if (v(i, j) > 0) 1 else 0) or (if (v(i + 1, j) > 0) 2 else 0) or (if (v(i + 1, j + 1) > 0) 4 else 0) or (if (v(i, j + 1) > 0) 8 else 0)
        if (c == 0 || c == 15) continue
        val t = 2 * (j * w + i); val l = t + 1; val b = 2 * ((j + 1) * w + i); val r = 2 * (j * w + i + 1) + 1
        when (c) {
            1 -> next[l] = t; 2 -> next[t] = r; 4 -> next[r] = b; 8 -> next[b] = l
            3 -> next[l] = r; 6 -> next[t] = b; 12 -> next[r] = l; 9 -> next[b] = t
            7 -> next[l] = b; 11 -> next[b] = r; 13 -> next[r] = t; 14 -> next[t] = l
            5 -> { next[l] = t; next[r] = b }
            10 -> { next[t] = r; next[b] = l }
        }
    }
    val out = mutableListOf<FloatArray>()
    for (s in next.indices) {
        if (next[s] < 0) continue
        val p = ArrayList<Float>()
        var e = s
        while (next[e] >= 0) {
            val i = e / 2 % w; val j = e / 2 / w
            val a = v(i, j); val z = if (e % 2 == 0) v(i + 1, j) else v(i, j + 1)
            val t = (a / (a - z)).coerceIn(.02f, .98f)
            p += i + if (e % 2 == 0) t else 0f; p += j + if (e % 2 == 0) 0f else t
            val n = next[e]; next[e] = -1; e = n
        }
        if (p.size >= 12) out += p.toFloatArray()
    }
    return out
}

private fun smooth(loops: List<FloatArray>, k: Float, o: Offset) = Path().apply {
    loops.forEach { p ->
        val n = p.size / 2
        fun x(i: Int) = o.x + p[i % n * 2] * k
        fun y(i: Int) = o.y + p[i % n * 2 + 1] * k
        moveTo((x(0) + x(1)) / 2, (y(0) + y(1)) / 2)
        for (i in 1..n) quadraticTo(x(i), y(i), (x(i) + x(i + 1)) / 2, (y(i) + y(i + 1)) / 2)
        close()
    }
}

private operator fun Offset.times(o: Offset) = x * o.x + y * o.y
private fun Offset.turn() = Offset(-y, x)
private fun Offset.unit() = getDistance().let { if (it < .001f) Offset(0f, -1f) else this / it }

/**
 * The athlete in ink. The poses of the move guides are bones; here they get muscles, each a tapered ball that melts into the
 * next one. The surface that makes is lit, and only its edges are drawn: outline, core shadow, half shadow.
 */
private class InkAthlete(val spec: AvatarSpec, val look: AnimeLook) {
    private class Cap(val a: Offset, val ra: Float, val b: Offset, val rb: Float)
    private class Cloth(val a: Offset, val b: Offset, val wide: Float, val color: Float)
    private class Part(val caps: List<Cap>, val root: Offset, val far: Boolean, val cloth: List<Cloth>, val allCloth: Float? = null)

    private val anime = spec.prefs.anime
    private val fem = AvatarPalette.isFemale(spec) || spec.prefs.presentation == com.esf.calisthenics.core.model.Presentation.FEM
    private val scarf = !anime && spec.look.head == Headwear.HEADSCARF
    private val sleeves = scarf || !anime && spec.look.top in setOf(Top.LONG_SLEEVE, Top.HOODIE, Top.JACKET)
    private val trousers = scarf || !anime && spec.look.bottom.let { it.long && it != Bottom.LAYERED } || !anime && spec.look.bottom == Bottom.LAYERED
    private val bare = !fem && !sleeves && AvatarPalette.outfit(spec).first == null
    /** How light the clothes are, 0 to 1. */
    private val topColor = AvatarPalette.outfit(spec).first?.luminance() ?: .02f
    private val legColor = AvatarPalette.outfit(spec).second.luminance()
    private val skin = AvatarPalette.skin(spec).luminance()
    /** Dots for the tone of their skin; the lighter ones stay bare paper. */
    val skinTone = when { skin < .12f -> .22f; skin < .32f -> .13f; else -> 0f }
    private val fairHair = AvatarPalette.hairColor(spec).luminance() > .3f

    /** Movements with the hands behind or under the back, where they say the wrong thing about the front. */
    private fun turned(id: String) = listOf("back_lever", "german", "skin_the", "hefesto", "bridge", "hip_thrust").any { it in id }

    fun DrawScope.athlete(pic: Pictogram, id: String, k: Float, o: Offset, light: Float, shadowOnly: Boolean = false) {
        fun q(p: PictoPoint) = Offset(p.x, p.y)
        val neck = q(pic.limbs[1].a); val hip = q(pic.limbs[1].b); val head = q(pic.head)
        val size = pic.limbs[1].wa / 18f
        val up = (neck - hip).unit()
        val limbs = pic.limbs.drop(2).chunked(2).filter { it.size == 2 }
        val legs = limbs.filter { it[0].wa > pic.limbs[1].wa * .6f }; val arms = limbs - legs.toSet()
        // Which way the chest looks: hands and feet are in front, knees bend forward, elbows backward unless the hands are overhead.
        val side = up.turn() * 1f
        val vote = arms.sumOf { (u, f) -> (((q(f.b) - neck) * side) + (if ((q(f.b) - neck) * up > 3) 1 else -2) * ((q(u.b) - (neck + q(f.b)) / 2f) * side)).toDouble() } +
            legs.sumOf { (t, s) -> (((q(s.b) - hip) * side) * .5f + 2 * ((q(t.b) - (hip + q(s.b)) / 2f) * side)).toDouble() } + ((head - neck) * side) * .1
        val turn = (if (vote >= 0) 1f else -1f) * if (turned(id)) -1f else 1f
        val front = side * turn
        fun frontOf(d: Offset) = d.turn() * -turn
        fun touches(p: Offset, reach: Float) = pic.props.firstOrNull { pr ->
            val a = q(pr.a); val ab = q(pr.b) - a; val t = if (ab == Offset.Zero) 0f else (((p - a) * ab) / (ab * ab)).coerceIn(0f, 1f)
            (p - a - ab * t).getDistance() < reach
        }
        val floorY = pic.props.filter { it.a.y >= 90 && abs(it.a.x - it.b.x) > 30 }.minOfOrNull { it.a.y } ?: 200f
        val strong = spec.arms.coerceIn(.92f, 1.14f) * size * if (fem) .88f else 1f
        val leg = spec.legs.coerceIn(.94f, 1.1f) * size

        fun muscle(a: Offset, b: Offset, t0: Float, t1: Float, off: Float, r0: Float, r1: Float): Cap { val d = b - a; val f = frontOf(d.unit()); return Cap(a + d * t0 + f * off, r0, a + d * t1 + f * off, r1) }

        fun arm(l: List<PictoLimb>, far: Boolean, shift: Offset): Part {
            val s = neck - up * 1.6f * size + shift * .5f; val e = q(l[0].b) + shift; val h = q(l[1].b) + shift * .7f
            val d = (h - e).unit(); val g = strong
            val caps = mutableListOf(
                Cap(s, 4.5f * g, s + (e - s) * .3f, 3.1f * g), Cap(s, 3f * g, e, 2.2f * g),
                muscle(s, e, .38f, .72f, .9f * g, 2.5f * g, 2.2f * g), muscle(s, e, .3f, .66f, -1f * g, 2.6f * g, 2f * g),
                muscle(e, h, .1f, .4f, .5f * g, 2.7f * g, 2.1f * g), Cap(e, 2.2f * g, h, 1.45f * g),
            )
            val prop = touches(q(l[1].b), 4f)
            val flat = prop != null && prop.a.y >= 88 && abs(prop.a.x - prop.b.x) > 30
            if (flat) { val x = if (abs(front.x) > .3f) front.x else frontOf(d).x; val w = if (x >= 0) 1f else -1f; caps += Cap(h + Offset(-w * .8f, .3f), 1.6f * size, h + Offset(w * 4f, .9f), 1f * size) }
            else if (prop != null) { caps += Cap(h - frontOf(d) * 1.2f, 2f * size, h + frontOf(d) * 1.2f, 2f * size) }
            else caps += Cap(h, 1.6f * size, h + d * 3.6f * size, 1.2f * size)
            return Part(caps, s, far, emptyList(), topColor.takeIf { sleeves })
        }

        val free = legs.all { q(it[1].b).y < floorY - 8 && touches(q(it[1].b), 6f) == null }
        fun leg(l: List<PictoLimb>, far: Boolean, shift: Offset): Part {
            // The bones of the drawings have short legs; where the feet are in the air there is room for real ones.
            val long = if (free) 1.18f else 1f
            val h = hip + shift * .4f; val kn = hip + (q(l[0].b) - hip) * long + shift; val ft = kn + (q(l[1].b) - q(l[0].b)) * long + shift * .6f
            val d = (ft - kn).unit(); val f = frontOf(d); val g = leg
            val caps = mutableListOf(
                Cap(h, 5f * g, kn, 2.9f * g), muscle(h, kn, .2f, .68f, 1.5f * g, 4.1f * g, 3f * g), muscle(h, kn, .15f, .7f, -1.5f * g, 3.8f * g, 2.5f * g),
                Cap(kn + f * .6f, 2.9f * g, kn + d * 2f + f * .4f, 2.4f * g),
                Cap(kn, 2.7f * g, ft, 1.6f * g), muscle(kn, ft, .14f, .48f, -1.3f * g, 2.8f * g, 1.8f * g),
            )
            val near = floorY - ft.y < 7
            val toe = when { near && abs(d.y) > .6f && d.y > 0 -> Offset(if ((if (abs(front.x) > .35f) front.x else f.x) >= 0) 1f else -1f, .06f); near || touches(ft, 5f) != null -> f; else -> (d * .85f + f * .45f).unit() }
            val sole = if (near && toe.x.let(::abs) > .9f) Offset(0f, .4f) else Offset.Zero
            caps += Cap(ft - toe * 1.3f + sole, 1.9f * size, ft + toe * 3f + sole + Offset(0f, .1f), 1.6f * size); caps += Cap(ft + toe * 3f + sole, 1.6f * size, ft + toe * 6f * size + sole + Offset(0f, .4f) * toe.x.let(::abs), 1.1f * size)
            val shorts = Cloth(h - (kn - h) * .35f, h + (kn - h) * (if (trousers) 1f else .62f), 9f * g, legColor)
            return Part(caps, h, far, if (trousers) emptyList() else listOf(shorts), legColor.takeIf { trousers })
        }

        val chest = size * if (fem) .88f else 1f
        val d = hip - neck
        fun torso(t0: Float, t1: Float, off0: Float, off1: Float, r0: Float, r1: Float) = Cap(neck + d * t0 + front * off0 * size, r0 * chest, neck + d * t1 + front * off1 * size, r1 * chest)
        val trunk = Part(
            listOf(
                torso(.08f, .4f, .3f, .3f, 5.6f, 5.4f), torso(.4f, .85f, .5f, .3f, 4.6f, 4.6f), torso(.88f, 1.02f, 0f, -.2f, 5f, 5f),
                torso(.2f, .3f, 2.9f, 2.6f, 4f, 3.6f), torso(.2f, .5f, -2.4f, -1.2f, 4.4f, 3.2f), torso(.94f, 1.05f, -2.5f, -2f, 4.3f, 4f),
                Cap(neck + up * 1f - front * .4f, 3.6f * chest, head - up * 2f, 2.5f * chest),
            ), hip, false, (if (bare) emptyList() else listOf(Cloth(neck + d * .07f, neck + d * .84f, 13f * size, topColor))) + Cloth(neck + d * .84f, hip + d * .4f, 13f * size, legColor),
        )

        val back = front * (1.9f * size) + up * (.6f * size)
        val far = when { arms.size > 1 -> listOf(arm(arms[1], true, Offset.Zero)); arms.size == 1 -> listOf(arm(arms[0], true, back)); else -> emptyList() } +
            when { legs.size > 1 -> listOf(leg(legs[1], true, Offset.Zero)); legs.size == 1 -> listOf(leg(legs[0], true, front * (1.8f * size))); else -> emptyList() }
        val near = legs.take(1).map { leg(it, false, Offset.Zero) }
        val parts = far + trunk + near
        val lit = Triple(light * .56f, -.7f, .44f)

        val shapes = parts.map { Lit(it.caps, lit) }; val hand = arms.take(1).map { arm(it, false, Offset.Zero) }; val handShape = hand.map { Lit(it.caps, lit) }
        val face = Head(neck + (head - neck) * .9f, up, front, 6.3f * size * if (fem) .96f else 1f, k, o)
        // A line of bare paper all around, so that the figure comes forward.
        val halo = if (shadowOnly) 5f else 11f
        (shapes + handShape).forEach { drawPath(it.outline(k, o), PAPER, style = Stroke(halo * 2, join = StrokeJoin.Round)) }
        drawPath(face.hair, PAPER, style = Stroke(halo * 2, join = StrokeJoin.Round)); drawPath(face.skin, PAPER, style = Stroke(halo * 2, join = StrokeJoin.Round))
        if (shadowOnly) { (shapes + handShape).forEach { drawPath(it.outline(k, o), INK) }; drawPath(face.skin, INK); drawPath(face.hair, INK); return }
        parts.forEachIndexed { i, p -> if (p === trunk) { ink(p, shapes[i], k, o, lit); face(face, k) } else ink(p, shapes[i], k, o, lit) }
        hand.forEachIndexed { i, p -> ink(p, handShape[i], k, o, lit) }
        // The end of a bar sticks out of the fist.
        pic.props.filter { it.a == it.b }.forEach { val c = o + q(it.a) * k; drawCircle(PAPER, 1.9f * k, c); drawCircle(INK, 1.5f * k, c); drawCircle(PAPER, .4f * k, c + Offset(-.5f * k, -.5f * k)) }
    }

    /** The surface of one part: how deep every point is inside, and how much light it gets. */
    private class Lit(caps: List<Cap>, light: Triple<Float, Float, Float>) {
        private val x0 = caps.minOf { min(it.a.x - it.ra, it.b.x - it.rb) } - 2; private val y0 = caps.minOf { min(it.a.y - it.ra, it.b.y - it.rb) } - 2
        val w = ((caps.maxOf { max(it.a.x + it.ra, it.b.x + it.rb) } + 2 - x0) / STEP).toInt() + 2
        val h = ((caps.maxOf { max(it.a.y + it.ra, it.b.y + it.rb) } + 2 - y0) / STEP).toInt() + 2
        private val inside = FloatArray(w * h); private val height = FloatArray(w * h); val glow = FloatArray(w * h)

        init {
            for (j in 0 until h) for (i in 0 until w) {
                val x = x0 + i * STEP; val y = y0 + j * STEP
                var s = -99f; var z = -99f
                for (c in caps) {
                    val dx = c.b.x - c.a.x; val dy = c.b.y - c.a.y
                    val t = (((x - c.a.x) * dx + (y - c.a.y) * dy) / (dx * dx + dy * dy + .0001f)).coerceIn(0f, 1f)
                    val e = hypot(x - c.a.x - dx * t, y - c.a.y - dy * t); val r = c.ra + (c.rb - c.ra) * t
                    s = melt(s, r - e, 1.1f)
                    z = melt(z, if (e < r) sqrt(r * r - e * e) else -2 * (e - r), .7f)
                }
                inside[j * w + i] = s; height[j * w + i] = z
            }
            for (j in 1 until h - 1) for (i in 1 until w - 1) {
                val nx = (height[j * w + i - 1] - height[j * w + i + 1]) / (2 * STEP); val ny = (height[(j - 1) * w + i] - height[(j + 1) * w + i]) / (2 * STEP)
                glow[j * w + i] = (nx * light.first + ny * light.second + light.third) / sqrt(nx * nx + ny * ny + 1)
            }
        }

        private fun melt(a: Float, b: Float, k: Float): Float { val m = (k - abs(a - b)).coerceAtLeast(0f) / k; return max(a, b) + m * m * k * .25f }
        val edge by lazy { loops(inside, w, h) }
        fun outline(k: Float, o: Offset) = smooth(edge, k * STEP, at(k, o))
        fun at(k: Float, o: Offset) = Offset(o.x + x0 * k, o.y + y0 * k)
        fun darker(than: Float, k: Float, o: Offset) = smooth(loops(FloatArray(w * h) { min(inside[it], (than - glow[it]) * 3) }, w, h), k * STEP, at(k, o))
        fun brighter(than: Float, k: Float, o: Offset) = smooth(loops(FloatArray(w * h) { min(inside[it] - .5f, (glow[it] - than) * 3) }, w, h), k * STEP, at(k, o))
        companion object { const val STEP = .5f }
    }

    private fun DrawScope.ink(p: Part, l: Lit, k: Float, o: Offset, light: Triple<Float, Float, Float>) {
        val shape = l.outline(k, o)
        val area = shape.getBounds()
        drawPath(shape, PAPER)
        clipPath(shape) {
            if (skinTone > 0) dots(area, 7.5f, INK) { _, _ -> skinTone }
            
            clipPath(l.darker(.42f, k, o)) { hatch(area, k) }
            drawPath(l.darker(if (p.far) .3f else .02f, k, o), INK)
            fun cloth(color: Float) {
                drawRect(if (color < .16f) INK else PAPER, area.topLeft, area.size)
                if (color < .16f) { if (!p.far) clipPath(l.brighter(.9f, k, o)) { hatch(area, k, PAPER) } }
                else {
                    if (color < .4f) dots(area, 7.5f, INK) { _, _ -> .2f }
                    clipPath(l.darker(.5f, k, o)) { hatch(area, k) }; drawPath(l.darker(if (p.far) .3f else .02f, k, o), INK)
                }
            }
            p.allCloth?.let { cloth(it) }
            p.cloth.forEach { c ->
                val d = (c.b - c.a).unit(); val s = d.turn() * c.wide
                val q = listOf(c.a - s, c.a + s, c.b + s, c.b - s).map { Offset(o.x + it.x * k, o.y + it.y * k) }
                clipPath(Path().apply { moveTo(q[0].x, q[0].y); q.drop(1).forEach { lineTo(it.x, it.y) }; close() }) { cloth(c.color) }
                val dark = c.color < .16f && c.wide > 11f
                drawLine(if (dark) PAPER else INK, q[0], q[1], k * .4f); if (c.color >= .16f) drawLine(INK, q[2], q[3], k * .4f)
            }
        }
        // The pen presses harder on the side away from the light, and lifts where the limb grows out of the body.
        val at = l.at(k, o); val u = k * Lit.STEP; val root = Offset(o.x + p.root.x * k, o.y + p.root.y * k)
        l.edge.forEach { e ->
            val n = e.size / 2
            for (i in 0 until n) {
                val a = Offset(at.x + e[i * 2] * u, at.y + e[i * 2 + 1] * u); val b = Offset(at.x + e[(i + 1) % n * 2] * u, at.y + e[(i + 1) % n * 2 + 1] * u)
                val away = (b - a).unit().let { it.y * light.first - it.x * light.second } // the inside is on the left, so the outside is on the right
                val lift = (((a - root).getDistance() / k - 2.6f) / 2.4f).coerceIn(0f, 1f)
                val w = k * (.42f - .26f * away) * lift
                if (w > .5f) drawLine(INK, a, b, w, StrokeCap.Round)
            }
        }
    }

    private fun DrawScope.hatch(area: Rect, k: Float, color: Color = INK) {
        val gap = max(5.5f, k * 1.05f)
        var x = area.left - area.height
        while (x < area.right) { drawLine(color, Offset(x, area.bottom), Offset(x + area.height, area.top), gap * .36f); x += gap }
    }

    /** The head from the side: [up] is the top of the skull, [front] the way it looks. */
    private inner class Head(c: Offset, up: Offset, front: Offset, val r: Float, k: Float, o: Offset) {
        // Face down, the eyes look ahead, not into the ground.
        private val tilt = if (front.y > .7f) .42f else 0f
        private val u = (up * cos(tilt) - front * sin(tilt)); private val f = (front * cos(tilt) + up * sin(tilt))
        private val zero = Offset(o.x + c.x * k, o.y + c.y * k); private val s = r * k
        fun at(x: Float, y: Float) = zero + f * (x * s) + u * (y * s)
        fun shape(vararg p: Float, closed: Boolean = true) = Path().apply {
            at(p[0], p[1]).let { moveTo(it.x, it.y) }
            for (i in 2 until p.size step 4) { val a = at(p[i], p[i + 1]); val b = at(p[i + 2], p[i + 3]); quadraticTo(a.x, a.y, b.x, b.y) }
            if (closed) close()
        }
        val skin = shape(-.5f, .75f, .1f, 1.15f, .68f, .74f, .86f, .5f, .84f, .24f, .82f, .14f, .9f, .06f, 1f, -.12f, 1.1f, -.2f, 1.04f, -.3f, .88f, -.3f, .96f, -.42f, .9f, -.5f, .94f, -.6f, .86f, -.68f, .88f, -.98f, .56f, -.98f, .2f, -.9f, -.08f, -.52f, -.5f, -.3f, -.75f, .1f)
        private val cut = if (anime) null else spec.look.hair
        val long = when { scarf -> false; cut != null -> cut in setOf(HairCut.LONG, HairCut.PONYTAIL, HairCut.BRAID, HairCut.BUN, HairCut.BOB); else -> fem || look.hair == AnimeHair.FLOWING || look.hair == AnimeHair.TOPKNOT }
        private val spiky = cut?.let { it == HairCut.TEXTURED } ?: (look.hair in setOf(AnimeHair.SPIKY, AnimeHair.SWEPT, AnimeHair.MOHAWK))
        val hair = when {
            scarf -> shape(.62f, .84f, .2f, 1.3f, -.55f, 1f, -1.2f, .6f, -1.02f, -.3f, -1f, -1f, -.5f, -1.5f, .1f, -1.5f, .5f, -1.05f, .1f, -.8f, .12f, -.2f, .3f, .4f, .62f, .84f)
            spiky -> shape(.74f, .56f, .9f, .9f, 1.1f, 1.02f, .8f, 1.06f, .62f, 1.02f, .6f, 1.3f, .5f, 1.44f, .3f, 1.3f, .14f, 1.16f, -.05f, 1.36f, -.3f, 1.46f, -.36f, 1.2f, -.44f, 1.06f, -.7f, 1.12f, -.98f, 1.06f, -.92f, .8f, -.86f, .62f, -1.1f, .5f, -1.28f, .3f, -1.02f, .22f, -.92f, .06f, -1f, -.2f, -.84f, -.5f, -.5f, -.4f, -.32f, -.12f, -.1f, .1f, .04f, -.16f, .16f, .1f, .12f, .4f, .4f, .62f, .74f, .56f)
            else -> shape(.76f, .52f, .86f, .92f, .5f, 1.06f, .1f, 1.28f, -.45f, 1.06f, -1.02f, .84f, -1.04f, .2f, -1.02f, -.25f, -.78f, -.52f, -.5f, -.42f, -.34f, -.12f, -.12f, .1f, .04f, -.18f, .16f, .1f, .12f, .36f, .4f, .5f, .76f, .52f)
        }.also { p ->
            if (!long) return@also
            // Tied up: a band and a tail that hangs or flies behind.
            p.addPath(if (cut == HairCut.BUN || anime && look.hair == AnimeHair.TOPKNOT) shape(-.5f, 1f, -.7f, 1.7f, -1.15f, 1.35f, -1.5f, .9f, -.85f, .75f) else shape(-.8f, .72f, -1.5f, 1.1f, -1.9f, .3f, -2.1f, -.4f, -2.5f, -.9f, -1.8f, -.75f, -1.55f, -.3f, -1.35f, .1f, -.92f, .3f))
        }
    }

    private fun DrawScope.face(h: Head, k: Float) {
        val pen = max(2.2f, k * .4f)
        fun line(w: Float, vararg p: Float) = drawPath(h.shape(*p, closed = false), INK, style = Stroke(pen * w, cap = StrokeCap.Round))
        drawPath(h.skin, PAPER)
        clipPath(h.skin) {
            if (skinTone > 0) dots(h.skin.getBounds(), 7.5f, INK) { _, _ -> skinTone }
            clipPath(h.shape(.1f, .3f, .1f, -.5f, .62f, -.8f, .3f, -1.2f, -.4f, -.9f, -.6f, 0f, .1f, .3f)) { hatch(h.skin.getBounds(), k) }
        }
        drawPath(h.skin, INK, style = Stroke(pen, join = StrokeJoin.Round))
        line(1.5f, .4f, .2f, .6f, .34f, .82f, .2f); line(1.7f, .62f, .2f, .68f, .04f, .64f, -.08f)
        line(1.6f, .34f, .42f, .6f, .56f, .88f, .36f); line(.9f, .6f, -.52f, .74f, -.5f, .9f, -.5f)
        if (!scarf) { val ear = h.shape(-.06f, .22f, -.3f, .3f, -.3f, .02f, -.26f, -.24f, -.04f, -.2f, .06f, 0f, -.06f, .22f); drawPath(h.hair, if (fairHair) PAPER else INK); drawPath(ear, PAPER); drawPath(ear, INK, style = Stroke(pen * .8f)) }
        else drawPath(h.hair, INK)
        drawPath(h.hair, INK, style = Stroke(pen, join = StrokeJoin.Round))
        // Light on the hair.
        val shine = if (fairHair) INK else PAPER
        for (i in 0..3) drawPath(h.shape(.3f - i * .26f, .92f - i * .03f, .16f - i * .28f, .8f, .1f - i * .28f, .66f - i * .05f, closed = false), shine, style = Stroke(pen * .55f, cap = StrokeCap.Round))
    }
}
