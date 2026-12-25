package com.esf.calisthenics.core.designsystem.avatar

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.domain.avatar.AvatarPose
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.avatar.BodyShape
import com.esf.calisthenics.core.domain.avatar.LookEngine
import com.esf.calisthenics.core.model.Archetype
import com.esf.calisthenics.core.model.AthleteLook
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.AvatarStyle
import com.esf.calisthenics.core.model.Beard
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.Bottom
import com.esf.calisthenics.core.model.EyeColor
import com.esf.calisthenics.core.model.HairCut
import com.esf.calisthenics.core.model.Headwear
import com.esf.calisthenics.core.model.Presentation
import com.esf.calisthenics.core.model.Top
import com.esf.calisthenics.core.model.TrainingGoal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.random.Random

private enum class EditorTab(val title: String) { BODY("Body"), LOOK("Look"), CLOTHES("Clothes") }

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
    /** The last value asks for a close-up of the face. */
    preview: @Composable (AvatarSpec, Modifier, Boolean) -> Unit,
) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val change: (AvatarPrefs) -> Unit = {
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        onChange(it)
    }
    var tab by rememberSaveable { mutableStateOf(EditorTab.BODY) }
    val look = LookEngine.of(prefs, spec.seed)
    val female = LookEngine.isFemale(prefs, spec.seed)
    val wear: (AthleteLook) -> Unit = { change(LookEngine.wear(prefs, it)) }
    // Big changes can be taken back.
    var before by remember { mutableStateOf(emptyList<AvatarPrefs>()) }
    val replace: (AvatarPrefs) -> Unit = { before = (before + prefs).takeLast(20); change(it) }
    fun someone() = LookEngine.wear(prefs, LookEngine.random(nextFace(if (female) 1 else 0), female).copy(keepsColor = true))
    BoxWithConstraints(modifier) {
        val high = maxHeight
        // On its side, the athlete stands next to the choices instead of above them.
        val beside = maxWidth > high
        // Standing, so that the face and the clothes can be seen well.
        @Composable
        fun Stage(modifier: Modifier) = preview(spec.copy(prefs = prefs, shape = shape(body), pose = AvatarPose.STANDING), modifier, tab == EditorTab.LOOK && !prefs.anime)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (beside) Stage(Modifier.weight(0.8f).fillMaxHeight().padding(bottom = 8.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                if (!beside) Stage(Modifier.fillMaxWidth().height((high * 0.38f).coerceIn(130.dp, 420.dp)))
                TabRow(tab.ordinal, containerColor = Color.Transparent, contentColor = EsfColors.OnBackground) {
                    EditorTab.entries.forEach { t ->
                        Tab(tab == t, { tab = t }, text = { Text(t.title, fontSize = cappedSp(14f, 1f), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) })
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
                                }) { p ->
                                    val next = prefs.copy(presentation = p)
                                    // A beard doesn't follow to a female face.
                                    replace(if (prefs.look != null && LookEngine.isFemale(next, spec.seed)) next.copy(look = look.copy(beard = Beard.NONE)) else next)
                                }
                                Hint(
                                    "Training shapes it too: push builds the shoulders, pull the V-taper, legs the legs, core the abs. " +
                                        "Skills and events change your pose, emblems and crowns.",
                                )
                                Label("Main goal")
                                Chips(TrainingGoal.entries, prefs.goal, { it.displayName }) { change(prefs.copy(goal = it)) }
                                Hint("Recommends ${prefs.goal.mode.displayName} circuits.")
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
                                if (prefs.anime) {
                                    Label("Skin tone")
                                    Swatches(AvatarPalette.skins, prefs.skin, { "Skin tone ${it + 1}" }) { change(prefs.copy(skin = it)) }
                                    Label("Hair")
                                    Chips((0 until 5).toList(), prefs.hair, { AvatarPalette.hairNames[it] }) { change(prefs.copy(hair = it)) }
                                } else {
                                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button({ replace(someone()) }, Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Surprise me", fontWeight = FontWeight.Bold) }
                                        OutlinedButton(
                                            { before.lastOrNull()?.let { before = before.dropLast(1); change(it) } },
                                            Modifier.heightIn(min = 48.dp), enabled = before.isNotEmpty(),
                                        ) { Text("Undo") }
                                    }
                                    Label("Start from")
                                    Gallery(look) { s -> replace(LookEngine.wear(prefs.copy(presentation = if (s.female) Presentation.FEM else Presentation.MASC), s.look.copy(keepsColor = true))) }
                                    Label("Face")
                                    OutlinedButton({ replace(LookEngine.wear(prefs, look.copy(face = nextFace(look.face)))) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("New face, same style") }
                                    Label("Skin tone")
                                    Swatches(LookEngine.skins.map { AvatarPalette.rgb(it.rgb) }, look.skin, { "Skin tone ${it + 1}" }) { wear(look.copy(skin = it)) }
                                    Label("Hair")
                                    Chips(HairCut.entries, look.hair, { it.displayName }) { wear(look.copy(hair = it)) }
                                    Label("Hair colour")
                                    Swatches(LookEngine.hairColors.map(AvatarPalette::rgb), look.hairColor, { LookEngine.hairColorNames[it] }) { wear(look.copy(hairColor = it, keepsColor = true)) }
                                    if (!female) {
                                        Label("Beard")
                                        Chips(Beard.entries, look.beard, { it.displayName }) { wear(look.copy(beard = it)) }
                                    }
                                    Label("Eyes")
                                    Chips(EyeColor.entries, look.eyes, { it.displayName }) { wear(look.copy(eyes = it)) }
                                    Label("Eyebrows")
                                    Chips((1..LookEngine.BROWS).toList(), look.brows, { "$it" }) { wear(look.copy(brows = it)) }
                                }
                            }
                            EditorTab.CLOTHES -> if (prefs.anime) {
                                Label("Style")
                                Chips(AvatarStyle.entries, prefs.style, { it.name.lowercase().replaceFirstChar(Char::uppercase) }) { change(prefs.copy(style = it)) }
                                Label("Colour")
                                Swatches(AvatarPalette.colors, prefs.color, { AvatarPalette.colorNames[it] }) { change(prefs.copy(color = it)) }
                            } else Wardrobe(look, wear)
                        }
                    }
                }
            }
        }
    }
}

