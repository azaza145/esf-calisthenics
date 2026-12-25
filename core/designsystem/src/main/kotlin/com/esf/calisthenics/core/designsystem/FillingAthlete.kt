package com.esf.calisthenics.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as BitmapCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** Width divided by height of the figure. */
const val FILLING_ATHLETE_SHAPE = 0.52f

/** An athlete that fills up from the feet with every training day of the week. [part] goes from 0 to 1. */
@Composable
fun FillingAthlete(part: Float, modifier: Modifier = Modifier) {
    val still = LocalReducedMotion.current
    val level = remember { Animatable(if (still) part else 0f) }
    LaunchedEffect(part) { if (still) level.snapTo(part) else level.animateTo(part, tween(900, easing = FastOutSlowInEasing)) }
    val full = EsfColors.Accent
    val empty = lerp(EsfColors.Surface, EsfColors.TextMuted, 0.3f)
    Canvas(modifier.aspectRatio(FILLING_ATHLETE_SHAPE)) { fillingAthlete(level.value, full, empty) }
}

/** The same figure as a picture, for the home screen widget. */
fun fillingAthleteImage(part: Float, height: Int, full: Color, empty: Color): ImageBitmap {
    val image = ImageBitmap((height * FILLING_ATHLETE_SHAPE).toInt(), height)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, BitmapCanvas(image), Size(image.width.toFloat(), image.height.toFloat())) { fillingAthlete(part, full, empty) }
    return image
}

private fun DrawScope.fillingAthlete(part: Float, full: Color, empty: Color) {
    figure(empty)
    if (part > 0f) clipRect(top = size.height * (1f - part.coerceAtMost(1f))) { figure(full) }
}

/** Drawn on a field of 104 by 200: arms up and flexed, feet apart. */
private fun DrawScope.figure(color: Color) = scale(size.height / 200f, Offset.Zero) {
    fun limb(width: Float, vararg points: Pair<Float, Float>) {
        for (side in listOf(1f, -1f)) {
            val path = Path()
            points.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(52 + side * x, y) else path.lineTo(52 + side * x, y) }
            drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    drawCircle(color, 12.5f, Offset(52f, 16f))
    val trunk = Path().apply { moveTo(27f, 45f); lineTo(77f, 45f); lineTo(65f, 98f); lineTo(39f, 98f); close() }
    drawPath(trunk, color)
    drawPath(trunk, color, style = Stroke(9f, join = StrokeJoin.Round))
    drawLine(color, Offset(52f, 26f), Offset(52f, 44f), 11f)
    limb(12f, 25f to 46f, 42f to 50f)
    limb(10.5f, 42f to 50f, 37f to 24f)
    limb(18f, 9.5f to 102f, 14f to 140f)
    limb(13.5f, 14f to 140f, 16f to 184f)
    limb(10f, 16f to 192f, 22f to 194f)
}
