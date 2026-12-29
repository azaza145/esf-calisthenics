package com.esf.calisthenics.core.designsystem.challenge

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.domain.avatar.AnimeEngine
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.challenge.MovementPrint
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.SetPrint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** The two colours of a print: the athlete's own, from their style and their eyes. */
class PrintColors(val first: Color, val last: Color) {
    companion object {
        fun of(a: Athlete): PrintColors {
            val look = AnimeEngine.look(AvatarEngine.forAthlete(a))
            val eyes = AnimeEngine.IRIS[look.iris.mod(AnimeEngine.IRIS.size)]
            // Eyes in the colour of the style would make both ends the same.
            return PrintColors(Color(look.primary.toInt()), if (near(eyes, look.primary)) Color(0xFFF1ECE0) else Color(eyes.toInt()))
        }
        private fun near(a: Long, b: Long) = (0..2).sumOf { val s = it * 8; kotlin.math.abs(((a shr s) and 255) - ((b shr s) and 255)) } < 110
    }
}

/** A print read once, ready to be drawn. */
class PrintShape private constructor(
    val reps: List<Int>, val rings: List<List<List<Int>>>, val trail: List<List<Pair<Double, Double>>>,
    val best: List<List<Pair<Double, Double>>>, val bestRep: Int, val weak: List<List<Pair<Double, Double>>>?,
) {
    companion object {
        /** Null when the text of the print is damaged. */
        fun of(p: SetPrint): PrintShape? = PrintShape(
            p.reps, MovementPrint.rings(p) ?: return null, MovementPrint.trail(p) ?: return null,
            MovementPrint.body(p.best) ?: return null, p.bestRep, p.weak?.let { MovementPrint.body(it) },
        )
    }
}

private val PAPER = Color(0xFF0C0E14)
private val WEAK = Color(0xFFFFB74D)

/**
 * The print: four rings of joint angles around the body that made them. Each line is one rep, from the first colour to the last.
 * [grown] 0..1: how much of the way round is drawn. [moment] 0..1: the body somewhere in its rep; null: several positions at once.
 */
