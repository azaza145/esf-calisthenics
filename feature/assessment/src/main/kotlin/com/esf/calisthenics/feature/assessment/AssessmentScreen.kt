package com.esf.calisthenics.feature.assessment

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.NumberStepper
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.ScoreRow
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.TierBadge
import com.esf.calisthenics.core.model.AssessmentResult
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier

@Composable
fun AssessmentScreen(viewModel: AssessmentViewModel, onFinished: () -> Unit, onVerify: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    androidx.activity.compose.BackHandler(enabled = state.step > 0 && state.result == null) { viewModel.back() }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
    ) {
        val result = state.result
        if (result != null) {
            ResultContent(result, onFinished, onVerify)
            return@Column
        }
        if (state.step > 0) {
            Text("Test ${state.step} of ${state.tests.size}", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted)
            ProgressBar(state.step / state.tests.size.toFloat(), Modifier.padding(vertical = 8.dp))
        }
        AnimatedContent(
            targetState = state.step,
            transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut() },
            label = "step",
        ) { step ->
            if (step == 0) Intro(state, viewModel::setName) else {
                val test = state.tests[step - 1]
                Column {
                    Spacer(Modifier.height(16.dp))
                    Text(test.domain.displayName.uppercase(), style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
                    Text(test.title, style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                        com.esf.calisthenics.core.designsystem.challenge.DemoLoop(
                            com.esf.calisthenics.core.domain.challenge.ChallengePictograms.demo(test),
                            Modifier.size(96.dp), test.title,
                        )
                        Spacer(Modifier.size(12.dp))
                        EsfCard(Modifier.weight(1f)) {
                            Text(test.instructions, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    // Same rules as the live test, so self-reported numbers mean the same thing.
                    val rule = com.esf.calisthenics.core.domain.challenge.ChallengeRules.forTest(test)
                    Spacer(Modifier.height(8.dp))
                    rule.rules.forEach { (k, v) -> Text("$k: $v", style = MaterialTheme.typography.bodySmall) }
                    Text("Count only clean reps. Form checklist: " + rule.checklist.joinToString(" "), style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
                    Spacer(Modifier.height(28.dp))
                    NumberStepper(
                        value = state.values.getValue(test),
                        onValueChange = { viewModel.setValue(test, it) },
                        unit = test.unit.short,
                        step = if (test.unit == MeasureUnit.SECONDS) 5 else 1,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Legend standard: ${test.anchors[3].toInt()}+ ${test.unit.short}",
                        style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
        Spacer(Modifier.height(32.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.step > 0) OutlinedButton(onClick = viewModel::back, Modifier.weight(1f)) { Text("Back") }
            Button(
                onClick = viewModel::next,
                enabled = !state.submitting && (state.step > 0 || state.name.isNotBlank()),
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
            ) {
                Text(
                    when {
                        state.step == 0 -> "Start the test"
                        state.step == state.tests.size -> "See my category"
                        else -> "Next"
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun Intro(state: AssessmentUiState, onName: (String) -> Unit) {
    Column {
        Spacer(Modifier.height(24.dp))
        Text(if (state.isRetake) "RE-TEST" else "WELCOME TO ESF", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
        Text("Find your level", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(12.dp))
        Text(
            "Seven tests, about 30 minutes. Rest 3–5 minutes between each and give every one your best strict effort. " +
                "Your answers give a provisional category; a live verification circuit then confirms it and sets your Elo.",
            style = MaterialTheme.typography.bodyLarge, color = EsfColors.TextMuted,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Tier.entries.forEach { TierBadge(it) } }
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(state.name, onName, label = { Text("Athlete name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        SectionHeader("The tests")
        state.tests.forEachIndexed { i, t ->
            Text("${i + 1}. ${t.title}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
        }
    }
}

@Composable
private fun ResultContent(result: AssessmentResult, onFinished: () -> Unit, onVerify: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(24.dp))
        Text("PROVISIONAL CATEGORY", style = MaterialTheme.typography.labelSmall, color = EsfColors.TextMuted)
        Spacer(Modifier.height(12.dp))
        TierBadge(result.tier, large = true, unverified = true)
        Spacer(Modifier.height(12.dp))
        Text("${result.composite.toInt()} / 100", style = MaterialTheme.typography.displaySmall)
        Text("Elo 1000 (provisional) · 0 XP", color = EsfColors.Accent, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        EsfCard(Modifier.fillMaxWidth()) {
            Text("Self-reported, so not counted yet", fontWeight = FontWeight.Bold)
            Text(
                "We can't know you really did these reps. Run the live verification circuit to confirm your tier " +
                    "and get your real Elo (up to ${result.initialRating} from these numbers). Until then: no ranking, duels or events.",
                style = MaterialTheme.typography.bodyMedium, color = EsfColors.TextMuted,
            )
        }
        if (result.compositeTier != result.tier) {
            Spacer(Modifier.height(12.dp))
            EsfCard(Modifier.fillMaxWidth()) {
                Text(
                    "Your total reached ${result.compositeTier.displayName}, but one test is below that tier's minimum. " +
                        "Bring up ${result.weakDomains.first().displayName.lowercase()} and re-test.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    SectionHeader("Breakdown")
    result.scores.forEach { s ->
        ScoreRow(s.test.title, "${s.raw.toInt()} ${s.test.unit.short}", s.score, EsfColors.tier(result.tier))
    }
    SectionHeader("Profile")
    ScoreRow("Strength", "", result.strengthScore)
    ScoreRow("Endurance", "", result.enduranceScore)
    Spacer(Modifier.height(8.dp))
    EsfCard(Modifier.fillMaxWidth()) {
        Text("Focus: " + result.weakDomains.joinToString(" & ") { it.displayName }, fontWeight = FontWeight.Bold)
        Text(
            if (result.recommendHybrid) "Your strength and endurance are out of balance. Hybrid circuits are recommended."
            else "Your circuits will put these first and add an extra set.",
            style = MaterialTheme.typography.bodyMedium, color = EsfColors.TextMuted,
        )
    }
    Spacer(Modifier.height(24.dp))
    Button(onClick = onVerify, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text("Verify my level now", fontWeight = FontWeight.Bold)
    }
    OutlinedButton(onClick = onFinished, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("Later, go to Home")
    }
}
