package com.esf.calisthenics.core.designsystem.avatar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.model.Archetype
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.AvatarStyle
import com.esf.calisthenics.core.model.Presentation
import com.esf.calisthenics.core.model.TrainingGoal

/** Live preview + every choice. Stateless: the caller owns [prefs]. */
@Composable
fun AvatarEditor(
    spec: AvatarSpec,
    prefs: AvatarPrefs,
    onChange: (AvatarPrefs) -> Unit,
    modifier: Modifier = Modifier,
    preview: (@Composable (AvatarSpec) -> Unit)? = null,
) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val change: (AvatarPrefs) -> Unit = {
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        onChange(it)
    }
    Column(modifier) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (preview != null) preview(spec.copy(prefs = prefs)) else AvatarView(spec.copy(prefs = prefs), size = 200.dp)
        }
        Text(
            "Your body is drawn from your real scores: push builds the shoulders, pull the V-taper, legs the legs, core the abs. " +
                "Unlock skills and win events to change your pose, emblems and crowns.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
        )
        Label("Look")
        Chips(listOf(true, false), prefs.anime, { if (it) "Anime" else "Realistic" }) { change(prefs.copy(anime = it)) }
        if (prefs.anime) {
            Label("Archetype")
            val current = prefs.archetype ?: Archetype.from(prefs.style, prefs.goal)
            Chips(Archetype.entries, current, { it.displayName }) { change(prefs.copy(archetype = it)) }
            Text(current.tagline + ". Your face, eyes and marks are unique to you.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        }
        Label("Style")
        Chips(AvatarStyle.entries, prefs.style, { it.name.lowercase().replaceFirstChar(Char::uppercase) }) { change(prefs.copy(style = it)) }
        Label("Main goal")
        Chips(TrainingGoal.entries, prefs.goal, { it.displayName }) { change(prefs.copy(goal = it)) }
        Text("Recommends ${prefs.goal.mode.displayName} circuits.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        Label("Colour")
        Swatches(AvatarPalette.colors, prefs.color) { change(prefs.copy(color = it)) }
        Label("Skin tone")
        Swatches(AvatarPalette.skins, prefs.skin) { change(prefs.copy(skin = it)) }
        Label("Hair")
        Chips((0 until 5).toList(), prefs.hair, { AvatarPalette.hairNames[it] }) { change(prefs.copy(hair = it)) }
        Label("Body")
        Chips(Presentation.entries, prefs.presentation, {
            when (it) { Presentation.MASC -> "Masculine"; Presentation.FEM -> "Feminine"; Presentation.NEUTRAL -> "Neutral" }
        }) { change(prefs.copy(presentation = it)) }
    }
}

@Composable
private fun Label(text: String) =
    Text(text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))

@Composable
private fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(o == selected, { onSelect(o) }, label = { Text(label(o)) }) }
    }
}

@Composable
private fun Swatches(colors: List<Color>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.forEachIndexed { i, c ->
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(c)
                    .border(if (i == selected) 3.dp else 0.dp, EsfColors.OnBackground, CircleShape)
                    .clickable { onSelect(i) },
            )
        }
    }
}
