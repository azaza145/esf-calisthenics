package com.esf.calisthenics.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.model.Rarity
import com.esf.calisthenics.core.model.Tier

@Composable
fun EsfCard(
    modifier: Modifier = Modifier,
    brush: Brush? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .then(if (brush != null) Modifier.background(brush) else Modifier.background(EsfColors.Surface))
            // Lit from above, like the hall behind it.
            .border(1.dp, Brush.verticalGradient(listOf(EsfColors.OnBackground.copy(alpha = 0.18f), EsfColors.OnBackground.copy(alpha = 0.04f))), shape)
            .padding(16.dp),
        content = content,
    )
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = EsfColors.TextMuted,
        modifier = modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}

/** Tier pill. An [unverified] tier is greyed out and labelled, because it only comes from a self-report. */
@Composable
fun TierBadge(tier: Tier, modifier: Modifier = Modifier, large: Boolean = false, unverified: Boolean = false) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .then(
                if (unverified) Modifier.background(Color(0xFF3A3A48)).border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                else Modifier.background(EsfColors.tierBrush(tier)),
            )
            .padding(horizontal = if (large) 18.dp else 10.dp, vertical = if (large) 8.dp else 4.dp),
    ) {
        val style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelSmall
        LineText(
            tier.displayName.uppercase() + if (unverified) " · UNVERIFIED" else "",
            color = if (unverified) Color.White.copy(alpha = 0.7f) else if (tier == Tier.LEGEND) Color.Black else Color.White,
            style = style, fontSize = style.fontSize, fontWeight = FontWeight.Black,
        )
    }
}

@Composable
fun RarityChip(rarity: Rarity, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(EsfColors.rarityBrush(rarity))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(rarity.displayName.uppercase(), color = Color.Black, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, brush: Brush? = null, height: Dp = 10.dp, track: Color = EsfColors.OnBackground.copy(alpha = 0.08f)) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(800), label = "progress")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(track),
    ) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .height(height)
                .clip(CircleShape)
                .background(brush ?: Brush.horizontalGradient(listOf(EsfColors.AccentDeep, EsfColors.Accent))),
        )
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null, accent: Color = EsfColors.OnBackground) {
    EsfCard(modifier) {
        LineText(label.uppercase(), style = MaterialTheme.typography.labelSmall, fontSize = cappedSp(11f), color = EsfColors.TextMuted)
        LineText(value, style = MaterialTheme.typography.headlineMedium, fontSize = cappedSp(28f), color = accent)
        if (sub != null) LineText(sub, style = MaterialTheme.typography.bodySmall, fontSize = cappedSp(12f), color = EsfColors.TextMuted)
    }
}

/**
 * An icon button that repeats while it is held, so that a number far away doesn't take fifty taps.
 * It follows the finger itself, not the "pressed" state: on a busy page quick taps look like one long press there, and the number ran away.
 */
@Composable
fun RepeatIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    val action by rememberUpdatedState(onClick)
    // Letting go after a hold also counts as a click: that one is dropped.
    var held by remember { mutableStateOf(false) }
    FilledTonalIconButton(
        onClick = { if (held) held = false else action() },
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                held = false
                if (letGo(400)) return@awaitEachGesture
                held = true
                do action() while (!letGo(60))
            }
        },
        content = icon,
    )
}

/** True once the finger is up, has left the button or scrolls the page; false when it still rests there after [millis]. */
private suspend fun AwaitPointerEventScope.letGo(millis: Long): Boolean =
    // The short second wait lets a finger that is already up be seen first, after a picture that took long.
    goneWithin(millis) || goneWithin(20)

private suspend fun AwaitPointerEventScope.goneWithin(millis: Long): Boolean =
    withTimeoutOrNull(millis) { while (!gone()) awaitPointerEvent(PointerEventPass.Final); true } ?: gone()

private fun AwaitPointerEventScope.gone(): Boolean = currentEvent.changes.let { all ->
    all.none { it.pressed } || all.any { it.isOutOfBounds(size, extendedTouchPadding) || it.positionChanged() && it.isConsumed }
}

/** +/- stepper with an editable number in the middle. */
@Composable
fun NumberStepper(value: Int, onValueChange: (Int) -> Unit, unit: String, modifier: Modifier = Modifier, step: Int = 1) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RepeatIconButton({ onValueChange((value - step).coerceAtLeast(0)) }, Modifier.size(48.dp)) {
            Icon(Icons.Filled.Remove, contentDescription = "Less")
        }
        // Keep the typed text locally so the field can be emptied (no snap back to "0").
        var text by remember { mutableStateOf(value.toString()) }
        if ((text.toIntOrNull() ?: 0) != value) text = value.toString()
        OutlinedTextField(
            value = text,
            onValueChange = { s ->
                val digits = s.filter(Char::isDigit).take(4).trimStart('0').ifEmpty { if (s.isEmpty()) "" else "0" }
                text = digits
                onValueChange(digits.toIntOrNull() ?: 0)
            },
            singleLine = true,
            suffix = { Text(unit) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
            modifier = Modifier.width(130.dp),
        )
        RepeatIconButton({ onValueChange(value + step) }, Modifier.size(48.dp)) {
            Icon(Icons.Filled.Add, contentDescription = "More")
        }
    }
}

@Composable
fun ScoreRow(label: String, raw: String, score: Double, color: Color = EsfColors.Accent) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text("$raw · ${score.toInt()}", style = MaterialTheme.typography.bodyMedium, color = EsfColors.TextMuted)
        }
        ProgressBar((score / 100.0).toFloat(), Modifier.padding(top = 4.dp), Brush.horizontalGradient(listOf(color.copy(alpha = 0.6f), color)), height = 6.dp)
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/** Full-screen gate for features that need a verified level (leaderboard, duels, events). */
@Composable
fun VerifyGate(title: String, what: String, onVerify: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(20.dp)) {
        Text("LOCKED", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
        Text(title, style = MaterialTheme.typography.headlineMedium)
        androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
        EsfCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = EsfColors.TextMuted)
                androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                Text("Verify your level first", fontWeight = FontWeight.Bold)
            }
            Text(
                "$what are only open to verified athletes, so every rating here comes from tests the app has measured live. " +
                    "Your self-reported tier and Elo 1000 are provisional.",
                style = MaterialTheme.typography.bodyMedium, color = EsfColors.TextMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
            androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
            androidx.compose.material3.Button(onClick = onVerify, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text("Start the verification circuit", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Small −/value/+ control for per-round logging. */
@Composable
fun CompactStepper(value: Int, onValueChange: (Int) -> Unit, unit: String, modifier: Modifier = Modifier, step: Int = 1) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        RepeatIconButton({ onValueChange((value - step).coerceAtLeast(0)) }, Modifier.size(40.dp)) {
            Icon(Icons.Filled.Remove, contentDescription = "Less")
        }
        Text(
            "$value $unit",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
            modifier = Modifier.widthIn(min = 72.dp),
        )
        RepeatIconButton({ onValueChange(value + step) }, Modifier.size(40.dp)) {
            Icon(Icons.Filled.Add, contentDescription = "More")
        }
    }
}
