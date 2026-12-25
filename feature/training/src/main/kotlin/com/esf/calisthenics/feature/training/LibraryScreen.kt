package com.esf.calisthenics.feature.training

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esf.calisthenics.core.avatar3d.MoveDemo
import com.esf.calisthenics.core.designsystem.CompactStepper
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.training.CircuitBuilder
import com.esf.calisthenics.core.domain.training.ExerciseFilter
import com.esf.calisthenics.core.domain.training.ExerciseProgress
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.domain.training.ProgressPoint
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Muscle
import com.esf.calisthenics.core.model.Tier

/** Every exercise, under Train. A workout built here goes to [onStart]. */
@Composable
fun MovesScreen(vm: LibraryViewModel, onStart: (Circuit) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    BackHandler(enabled = !state.atList) { vm.back() }
    LibraryContent(if (state.page == null) state.copy(page = LibraryPage.BROWSE) else state, vm, onStart)
}

/** All moves, exercise pages, "add your own" and the workout builder. */
@Composable
fun LibraryContent(state: LibraryUiState, vm: LibraryViewModel, onStart: (Circuit) -> Unit) {
    // Kept while an exercise is open, so that going back shows the same place in the list.
    val rows = rememberLazyListState()
    when (state.page) {
        LibraryPage.BROWSE -> BrowsePage(state, vm, rows)
        LibraryPage.DETAIL -> state.detail?.let { DetailPage(state, it, vm) }
        LibraryPage.NEW_EXERCISE -> NewExercisePage(vm)
        LibraryPage.BUILDER -> BuilderPage(state, vm, onStart)
        null -> Unit
    }
}

@Composable
private fun TopBar(title: String, kicker: String, onBack: (() -> Unit)?) {
    if (onBack != null) Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("← Back") }
    }
    Text(kicker, style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
    Text(title, style = MaterialTheme.typography.headlineMedium)
}

@Composable
private fun <T> ChipRow(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T?) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected == null, { onSelect(null) }, label = { Text("All") })
        options.forEach { o -> FilterChip(selected == o, { onSelect(if (selected == o) null else o) }, label = { Text(label(o)) }) }
    }
}

private fun unitShort(x: Exercise) = if (x.unit == MeasureUnit.SECONDS) "s" else "reps"
private val levelLabel = mapOf(Tier.BEGINNER to "Beg", Tier.INTERMEDIATE to "Int", Tier.ADVANCED to "Adv", Tier.LEGEND to "Legend")

// --- browse ---------------------------------------------------------------------------------------