fun DrawScope.drawMovementPrint(p: PrintShape, c: PrintColors, grown: Float = 1f, moment: Float? = null) {
    val radius = size.minDimension / 2 * 0.96f
    val inner = radius * 0.40f
    val rings = MovementPrint.RINGS.size
    // The outermost ring needs room for its bends.
    val band = (radius - inner) / (rings + 0.7f)
    val n = p.rings.size
    val steps = MovementPrint.STEPS
    drawCircle(Brush.radialGradient(listOf(lerp(PAPER, c.first, 0.16f), PAPER), center, radius), radius)
    // Every rep has its own ridge, the first one inside. A straight joint stays on it, a bent one pushes it outward.
    fun spot(ring: Int, rep: Int, degrees: Float, turn: Float): Offset {
        val r = inner + band * (ring + 0.05f + 0.5f * (if (n == 1) 0.5f else rep / (n - 1f)) + 1.1f * ((180f - degrees) / 140f).coerceIn(0f, 1f))
        val a = (turn * 2 * PI - PI / 2).toFloat()
        return Offset(center.x + r * cos(a), center.y + r * sin(a))
    }
    val fine = 5
    val shown = (steps * fine * grown).toInt()
    p.rings.forEachIndexed { i, rep ->
        val mine = lerp(c.first, c.last, if (n == 1) 0f else i / (n - 1f))
        val alpha = if (p.reps[i] == p.bestRep) 1f else 0.7f
        val width = size.minDimension / (if (p.reps[i] == p.bestRep) 170f else 320f)
        rep.forEachIndexed { ring, line ->
            val path = Path()
            for (s in 0..shown) {
                // A soft curve through the measured points; the end of the rep joins its start.
                val at = s / fine; val f = (s % fine) / fine.toFloat()
                fun v(n: Int) = line[n.mod(steps)].toFloat()
                val a = v(at - 1); val b = v(at); val d = v(at + 1); val e = v(at + 2)
                val y = 0.5f * (2 * b + (d - a) * f + (2 * a - 5 * b + 4 * d - e) * f * f + (3 * b - a - 3 * d + e) * f * f * f)
                val o = spot(ring, i, y, s / (steps * fine).toFloat())
                if (s == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
            }
            drawPath(path, mine.copy(alpha = alpha), style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    drawBody(p, c, inner * 0.9f, moment)
}

/** The body inside the rings, with the way its shoulders took in every rep. */
private fun DrawScope.drawBody(p: PrintShape, c: PrintColors, room: Float, moment: Float?) {
    val all = p.best.flatten()
    val left = all.minOf { it.first }; val right = all.maxOf { it.first }
    val top = all.minOf { it.second }; val bottom = all.maxOf { it.second }
    val k = 2 * room / max(0.4, kotlin.math.hypot(right - left, bottom - top)).toFloat()
    val mx = (left + right) / 2; val my = (top + bottom) / 2
    fun at(q: Pair<Double, Double>) = Offset(center.x + ((q.first - mx) * k).toFloat(), center.y + ((q.second - my) * k).toFloat())
    fun figure(pose: List<Pair<Double, Double>>, color: Color, thick: Float) {
        MovementPrint.BONES.forEach { (a, b) -> drawLine(color, at(pose[a]), at(pose[b]), thick, StrokeCap.Round) }
        drawLine(color, at((pose[1].first + pose[2].first) / 2 to (pose[1].second + pose[2].second) / 2), at(pose[0]), thick, StrokeCap.Round)
        drawCircle(color, thick * 1.9f, at(pose[0]))
    }
    val thick = room / 26f
    p.trail.forEach { way ->
        val path = Path().apply { way.forEachIndexed { i, q -> at(q).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
        drawPath(path, Color.White.copy(alpha = 0.35f), style = Stroke(room / 90f))
    }
    if (moment == null) {
        val seen = listOf(0, 3, 5, 7)
        seen.forEachIndexed { i, s -> figure(p.best[s], lerp(c.first, Color.White, 0.25f).copy(alpha = 0.22f + 0.78f * i / (seen.size - 1f)), thick) }
        p.best.forEach { pose -> drawCircle(Color.White, room / 60f, at((pose[1].first + pose[2].first) / 2 to (pose[1].second + pose[2].second) / 2)) }
        return
    }
    val x = moment.coerceIn(0f, 1f) * (MovementPrint.STEPS - 1)
    fun pose(l: List<List<Pair<Double, Double>>>): List<Pair<Double, Double>> {
        val i = x.toInt().coerceAtMost(MovementPrint.STEPS - 2); val f = x - i
        return l[i].indices.map { n -> l[i][n].first * (1 - f) + l[i + 1][n].first * f to l[i][n].second * (1 - f) + l[i + 1][n].second * f }
    }
    p.weak?.let { figure(pose(it), WEAK.copy(alpha = 0.7f), thick * 0.8f) }
    figure(pose(p.best), lerp(c.first, Color.White, 0.25f), thick)
}

/** The print on a page. It draws itself once; a tap plays the best rep, with the lowest one beside it when there is one. */
@Composable
fun MovementPrintArt(print: SetPrint, colors: PrintColors, spoken: String, modifier: Modifier = Modifier, small: Boolean = false, onClick: (() -> Unit)? = null) {
    val shape = remember(print) { PrintShape.of(print) } ?: return
    val still = LocalReducedMotion.current || small
    val grown = remember(print) { Animatable(if (still) 1f else 0f) }
    val play = remember(print) { Animatable(0f) }
    var taps by remember(print) { mutableIntStateOf(0) }
    LaunchedEffect(print) { if (!still) grown.animateTo(1f, tween(1_600)) }
    LaunchedEffect(taps) {
        if (taps == 0) return@LaunchedEffect
        repeat(2) { play.snapTo(0f); play.animateTo(1f, tween(2_400, easing = LinearEasing)) }
        play.snapTo(0f)
    }
    Canvas(
        modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(if (small) 14.dp else 20.dp)).background(PAPER)
            .clickable(onClickLabel = if (onClick == null) "Play the rep" else "Open") { if (onClick != null) onClick() else taps++ }
            .semantics { contentDescription = spoken },
    ) { drawMovementPrint(shape, colors, grown.value, play.value.takeIf { it > 0f }) }
}
