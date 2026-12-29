package com.esf.calisthenics.core.designsystem.challenge

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.esf.calisthenics.core.domain.skills.PictoLimb
import com.esf.calisthenics.core.domain.skills.Pictogram
import kotlin.math.hypot

/** Black athlete silhouette of a skill, drawn as vectors so it stays sharp at any size. */
@Composable
fun SkillSilhouette(
    pic: Pictogram,
    modifier: Modifier = Modifier,
    color: Color = Color.Black,
    propColor: Color = color.copy(alpha = 0.55f),
    /** Colour of the arms and legs, so that they stay readable in front of the body. */
    limbColor: Color = color,
) {
    Canvas(modifier) { drawSilhouette(pic, color, propColor, limbColor) }
}

/** The same outside a page, for pictures that are shared. Fills the area it is drawn in. */
fun DrawScope.drawSilhouette(pic: Pictogram, color: Color, propColor: Color, limbColor: Color = color) {
    val s = size.minDimension / 100f
    val ox = (size.width - 100f * s) / 2
    val oy = (size.height - 100f * s) / 2
    fun o(x: Float, y: Float) = Offset(ox + x * s, oy + y * s)
    pic.props.forEach { pr ->
        drawLine(propColor, o(pr.a.x, pr.a.y), o(pr.b.x, pr.b.y), strokeWidth = pr.width * s, cap = StrokeCap.Round)
    }
    // Limbs 0 and 1 are the neck and the torso.
    pic.limbs.forEachIndexed { i, l -> drawLimb(l, s, ::o, if (i < 2) color else limbColor) }
    drawCircle(color, pic.headRadius * s, o(pic.head.x, pic.head.y))
}

/** A tapered capsule: a circle at each end joined by the tangent quad. */
private fun DrawScope.drawLimb(l: PictoLimb, s: Float, o: (Float, Float) -> Offset, color: Color) {
    val a = o(l.a.x, l.a.y)
    val b = o(l.b.x, l.b.y)
    val ra = l.wa * s / 2
    val rb = l.wb * s / 2
    val len = hypot(b.x - a.x, b.y - a.y)
    drawCircle(color, ra, a)
    drawCircle(color, rb, b)
    if (len < 0.01f) return
    val nx = -(b.y - a.y) / len
    val ny = (b.x - a.x) / len
    val path = Path().apply {
        moveTo(a.x + nx * ra, a.y + ny * ra)
        lineTo(b.x + nx * rb, b.y + ny * rb)
        lineTo(b.x - nx * rb, b.y - ny * rb)
        lineTo(a.x - nx * ra, a.y - ny * ra)
        close()
    }
    drawPath(path, color)
}

