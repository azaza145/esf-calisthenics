package com.esf.calisthenics.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * What makes the app nice to touch. Everything here ends by itself, so nothing keeps drawing next to the 3D athlete,
 * and everything stands still when the phone's animations are off.
 */

/** Sinks a little under the finger and springs back. Goes before the clip and the background of the card or button. */
@Composable
fun Modifier.sink(source: InteractionSource, to: Float = 0.96f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed && !LocalReducedMotion.current) to else 1f, spring(0.45f, Spring.StiffnessMedium), label = "sink")
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** Rises into place, one after the other by [index]. Only the first time a page is seen, not when coming back to it. Not for the 3D athlete. */
@Composable
fun Modifier.appear(index: Int): Modifier {
    if (LocalReducedMotion.current) return this
    var seen by rememberSaveable { mutableStateOf(false) }
    val p = remember { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (seen) return@LaunchedEffect
        seen = true
        delay(120L + index * Motion.STAGGER)
        p.animateTo(1f, spring(0.7f, Spring.StiffnessMediumLow))
    }
    return graphicsLayer {
        alpha = p.value.coerceIn(0f, 1f)
        translationY = (1f - p.value) * 28.dp.toPx()
    }
}

/** Pops up, after [index] others: a small thing from nothing, a card from nearly its own size. */
@Composable
fun Modifier.pop(index: Int = 0, from: Float = 0f): Modifier {
    if (LocalReducedMotion.current) return this
    var seen by rememberSaveable { mutableStateOf(false) }
    val p = remember { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (seen) return@LaunchedEffect
        seen = true
        if (from == 0f) delay(250L + index * Motion.STAGGER)
        p.animateTo(1f, spring(0.4f, Spring.StiffnessMediumLow))
    }
    return graphicsLayer { val s = from + (1f - from) * p.value; scaleX = s; scaleY = s }
}

/** A band of light crosses the button once, to say where to begin. */
@Composable
fun Modifier.shineOnce(): Modifier {
    if (LocalReducedMotion.current) return this
    var seen by rememberSaveable { mutableStateOf(false) }
    val p = remember { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (seen) return@LaunchedEffect
        seen = true
        delay(700)
        p.animateTo(1f, tween(900, easing = LinearEasing))
    }
    return drawWithContent {
        drawContent()
        if (p.value > 0f && p.value < 1f) {
            val band = size.width * 0.3f
            val x = -band + (size.width + 2 * band) * p.value
            // Inside the round ends of a button.
            drawRoundRect(
                Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent), Offset(x - band, 0f), Offset(x, size.height)),
                cornerRadius = CornerRadius(size.height / 2),
            )
        }
    }
}

/** A number that rolls up to [target]. */
@Composable
fun rolling(target: Int, from: Int = 0): Int {
    val still = LocalReducedMotion.current
    var going by remember { mutableStateOf(still) }
    LaunchedEffect(Unit) { going = true }
    val shown by animateIntAsState(if (going) target else from, if (still) tween(0) else tween(900), label = "rolling")
    return if (still) target else shown
}

/**
 * The coloured pill under the chosen tab, one of [count] in a row. Its front edge is faster than its back edge,
 * so it stretches towards the new tab and pulls itself together there.
 */
@Composable
fun Modifier.glidingPill(selected: Int, count: Int, color: Color, width: (Float) -> Float, height: (Float) -> Float, top: (Float) -> Float): Modifier {
    val still = LocalReducedMotion.current
    val last = remember { intArrayOf(selected, 1) } // where it was, and which way it went last
    if (last[0] != selected) { last[1] = if (selected > last[0]) 1 else -1; last[0] = selected }
    fun edge(front: Boolean) = if (still) tween<Float>(0) else spring<Float>(if (front) 0.8f else 0.75f, if (front) 700f else 260f)
    val start = animateFloatAsState(selected.toFloat(), edge(last[1] < 0), label = "pill start")
    val end = animateFloatAsState(selected.toFloat(), edge(last[1] > 0), label = "pill end")
    return drawWithContent {
        val slot = size.width / count
        val w = width(slot)
        val h = height(size.height)
        val a = min(start.value, end.value) * slot + (slot - w) / 2
        val b = max(start.value, end.value) * slot + (slot + w) / 2
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - b else a
        drawRoundRect(color, Offset(x, top(size.height)), Size(b - a, h), CornerRadius(h / 2))
        drawContent()
    }
}

/** Paper pieces flying out once, over what it is laid on. Takes no touches. */
@Composable
fun Confetti(modifier: Modifier = Modifier) {
    if (LocalReducedMotion.current) return
    val colors = listOf(EsfColors.Accent, EsfColors.Cyan, EsfColors.Gold, EsfColors.Win, Color(0xFFFF5FA2))
    val bits = remember { val r = Random(System.nanoTime()); List(70) { Bit(r) } }
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(1_600, easing = LinearEasing)) }
    Canvas(modifier.fillMaxSize()) {
        val t = p.value
        if (t >= 1f) return@Canvas
        bits.forEachIndexed { i, b ->
            val x = size.width / 2 + cos(b.angle) * b.speed * size.width * t
            val y = size.height * 0.45f - sin(b.angle) * b.speed * size.height * 0.7f * t + size.height * 0.9f * t * t
            rotate(b.spin * t, Offset(x, y)) {
                drawRect(colors[i % colors.size], Offset(x - b.size, y - b.size / 2), Size(b.size * 2, b.size), alpha = ((1f - t) * 2f).coerceAtMost(1f))
            }
        }
    }
}

private class Bit(r: Random) {
    val angle = r.nextFloat() * PI.toFloat()
    val speed = 0.25f + r.nextFloat() * 0.75f
    val size = 7f + r.nextFloat() * 9f
    val spin = (r.nextFloat() - 0.5f) * 1_400f
}