@Composable
private fun BrowsePage(state: LibraryUiState, vm: LibraryViewModel, rows: LazyListState) {
    val f = state.filter
    val list = state.visible
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // The list sits above the keyboard, and any tap on a row closes it first and acts in the same tap.
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding(), rows, contentPadding = PaddingValues(20.dp)) {
        item {
            TopBar(
                if (state.pickFor != null) "Pick an exercise" else "All moves",
                "${state.all.size} EXERCISES", if (state.atList) null else vm::back,
            )
            Text(if (state.pickFor != null) "Tap a move to see how it is done, or + to add it at once." else "Tap a move to see how it is done.", color = EsfColors.TextMuted)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                f.query, { vm.setFilter(f.copy(query = it)) }, Modifier.fillMaxWidth(),
                placeholder = { Text("Search a move or a muscle") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); focus.clearFocus() }),
            )
            Spacer(Modifier.height(8.dp))
            // While someone types, the results take the place of the filters.
            if (!typing) {
                ChipRow(Domain.entries, f.domain, { it.displayName }) { vm.setFilter(f.copy(domain = it)) }
                ChipRow(Tier.entries, f.level, { it.displayName }) { vm.setFilter(f.copy(level = it)) }
                ChipRow(Equipment.entries, f.equipment, { it.displayName }) { vm.setFilter(f.copy(equipment = it)) }
                ChipRow(Muscle.entries, f.muscle, { it.displayName }) { vm.setFilter(f.copy(muscle = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(f.skillsOnly, { vm.setFilter(f.copy(skillsOnly = !f.skillsOnly)) }, label = { Text("Skills") })
                    FilterChip(f.customOnly, { vm.setFilter(f.copy(customOnly = !f.customOnly)) }, label = { Text("Mine") })
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = vm::newExercise) { Text("+ Add my own") }
                }
            }
            Text("${list.size} shown", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            Spacer(Modifier.height(6.dp))
        }
        items(list, key = { it.id }) { x ->
            val stats = state.athlete?.let { ExerciseProgress.stats(it, x.id) }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(EsfColors.Surface)
                    .clickable(onClickLabel = "See how it is done") {
                        keyboard?.hide(); focus.clearFocus()
                        vm.showDetail(x)
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(x.name + if (x.custom) " ★" else "", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(x.domain.displayName, x.equipmentName, x.muscles.take(2).joinToString { it.displayName })
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(levelLabel.getValue(x.level), style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
                    stats?.overallBest?.let { Text("best $it ${unitShort(x)}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted) }
                }
                // For those who know the move already. A tap on the row shows it first.
                if (state.pickFor != null) IconButton(onClick = { keyboard?.hide(); focus.clearFocus(); vm.choose(x) }) {
                    Icon(Icons.Filled.Add, contentDescription = "Add without looking: ${x.name}", tint = EsfColors.Accent)
                }
            }
        }
    }
}

// --- detail + progress ---------------------------------------------------------------------------

@Composable
private fun DetailPage(state: LibraryUiState, x: Exercise, vm: LibraryViewModel) {
    val stats = state.athlete?.let { ExerciseProgress.stats(it, x.id) }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TopBar(x.name, x.domain.displayName.uppercase() + if (x.skill) " · SKILL" else "", vm::back)
        Spacer(Modifier.height(8.dp))
        val look = remember(state.athlete) { state.athlete?.let { AvatarEngine.forAthlete(it) } }
        EsfCard(Modifier.fillMaxWidth()) {
            if (MoveGuides.of(x.id) != null) MoveDemo(look, x, Modifier.fillMaxWidth().height(DEMO_HEIGHT))
            Steps(x)
        }
        if (state.pickFor != null) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = { vm.choose(x) }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Choose this exercise", fontWeight = FontWeight.Bold) }
        }
        SectionHeader("Classification")
        EsfCard(Modifier.fillMaxWidth()) {
            Fact("Level", x.level.displayName)
            Fact("Equipment", x.equipmentName)
            Fact("Muscles", x.muscles.joinToString { it.displayName }.ifBlank { "–" })
            Fact("Measured in", if (x.unit == MeasureUnit.SECONDS) "Seconds (hold)" else "Reps")
        }
        SectionHeader("My progress")
        EsfCard(Modifier.fillMaxWidth()) {
            if (stats == null || (stats.sessions == 0 && stats.testBest == null)) {
                Text("Not trained yet. Add it to a workout to start tracking.", color = EsfColors.TextMuted)
            } else {
                stats.best?.let { Fact("Best set", "$it ${unitShort(x)}") }
                stats.testBest?.let { Fact("Best in assessment / tests", "${it} ${unitShort(x)}") }
                stats.heaviestKg?.let { Fact("Heaviest added weight", GearFit.kg(it)) }
                Fact("Sessions", stats.sessions.toString())
                Fact("Total volume", "${stats.totalVolume} ${unitShort(x)}")
                stats.gain?.let { Fact("Since first session", (if (it >= 0) "+" else "") + "$it ${unitShort(x)}") }
                if (stats.points.size >= 2) {
                    Spacer(Modifier.height(10.dp))
                    ProgressCurve(stats.points, Modifier.fillMaxWidth().height(120.dp))
                    Text("Best set per session", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (state.pickFor == null) Button(onClick = { vm.addToCircuit(x) }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Add to a workout", fontWeight = FontWeight.Bold) }
        if (x.custom) {
            TextButton(onClick = { vm.deleteExercise(x.id) }, Modifier.fillMaxWidth()) { Text("Delete my exercise") }
        }
    }
}

@Composable
private fun Fact(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, Modifier.weight(1f), color = EsfColors.TextMuted)
        Text(v, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ProgressCurve(points: List<ProgressPoint>, modifier: Modifier) {
    val accent = EsfColors.Accent
    val grid = EsfColors.TextMuted.copy(alpha = 0.25f)
    Canvas(modifier) {
        val vals = points.map { it.bestRound.toFloat() }
        val max = (vals.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val min = 0f
        fun pos(i: Int): Offset = Offset(
            if (vals.size == 1) size.width / 2 else size.width * i / (vals.size - 1),
            size.height - (vals[i] - min) / (max - min) * size.height * 0.9f - size.height * 0.05f,
        )
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 2f)
        val path = Path().apply { vals.indices.forEach { i -> val p = pos(i); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        drawPath(path, accent, style = Stroke(width = 5f))
        vals.indices.forEach { drawCircle(accent, 7f, pos(it)) }
    }
}

// --- add my own -----------------------------------------------------------------------------------

@Composable
private fun NewExercisePage(vm: LibraryViewModel) {
    var name by remember { mutableStateOf("") }
    var cue by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf(Domain.PUSH) }
    var level by remember { mutableStateOf(Tier.BEGINNER) }
    var equipment by remember { mutableStateOf(Equipment.NONE) }
    var seconds by remember { mutableStateOf(false) }
    var skill by remember { mutableStateOf(false) }
    var muscles by remember { mutableStateOf(setOf<Muscle>()) }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TopBar("Add my own exercise", "LIBRARY", vm::back)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(cue, { cue = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Form cue (optional)") })
        SectionHeader("Type")
        PickRow(Domain.entries, domain, { it.displayName }) { domain = it }
        SectionHeader("Level")
        PickRow(Tier.entries, level, { it.displayName }) { level = it }
        SectionHeader("Equipment")
        PickRow(Equipment.entries, equipment, { it.displayName }) { equipment = it }
        SectionHeader("Muscles")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Muscle.entries.forEach { m ->
                FilterChip(m in muscles, { muscles = if (m in muscles) muscles - m else muscles + m }, label = { Text(m.displayName) })
            }
        }
        SectionHeader("Measured in")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(!seconds, { seconds = false }, label = { Text("Reps") })
            FilterChip(seconds, { seconds = true }, label = { Text("Seconds") })
            FilterChip(skill, { skill = !skill }, label = { Text("It's a skill") })
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                vm.saveExercise(
                    Exercise(
                        "", name, domain, if (seconds) MeasureUnit.SECONDS else MeasureUnit.REPS, cue, equipment, level,
                        muscles.sortedBy { it.ordinal }, skill, custom = true,
                    ),
                )
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        ) { Text("Save exercise", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun <T> PickRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o -> FilterChip(selected == o, { onSelect(o) }, label = { Text(label(o)) }) }
    }
}

// --- circuit builder ----------------------------------------------------------------------------

@Composable
private fun BuilderPage(state: LibraryUiState, vm: LibraryViewModel, onStart: (Circuit) -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TopBar(if (state.draftId == null) "Build a circuit" else "Edit circuit", "MY CIRCUITS", vm::back)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(state.draftName, vm::setName, Modifier.fillMaxWidth(), label = { Text("Circuit name") }, singleLine = true)
        Text(
            "Your own circuits earn XP and track every exercise. They don't change your Elo: only the app's circuits are rated.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 6.dp),
        )
        state.draftBlocks.forEachIndexed { bi, b ->
            SectionHeader("Block ${bi + 1}")
            EsfCard(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    b.name, { n -> vm.updateBlock(bi) { it.copy(name = n.take(30)) } }, Modifier.fillMaxWidth(),
                    label = { Text("Block name") }, placeholder = { Text(b.format.displayName) }, singleLine = true,
                )
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BlockFormat.entries.forEach { fm ->
                        FilterChip(b.format == fm, { vm.updateBlock(bi) { it.copy(format = fm) } }, label = { Text(fm.displayName) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (b.format) { BlockFormat.EMOM -> "Minutes"; BlockFormat.AMRAP -> "Target rounds"; else -> "Rounds" },
                        Modifier.weight(1f),
                    )
                    CompactStepper(b.rounds, { v -> vm.updateBlock(bi) { it.copy(rounds = v.coerceIn(1, CircuitBuilder.MAX_ROUNDS)) } }, "")
                }
                if (b.format == BlockFormat.SETS || b.format == BlockFormat.CIRCUIT) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Rest", Modifier.weight(1f))
                        CompactStepper(b.restSeconds, { v -> vm.updateBlock(bi) { it.copy(restSeconds = v.coerceIn(0, 600)) } }, "s", step = 15)
                    }
                }
                b.items.forEachIndexed { ii, (x, target) ->
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(x.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row {
                                ItemButton(Icons.Filled.KeyboardArrowUp, "Move ${x.name} up") { vm.moveItem(bi, ii, -1) }
                                ItemButton(Icons.Filled.KeyboardArrowDown, "Move ${x.name} down") { vm.moveItem(bi, ii, 1) }
                                ItemButton(Icons.Filled.Close, "Remove ${x.name}") { vm.removeItem(bi, ii) }
                            }
                        }
                        CompactStepper(target, { vm.setTarget(bi, ii, it) }, unitShort(x), step = if (x.unit == MeasureUnit.SECONDS) 5 else 1)
                    }
                    if (x.weighted) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Added weight", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                        TextButton(onClick = { vm.setLoad(bi, ii, x.loadKg - GearFit.STEP_KG) }) { Text("−2.5") }
                        Text(GearFit.kg(x.loadKg), fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { vm.setLoad(bi, ii, x.loadKg + GearFit.STEP_KG) }) { Text("+2.5") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.pickFor(bi) }, enabled = b.items.size < CircuitBuilder.MAX_ITEMS) { Text("+ Exercise") }
                    if (state.draftBlocks.size > 1) TextButton(onClick = { vm.removeBlock(bi) }) { Text("Delete block") }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = vm::addBlock, Modifier.fillMaxWidth()) { Text("+ Add a block") }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { vm.saveCircuit() }, Modifier.weight(1f).heightIn(min = 50.dp)) { Text("Save") }
            Button(onClick = { vm.saveCircuit(onStart) }, Modifier.weight(1f).heightIn(min = 50.dp)) { Text("Save & start", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ItemButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick) { Icon(icon, contentDescription = description, tint = EsfColors.TextMuted, modifier = Modifier.size(20.dp)) }
}

/** "Library & my circuits" card on the Train plan. */
@Composable
fun MyCircuitsCard(state: LibraryUiState, vm: LibraryViewModel, onStart: (Circuit) -> Unit) {
    SectionHeader("Your own")
    EsfCard(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { vm.newCircuit() }, Modifier.fillMaxWidth()) { Text("Make a workout") }
        if (state.saved.isEmpty()) {
            Text(
                "Choose any moves and how many rounds. It is saved here.",
                style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 8.dp),
            )
        }
        state.saved.forEach { c ->
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${c.blocks.sumOf { it.items.size }} exercises · ~${c.estimatedMinutes} min · ${c.tier.displayName}",
                        style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                    )
                    Row {
                        TextButton(onClick = { vm.editCircuit(c) }) { Text("Edit") }
                        TextButton(onClick = { vm.deleteCircuit(c.id) }) { Text("Delete", color = EsfColors.TextMuted) }
                    }
                }
                Button(onClick = { onStart(c) }, modifier = Modifier.size(width = 86.dp, height = 40.dp), contentPadding = PaddingValues(0.dp)) { Text("Load") }
            }
        }
    }
}
