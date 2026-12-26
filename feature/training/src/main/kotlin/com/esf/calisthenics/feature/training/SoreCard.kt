@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.esf.calisthenics.feature.training

import androidx.compose.foundation.layout.Arrangement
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
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.SoreArea

/** Goes easy on a wrist, an elbow or a shoulder, with one tap. On the Train plan and on the page for a pause. */
@Composable
fun SoreCard(athlete: Athlete, today: Long, onChange: (SoreArea, Boolean) -> Unit) {
    val words = JointCare.words(athlete)
    val small = MaterialTheme.typography.bodySmall
    EsfCard(Modifier.fillMaxWidth()) {
        if (words == null) Text("Tap a joint: your workouts go easy on it, and the rest of you keeps training.")
        else Text("Going easy on your $words", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoreArea.entries.forEach { area ->
                FilterChip(area in athlete.sore, { onChange(area, area !in athlete.sore) }, label = { Text(area.word.replaceFirstChar(Char::uppercase)) })
            }
        }
        if (words != null) {
            Text("The app replaces the moves that load it. You earn XP as usual, and your Elo rests too. All better? Tap the joint again.", style = small)
            Text("Not changed: level tests, duels, records and your own circuits. Leave those for later.", Modifier.padding(top = 4.dp), style = small)
            val long = JointCare.long(athlete, today)
            if (long.isNotEmpty()) Text(
                "Sore for ${JointCare.LONG_DAYS / 7} weeks or more: ${long.sorted().joinToString { it.word }}. It's time to ask a doctor or a physiotherapist.",
                Modifier.padding(top = 6.dp), style = small, color = EsfColors.Accent, fontWeight = FontWeight.Bold,
            )
        }
        Text(
            "Stop if it hurts. After a fall, or if it is very painful, swollen, numb or hard to move, see a doctor before you train.",
            Modifier.padding(top = 6.dp), style = small, color = EsfColors.TextMuted,
        )
    }
}
