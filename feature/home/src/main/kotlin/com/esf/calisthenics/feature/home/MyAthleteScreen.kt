@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.esf.calisthenics.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.rivals.RivalSimulator
import com.esf.calisthenics.core.model.Domain

/** Full-screen view of the athlete: orbit and zoom, compare with a rival, and see why the body looks as it does. */
@Composable
fun MyAthleteScreen(viewModel: HomeViewModel, onBack: () -> Unit, onEdit: () -> Unit) {
    val athlete by viewModel.athlete.collectAsStateWithLifecycle()
    val a = athlete ?: return
    val spec = remember(a) { AvatarEngine.forAthlete(a) }
    var compare by rememberSaveable { mutableStateOf(false) }
    var flat by rememberSaveable { mutableStateOf(false) }
    val rival = remember(a.rating) {
        RivalSimulator.seed().maxByOrNull { it.rating }?.let { AvatarEngine.forRival(it) }
    }
    val rivalName = remember(a.rating) { RivalSimulator.seed().maxByOrNull { it.rating }?.name }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Column(Modifier.weight(1f)) {
                Text("MY ATHLETE", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
                Text(a.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
            }
            OutlinedButton(onClick = onEdit) { Text("Edit look") }
        }
        AthleteStage(
            spec, Modifier.fillMaxWidth().height(shareOfHeight(0.52f, 220.dp, 700.dp)).padding(horizontal = 12.dp),
            rival = if (compare) rival else null, force2D = flat,
        )
        Text(
            if (flat) "2D view" else "Drag to orbit · pinch to zoom",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
        FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(compare, { compare = !compare }, label = { Text("Compare with ${rivalName ?: "the #1"}") })
            FilterChip(flat, { flat = !flat }, label = { Text("2D") })
        }
        Column(Modifier.padding(20.dp)) {
            SectionHeader("Built from your training")
            EsfCard(Modifier.fillMaxWidth()) {
                val scores = (a.verification ?: a.assessment?.takeIf { !it.estimated })?.domainScores.orEmpty()
                BodyRow("Shoulders & chest", "Push", scores[Domain.PUSH], spec.shoulders, 0.8f, 1.3f)
                BodyRow("Lats (V-taper)", "Pull", scores[Domain.PULL], spec.vTaper, 0f, 1f)
                BodyRow("Arms", "Push + pull", null, spec.arms, 0.8f, 1.3f)
                BodyRow("Legs", "Legs", scores[Domain.LEGS], spec.legs, 0.8f, 1.3f)
                BodyRow("Abs", "Core", scores[Domain.CORE], spec.abs, 0f, 1f)
                BodyRow("Lean build", "Endurance", scores[Domain.ENDURANCE], spec.lean, 0f, 1f)
                Spacer(Modifier.height(8.dp))
                Text("Pose: ${poseName(spec.pose)} (your best skill grade)", fontWeight = FontWeight.Bold)
                Text(
                    "Aura: ${spec.tier.displayName}${if (!spec.verified) " (unverified)" else ""} · crowns ${spec.crowns} · medals ${spec.medals} · emblems ${spec.emblems.size}",
                    style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
                )
                Text(AvatarEngine.describe(spec), style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
        }
    }
}

@Composable
private fun BodyRow(label: String, source: String, score: Double?, value: Float, min: Float, max: Float) {
    Column(Modifier.padding(vertical = 5.dp)) {
        Row {
            Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("$source${score?.let { " ${it.toInt()}/100" } ?: ""}", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            Spacer(Modifier.width(4.dp))
        }
        ProgressBar(((value - min) / (max - min)).coerceIn(0f, 1f), Modifier.padding(top = 4.dp), height = 6.dp)
    }
}
