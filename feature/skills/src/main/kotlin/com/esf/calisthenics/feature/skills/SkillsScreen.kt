package com.esf.calisthenics.feature.skills

import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import com.esf.calisthenics.core.designsystem.LiveCounterPanel
import com.esf.calisthenics.core.domain.skills.MasteryGrade
import com.esf.calisthenics.core.domain.skills.SkillMasteryState
import com.esf.calisthenics.core.model.MeasureUnit
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.training.MovementTotals
import com.esf.calisthenics.core.designsystem.NumberStepper
import com.esf.calisthenics.core.designsystem.RarityChip
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.domain.skills.SkillStatus
import com.esf.calisthenics.core.model.Rarity
import com.esf.calisthenics.core.model.SkillFamily
import com.esf.calisthenics.core.designsystem.isNarrow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillsScreen(viewModel: SkillsViewModel, onTrain: (com.esf.calisthenics.core.model.Circuit) -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var family by rememberSaveable { mutableStateOf<SkillFamily?>(null) }

    // A long name such as "Freestanding handstand" needs the whole width when the text is large.
    val columns = if (isNarrow()) 1 else 2
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(columns) }) {
            Column {
                Text("Choose a skill", style = MaterialTheme.typography.headlineMedium)
                Text("The app gives you the steps to reach it. ${state.unlockedCount} of ${state.rows.size} unlocked.", color = EsfColors.TextMuted)
            }
        }
        item(span = { GridItemSpan(columns) }) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(family == null, { family = null }, label = { Text("All") })
                SkillFamily.entries.forEach { f -> FilterChip(family == f, { family = if (family == f) null else f }, label = { Text(f.displayName) }) }
            }
        }
        Rarity.entries.forEach { rarity ->
            val rows = state.rows.filter { it.skill.rarity == rarity && (family == null || it.skill.family == family) }
            if (rows.isEmpty()) return@forEach
            item(span = { GridItemSpan(columns) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionHeader(rarity.displayName)
                    Spacer(Modifier.weight(1f))
                    Text("~${rarity.estimatedUnlockPercent}% of athletes", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                }
            }
            items(rows, key = { it.skill.id }) { row -> SkillTile(row) { viewModel.select(row) } }
        }
        // The totals are for looking back, so they come after the choice.
        state.totals?.let { item(span = { GridItemSpan(columns) }) { MovementsCard(it) } }
    }

    state.selected?.let { row ->
        ModalBottomSheet(onDismissRequest = { viewModel.select(null) }, containerColor = EsfColors.Surface) {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
                val hidden = row.status == SkillStatus.Hidden
                Box(Modifier.fillMaxWidth().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
                    SkillBadge(row, 168.dp)
                }
                RarityChip(row.skill.rarity)
                Text(if (hidden) "???" else row.skill.name, style = MaterialTheme.typography.headlineMedium)
                if (hidden) {
                    Text("Only Legends can see this skill. Reach the Legend tier to reveal it.", color = EsfColors.TextMuted)
                    return@Column
                }
                Text(row.skill.description, color = EsfColors.TextMuted)
                Spacer(Modifier.height(8.dp))
                Text("Requirement: ${row.skill.requirement}", fontWeight = FontWeight.Bold)
                Text("Reward: +${row.skill.rarity.xpReward} XP", color = EsfColors.Accent)
                if (row.status != SkillStatus.Unlocked) PathPanel(row.path) { viewModel.select(null); onTrain(it) }

                when (val s = row.status) {
                    is SkillStatus.Locked -> {
                        SectionHeader("Locked")
                        s.reasons.forEach { Text("• $it", color = EsfColors.Loss) }
                    }
                    SkillStatus.Unlocked -> {
                        MasteryPanel(row, state.attempting, viewModel)
                    }
                    SkillStatus.Available -> {
                        SectionHeader("What counts")
                        SkillRules(row)
                        SectionHeader("Claim it")
                        NumberStepper(state.claimValue, viewModel::setValue, row.skill.unit.short)
                        if (row.skill.requiresVideoProof) {
                            Spacer(Modifier.height(8.dp))
                            ProofClipButton(row.skill.id, state.proof, viewModel::setProof)
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = viewModel::claimSelected, modifier = Modifier.fillMaxWidth()) { Text("I did it") }
                    }
                    SkillStatus.Hidden -> Unit
                }
                state.message?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = EsfColors.Accent)
                }
            }
        }
    }
}

