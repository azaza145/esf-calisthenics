package com.esf.calisthenics.core.designsystem.avatar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.avatar.BodyShape
import com.esf.calisthenics.core.model.Archetype
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.AvatarStyle
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.Presentation
import com.esf.calisthenics.core.model.TrainingGoal

private enum class EditorTab(val title: String) { BODY("Body"), LOOK("Look"), STYLE("Style") }

/**
 * The athlete stays in view on top while the choices below scroll, grouped in three tabs. Needs a bounded height.
 * Stateless: the caller owns [prefs] and [body]. [shape] turns the body data into the build of this athlete.
 */
@Composable
fun AvatarEditor(
    spec: AvatarSpec,
    prefs: AvatarPrefs,
    onChange: (AvatarPrefs) -> Unit,
    body: BodyProfile,
    onBody: (BodyProfile) -> Unit,
    shape: (BodyProfile) -> BodyShape,
    modifier: Modifier = Modifier,
    preview: @Composable (AvatarSpec, Modifier) -> Unit,
) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val change: (AvatarPrefs) -> Unit = {
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        onChange(it)
    }
    var tab by rememberSaveable { mutableStateOf(EditorTab.BODY) }
    BoxWithConstraints(modifier) {
        val stage = (maxHeight * 0.38f).coerceIn(150.dp, 340.dp)
        Column(Modifier.fillMaxSize()) {
            preview(spec.copy(prefs = prefs, shape = shape(body)), Modifier.fillMaxWidth().height(stage))
            TabRow(tab.ordinal, containerColor = Color.Transparent, contentColor = EsfColors.OnBackground) {
                EditorTab.entries.forEach { t ->
                    Tab(tab == t, { tab = t }, text = { Text(t.title, fontWeight = FontWeight.Bold) })
                }
            }
            // Every tab starts at its top.
            key(tab) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 16.dp)) {
                    when (tab) {
                        EditorTab.BODY -> {
                            BodyEditor(body, onBody)
                            Label("Body type")
                            Chips(Presentation.entries, prefs.presentation, {
                                when (it) { Presentation.MASC -> "Masculine"; Presentation.FEM -> "Feminine"; Presentation.NEUTRAL -> "Neutral" }
                            }) { change(prefs.copy(presentation = it)) }
                            Hint(
                                "Training shapes it too: push builds the shoulders, pull the V-taper, legs the legs, core the abs. " +
                                    "Skills and events change your pose, emblems and crowns.",
                            )
                        }
                        EditorTab.LOOK -> {
                            Label("Drawing")
                            Chips(listOf(false, true), prefs.anime, { if (it) "Anime" else "Realistic" }) { change(prefs.copy(anime = it)) }
                            if (prefs.anime) {
                                Label("Archetype")
                                val current = prefs.archetype ?: Archetype.from(prefs.style, prefs.goal)
                                Chips(Archetype.entries, current, { it.displayName }) { change(prefs.copy(archetype = it)) }
                                Hint(current.tagline + ". Your face, eyes and marks are unique to you.")
                            }
                            Label("Skin tone")
                            Swatches(AvatarPalette.skins, prefs.skin, { "Skin tone ${it + 1}" }) { change(prefs.copy(skin = it)) }
                            Label("Hair")
                            Chips((0 until 5).toList(), prefs.hair, { AvatarPalette.hairNames[it] }) { change(prefs.copy(hair = it)) }
                        }
                        EditorTab.STYLE -> {
                            Label("Style")
                            Chips(AvatarStyle.entries, prefs.style, { it.name.lowercase().replaceFirstChar(Char::uppercase) }) { change(prefs.copy(style = it)) }
                            Label("Colour")
                            Swatches(AvatarPalette.colors, prefs.color, { AvatarPalette.colorNames[it] }) { change(prefs.copy(color = it)) }
                            Label("Main goal")
                            Chips(TrainingGoal.entries, prefs.goal, { it.displayName }) { change(prefs.copy(goal = it)) }
                            Hint("Recommends ${prefs.goal.mode.displayName} circuits.")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun Label(text: String) =
    Text(text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))

/** Wraps instead of scrolling sideways, so that no choice is hidden. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(o == selected, { onSelect(o) }, label = { Text(label(o)) }) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Swatches(colors: List<Color>, selected: Int, name: (Int) -> String, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEachIndexed { i, c ->
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .selectable(i == selected, role = Role.RadioButton) { onSelect(i) }
                    .semantics { contentDescription = name(i) }
                    .border(if (i == selected) 3.dp else 0.dp, if (i == selected) EsfColors.OnBackground else Color.Transparent, CircleShape)
                    .padding(6.dp).clip(CircleShape).background(c),
            )
        }
    }
}
