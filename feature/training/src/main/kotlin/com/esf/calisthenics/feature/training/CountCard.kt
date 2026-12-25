package com.esf.calisthenics.feature.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.challenge.CountBy
import com.esf.calisthenics.core.domain.challenge.WorkoutCounting
import com.esf.calisthenics.core.model.Exercise

/** One choice for the whole workout: how the reps and seconds are counted. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CountCard(chosen: CountBy, exercises: List<Exercise>, cameraReady: Boolean, onChoose: (CountBy) -> Unit) {
    EsfCard(Modifier.fillMaxWidth()) {
        Text("How to count this workout", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CountBy.entries.forEach { by ->
                FilterChip(chosen == by, { onChoose(by) }, enabled = by != CountBy.CAMERA || cameraReady, label = { Text(by.title) })
            }
        }
        Text(chosen.info, style = MaterialTheme.typography.bodySmall)
        val o = WorkoutCounting.outlook(exercises, chosen, cameraReady)
        Text(
            when {
                o.others.isEmpty() -> "Used for every exercise. You can change it at any time."
                else -> "Fits ${o.fits} of ${o.total} exercises. The others: ${o.others.joinToString(", ") { it.title.lowercase() }}."
            },
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp),
        )
    }
}