/** Another face of the same kind: faces with an even and an odd number can belong to a different body type. */
private fun nextFace(face: Int): Int = (Random.nextInt(1, 500_000) * 2) + face.mod(2)

/** What each colour belongs to. */
private enum class Piece(val title: String) { TOP("Top"), BOTTOM("Bottom"), DETAILS("Details"), HEAD("Headwear"), SHOES("Shoes") }

/** One palette for everything, after choosing what to colour, so that the list stays short. */
@Composable
private fun Wardrobe(look: AthleteLook, wear: (AthleteLook) -> Unit) {
    var piece by rememberSaveable { mutableStateOf(Piece.TOP) }
    Label("Top")
    Chips(Top.entries, look.top, { it.displayName }) { piece = if (it == Top.NONE) Piece.BOTTOM else Piece.TOP; wear(look.copy(top = it)) }
    Label("Bottom")
    Chips(Bottom.entries, look.bottom, { it.displayName }) { piece = Piece.BOTTOM; wear(look.copy(bottom = it)) }
    Label("Headwear")
    Chips(Headwear.entries, look.head, { it.displayName }) { if (it != Headwear.NONE) piece = Piece.HEAD; wear(look.copy(head = it)) }
    Label("Shoes")
    Chips(listOf(true, false), look.shoes, { if (it) "Trainers" else "Barefoot" }) { if (it) piece = Piece.SHOES; wear(look.copy(shoes = it)) }
    val worn = Piece.entries.filter {
        when (it) { Piece.TOP -> look.top != Top.NONE; Piece.HEAD -> look.head != Headwear.NONE; Piece.SHOES -> look.shoes; else -> true }
    }
    val shown = piece.takeIf { it in worn } ?: Piece.BOTTOM
    Label("Colour of")
    Chips(worn, shown, { it.title }) { piece = it }
    val now = when (shown) {
        Piece.TOP -> look.topColor; Piece.BOTTOM -> look.bottomColor; Piece.DETAILS -> look.accent; Piece.HEAD -> look.headColor; Piece.SHOES -> look.shoeColor
    }
    Box(Modifier.padding(top = 10.dp)) {
        Swatches(LookEngine.clothColors.map(AvatarPalette::rgb), now, { LookEngine.clothColorNames[it] }) {
            wear(
                when (shown) {
                    Piece.TOP -> look.copy(topColor = it); Piece.BOTTOM -> look.copy(bottomColor = it); Piece.DETAILS -> look.copy(accent = it)
                    Piece.HEAD -> look.copy(headColor = it); Piece.SHOES -> look.copy(shoeColor = it)
                },
            )
        }
    }
}

/** Ready-made athletes side by side, as pictures. */
@Composable
private fun Gallery(look: AthleteLook, onSelect: (LookEngine.Starter) -> Unit) {
    val assets = LocalContext.current.assets
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(LookEngine.gallery, key = { _, s -> s.name }) { i, s ->
            val picture by produceState<ImageBitmap?>(null, s) {
                value = withContext(Dispatchers.IO) { runCatching { assets.open("gallery/${s.name}.webp").use { BitmapFactory.decodeStream(it) }.asImageBitmap() }.getOrNull() }
            }
            val chosen = remember(look) { look.copy(keepsColor = false) == s.look }
            val shape = RoundedCornerShape(16.dp)
            Box(
                Modifier.size(84.dp, 104.dp).clip(shape).background(EsfColors.OnBackground.copy(alpha = 0.08f))
                    .selectable(chosen, role = Role.RadioButton) { onSelect(s) }
                    .semantics { contentDescription = "Ready-made athlete ${i + 1}, ${if (s.female) "woman" else "man"}, ${s.look.hair.displayName.lowercase()} hair" }
                    .border(if (chosen) 3.dp else 0.dp, if (chosen) EsfColors.OnBackground else Color.Transparent, shape),
            ) {
                picture?.let { Image(it, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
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
