package com.esf.calisthenics.core.designsystem.avatar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.challenge.SkillSilhouette
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.skills.Pictogram
import com.esf.calisthenics.core.domain.story.TrainingDrive
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The elite look: dark red, almost black. */
object EliteColors {
    val Blood = Color(0xFF8E1020)
    val Ember = Color(0xFFFF4A3D)
    val Night = Color(0xFF16060A)
    val card = Brush.verticalGradient(listOf(Color(0xFF4A0C16), Night))
    val frame = Brush.linearGradient(listOf(Ember, Blood, Color(0xFF3A0810), Blood, Ember))
}

fun driveColor(d: TrainingDrive): Color = when (d) {
    TrainingDrive.READING -> EsfColors.TextMuted
    TrainingDrive.MOTIVATION -> EsfColors.Gold
    TrainingDrive.CONSISTENCY -> EsfColors.Cyan
    TrainingDrive.OBSESSION -> EsfColors.readable(Color(0xFFE0354B))
}

/**
 * The athlete's picture, alive with how they train: rising sparks for Motivation, steady waves for
 * Consistency, embers for Obsession. Elite athletes get a dark red frame with a passing light, inventors a drawn plan
 * around the edge. With [skill] it changes between the portrait and the athlete's best skill.
 * Everything stands still when the phone has animations turned off.
 */
@Composable
fun ProfilePicture(
    spec: AvatarSpec,
    drive: TrainingDrive,
    modifier: Modifier = Modifier,
    elite: Boolean = false,
    inventor: Boolean = false,
    skill: Pictogram? = null,
    auraColor: Color? = null,
    /** Stands in for the drawn portrait: the athlete's own photo. */
    photo: (@Composable (Modifier) -> Unit)? = null,
) {
    val still = LocalReducedMotion.current
    val shape = RoundedCornerShape(16.dp)
    var showSkill by remember { mutableStateOf(false) }
    if (skill != null && !still) LaunchedEffect(skill) {
        while (true) { delay(if (showSkill) 2_500 else 5_000); showSkill = !showSkill }
    }
    val t = if (still) 0.35f else {
        rememberInfiniteTransition(label = "profile").animateFloat(0f, 1f, infiniteRepeatable(tween(4_000, easing = LinearEasing)), label = "t").value
    }
    val color = driveColor(drive)
    val frame = if (elite) EliteColors.frame else Brush.linearGradient(listOf(color, color.copy(alpha = 0.35f)))
    Box(modifier.aspectRatio(200f / 240f).clip(shape).border(if (elite) 3.dp else 2.dp, frame, shape)) {
        AnimatedContent(
            showSkill && skill != null, Modifier.fillMaxSize(),
            transitionSpec = { (fadeIn(tween(500)) + scaleIn(tween(500), 1.15f)) togetherWith (fadeOut(tween(400)) + scaleOut(tween(400), 0.9f)) },
            label = "picture",
        ) { onSkill ->
            if (onSkill && skill != null) {
                Box(Modifier.fillMaxSize().background(if (elite) EliteColors.card else Brush.verticalGradient(listOf(color.copy(alpha = 0.5f), EliteColors.Night))), Alignment.Center) {
                    SkillSilhouette(skill, Modifier.fillMaxSize().padding(10.dp), color = Color.White)
                }
            } else if (photo != null) photo(Modifier.fillMaxSize()) else AnimePortrait(spec, Modifier.fillMaxSize(), auraColor = if (elite) EliteColors.Ember else auraColor)
        }
        Canvas(Modifier.fillMaxSize()) {
            when (drive) {
                TrainingDrive.READING -> Unit
                TrainingDrive.MOTIVATION -> particles(t, 12, color, streak = true)
                TrainingDrive.CONSISTENCY -> waves(t, color)
                TrainingDrive.OBSESSION -> {
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, EliteColors.Blood.copy(alpha = 0.35f + 0.15f * sin(t * 2 * PI.toFloat()))), startY = size.height * 0.55f))
                    particles(t, 22, EliteColors.Ember, streak = false)
                }
            }
            if (inventor) plan(t)
            if (elite) shine(t)
        }
    }
}

/** Sparks or embers that rise and fade. Each one repeats a whole number of times per loop, so the loop has no jump. */
private fun DrawScope.particles(t: Float, count: Int, color: Color, streak: Boolean) {
    for (i in 0 until count) {
        val p = (t * (1 + i % 2) + i * 0.381f) % 1f
        val x = size.width * ((i * 0.618f) % 1f) + sin((p * 2 + i) * PI.toFloat()) * size.width * 0.03f
        val y = size.height * (1f - p)
        val c = color.copy(alpha = (1f - p) * 0.9f)
        val r = size.width * (0.006f + 0.004f * (i % 3))
        if (streak) drawLine(c, Offset(x, y), Offset(x, y + size.height * 0.05f), strokeWidth = r * 1.4f, cap = StrokeCap.Round)
        else drawCircle(c, r * 1.5f, Offset(x, y))
    }
}

/** Even lines that climb at one steady pace. */
private fun DrawScope.waves(t: Float, color: Color) {
    for (i in 0 until 4) {
        val p = (t + i / 4f) % 1f
        val y = size.height * (1f - p * 0.5f)
        drawLine(color.copy(alpha = (1f - p) * 0.7f), Offset(0f, y), Offset(size.width, y), strokeWidth = size.height * 0.006f)
    }
}

/** A builder's plan drawn along the edge. */
private fun DrawScope.plan(t: Float) {
    val c = Color(0xFFBFE6FF)
    val step = size.width / 10
    val glow = (t * 10).toInt()
    for (i in 1 until 10) {
        val a = if (abs(i - glow) <= 1) 0.95f else 0.4f
        val len = if (i % 5 == 0) size.height * 0.05f else size.height * 0.025f
        drawLine(c.copy(alpha = a), Offset(i * step, 0f), Offset(i * step, len), strokeWidth = size.width * 0.008f)
    }
    for (i in 1 until 12) {
        val y = i * step
        val len = if (i % 5 == 0) size.width * 0.06f else size.width * 0.03f
        if (y < size.height) drawLine(c.copy(alpha = if (abs(i - glow) <= 1) 0.95f else 0.4f), Offset(0f, y), Offset(len, y), strokeWidth = size.width * 0.008f)
    }
}

/** A band of light that crosses the picture in the first third of every loop. */
private fun DrawScope.shine(t: Float) {
    if (t > 0.34f) return
    val x = size.width * (t / 0.34f * 2f - 0.5f)
    val w = size.width * 0.3f
    drawRect(
        Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent),
            start = Offset(x - w, 0f), end = Offset(x + w, size.height * 0.3f),
        ),
        size = Size(size.width, size.height),
    )
}