/** Every movement in the app: how many are mastered, by family, and the closest ones to go. */
@Composable
private fun MovementsCard(t: MovementTotals) {
    EsfCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text("MOVEMENTS MASTERED", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted)
        Text("${t.mastered} / ${t.total}", style = MaterialTheme.typography.headlineMedium, color = EsfColors.Accent)
        ProgressBar(t.mastered.toFloat() / t.total, Modifier.padding(vertical = 6.dp), height = 6.dp)
        Text(
            "${t.tried} tried · ${t.totalReps} reps and ${t.totalHoldSeconds / 60} min of holds logged",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
        )
        Spacer(Modifier.height(8.dp))
        t.byDomain.forEach { (d, n) ->
            Row(Modifier.fillMaxWidth()) {
                Text(d.displayName, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Text("${n.first} / ${n.second}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
        }
        val next = t.next()
        if (next.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Closest to mastered, in one set", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            next.forEach {
                Text("${it.exercise.name}: ${it.best} / ${it.goal} ${it.exercise.unit.short}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
        }
    }
}

/** The steps to the skill, the athlete's best on each, and today's workout. */
@Composable
private fun PathPanel(path: com.esf.calisthenics.core.domain.skills.SkillPath, onTrain: (com.esf.calisthenics.core.model.Circuit) -> Unit) {
    SectionHeader("Your path")
    ProgressBar(path.progress, Modifier.padding(bottom = 8.dp), height = 6.dp)
    val current = path.current
    path.steps.forEach { s ->
        val u = s.exercise.unit.short
        val now = s === current
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (s.done) "✓" else if (now) "▶" else "○", Modifier.width(26.dp), fontWeight = FontWeight.Black,
                color = if (s.done) EsfColors.Win else if (now) EsfColors.Accent else EsfColors.TextMuted,
            )
            Text(s.exercise.name, Modifier.weight(1f), fontWeight = if (now) FontWeight.Bold else FontWeight.Normal)
            Text(if (s.done) "${s.goal} $u" else "${s.best ?: 0} / ${s.goal} $u", color = if (now) EsfColors.OnBackground else EsfColors.TextMuted)
        }
    }
    Spacer(Modifier.height(10.dp))
    Text("Today's workout · about ${path.workout.estimatedMinutes} min", fontWeight = FontWeight.Bold)
    path.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = EsfColors.Accent) }
    path.workout.blocks.forEach { b ->
        Text(
            "${b.rounds} sets: " + b.items.joinToString(", ") { "${it.target} ${it.exercise.unit.short} ${it.exercise.name.lowercase()}" },
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
        )
    }
    Spacer(Modifier.height(10.dp))
    if (path.trainedToday) {
        Text("You trained this today. Rest now: strength grows between sessions.", color = EsfColors.Accent)
    } else {
        Button(onClick = { onTrain(path.workout) }, modifier = Modifier.fillMaxWidth()) { Text(if (current == null) "Practise the skill" else "Train this skill") }
        Text(
            "2 or 3 times a week, with a rest day between. Warm up first and stop if a joint hurts.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun SkillTile(row: SkillRow, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val unlocked = row.status == SkillStatus.Unlocked
    val dim = row.status is SkillStatus.Locked || row.status == SkillStatus.Hidden
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(EsfColors.Surface)
            .border(if (row.skill.rarity >= Rarity.RARE || unlocked) 2.dp else 1.dp, EsfColors.rarityBrush(row.skill.rarity), shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
        SkillBadge(row, 64.dp)
        Spacer(Modifier.weight(1f))
        if (unlocked) GradeRing(row.mastery, 40.dp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (row.status == SkillStatus.Hidden) "???" else row.skill.name,
            fontWeight = FontWeight.Bold, modifier = Modifier.alpha(if (dim) 0.6f else 1f),
        )
        Text(
            when (row.status) {
                SkillStatus.Unlocked -> "${row.mastery.grade.displayName} · best ${row.mastery.best} ${row.skill.unit.short}"
                SkillStatus.Available -> row.skill.requirement
                SkillStatus.Hidden -> "Legends only"
                is SkillStatus.Locked -> "Locked"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (unlocked) gradeColor(row.mastery.grade) else EsfColors.TextMuted,
        )
        val step = row.path.current
        if (!unlocked && row.status != SkillStatus.Hidden) Text(
            when {
                step == null -> "Ready to try"
                row.path.progress == 0f && (step.best ?: 0) == 0 -> "${row.path.steps.size} steps, not started"
                else -> "Step ${row.path.steps.indexOf(step) + 1} of ${row.path.steps.size}"
            },
            style = MaterialTheme.typography.bodySmall, color = EsfColors.Accent, fontWeight = FontWeight.Bold,
        )
        if (unlocked && row.mastery.nextThreshold != null) {
            ProgressBar(row.mastery.progress, Modifier.padding(top = 6.dp), height = 5.dp)
        }
    }
}

fun gradeColor(g: MasteryGrade): Color = EsfColors.readable(when (g) {
    MasteryGrade.NONE -> Color(0xFF5A5A6A)
    MasteryGrade.UNLOCKED -> Color(0xFF8BC34A)
    MasteryGrade.BRONZE -> Color(0xFFCD7F32)
    MasteryGrade.SILVER -> Color(0xFFC0C0C0)
    MasteryGrade.GOLD -> Color(0xFFFFD54F)
    MasteryGrade.WORLD_CLASS -> Color(0xFFFF7043)
    MasteryGrade.LEGENDARY -> Color(0xFFE040FB)
})

/** Ring filled to the progress toward the next grade, in the current grade's colour. */
@Composable
private fun GradeRing(m: SkillMasteryState, size: Dp) {
    val color = gradeColor(m.grade)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Canvas(Modifier.size(size)) {
            val stroke = 4.dp.toPx()
            val box = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(EsfColors.OnBackground.copy(alpha = 0.15f), 0f, 360f, false, topLeft = Offset(stroke / 2, stroke / 2), size = box, style = Stroke(stroke))
            drawArc(color, -90f, 360f * m.progress, false, topLeft = Offset(stroke / 2, stroke / 2), size = box, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text(m.grade.displayName.take(1), color = color, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun MasteryPanel(row: SkillRow, attempting: Boolean, vm: SkillsViewModel) {
    val m = row.mastery
    val u = row.skill.unit.short
    SectionHeader("Mastery")
    Row(verticalAlignment = Alignment.CenterVertically) {
        GradeRing(m, 64.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(m.grade.displayName, color = gradeColor(m.grade), fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
            Text("Best: ${m.best} $u", fontWeight = FontWeight.Bold)
            val t = m.nextThreshold
            val next = m.grade.next()
            if (t != null && next != null) {
                Text(
                    "${next.displayName}: $t $u (+${(t - m.best).coerceAtLeast(1)}) · +${next.xpReward} XP",
                    style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                )
            } else {
                Text("Top grade reached", style = MaterialTheme.typography.bodySmall, color = EsfColors.Accent)
            }
            m.recordValue?.let { Text("World record: ${it.toInt()} $u", style = MaterialTheme.typography.bodySmall, color = EsfColors.Gold) }
        }
    }
    Spacer(Modifier.height(4.dp))
    Text(
        "Grades: Bronze 2×, Silver 4×, Gold 6× the requirement" +
            (if (m.recordValue != null) ", World-class 75% and Legendary 100% of the world record." else "."),
        style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
    )
    Spacer(Modifier.height(12.dp))
    SectionHeader("What counts")
    SkillRules(row)
    Spacer(Modifier.height(8.dp))
    if (attempting) {
        LiveCounterPanel(
            key = row.skill.id,
            isHold = row.skill.unit == MeasureUnit.SECONDS,
            unitShort = u,
            now = vm::now,
            onConfirm = vm::submitAttempt,
            hint = m.nextThreshold?.let { "Reach $it $u for ${m.grade.next()?.displayName}" },
        )
        TextButton(onClick = vm::cancelAttempt) { Text("Cancel") }
    } else {
        Button(onClick = vm::startAttempt, modifier = Modifier.fillMaxWidth()) {
            Text(if (row.skill.unit == MeasureUnit.SECONDS) "Log attempt (stopwatch)" else "Log attempt (rep counter)")
        }
    }
}

/** The three rules for this skill's challenge type, from the shared rules table. */
@Composable
private fun SkillRules(row: SkillRow) {
    val rule = com.esf.calisthenics.core.domain.challenge.ChallengeRules.forMovement(row.skill.name, row.skill.unit)
    rule.rules.forEach { (k, v) ->
        Text("$k: $v", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 1.dp))
    }
    Text("Warm-up: ${rule.warmUp}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
}
