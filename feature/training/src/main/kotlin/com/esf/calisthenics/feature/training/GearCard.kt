@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.esf.calisthenics.feature.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.esf.calisthenics.core.designsystem.CompactStepper
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.GearProfile

/** What people are asked about. A wall and a chair are everywhere. */
private val asked = Equipment.entries - setOf(Equipment.NONE, Equipment.WALL, Equipment.BENCH)
private val park = setOf(Equipment.BAR, Equipment.DIP_BARS, Equipment.RINGS, Equipment.PARALLETTES)

/** "What do you train with?" on the Train plan: equipment, and bodyweight or added weight. */
@Composable
fun GearCard(athlete: Athlete, onChange: (GearProfile) -> Unit) {
    val gear = athlete.gear
    var open by rememberSaveable { mutableStateOf(false) }
    val now = gear ?: GearProfile(owned = park)
    SectionHeader("What do you train with?")
    EsfCard(Modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!now.addWeight, { onChange(now.copy(addWeight = false)) }, label = { Text("Bodyweight") })
            FilterChip(
                now.addWeight,
                { onChange(now.copy(addWeight = true, owned = now.owned + Equipment.WEIGHT)) }, label = { Text("Added weight") },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (gear == null) "Full park" else gear.owned.sortedBy { it.ordinal }.joinToString { it.displayName }.ifEmpty { "No equipment" },
                Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
            )
            TextButton(onClick = { open = !open }) { Text(if (open) "Done" else "Change") }
        }
        if (open) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(now.owned.isEmpty(), { onChange(now.copy(owned = emptySet(), addWeight = false)) }, label = { Text("Nothing") })
                asked.forEach { e ->
                    FilterChip(
                        e in now.owned,
                        {
                            val owned = if (e in now.owned) now.owned - e else now.owned + e
                            onChange(now.copy(owned = owned, addWeight = now.addWeight && Equipment.WEIGHT in owned))
                        },
                        label = { Text(e.displayName) },
                    )
                }
            }
        }
        if (now.addWeight) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Heaviest weight you can add", Modifier.weight(1f))
            CompactStepper(now.maxKg.toInt(), { onChange(now.copy(maxKg = it.toDouble().coerceIn(5.0, 200.0))) }, "kg", step = 5)
        }
        remember(athlete) { GearFit.notes(athlete) }.forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
