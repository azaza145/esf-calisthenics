@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.esf.calisthenics.core.designsystem.avatar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.RepeatIconButton
import com.esf.calisthenics.core.domain.currentYear
import com.esf.calisthenics.core.model.BodyProfile
import kotlin.math.roundToInt

private const val LB = 2.20462
private const val INCH = 2.54

/** Age, height and weight, each optional. Stateless: the caller owns [body] and shows the result on the athlete. */
@Composable
fun BodyEditor(body: BodyProfile, onChange: (BodyProfile) -> Unit, modifier: Modifier = Modifier) {
    val year = currentYear()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // One card, so that all three are in view at once on a normal phone.
        EsfCard(Modifier.fillMaxWidth()) {
            Measure("Age", body.age(year), 25, BodyProfile.AGES, { "$it years" }) { onChange(body.copy(birthYear = year - it)) }
            if (body.imperial) {
                Measure("Height", body.heightCm?.let { (it / INCH).roundToInt() }, 69, inches(BodyProfile.HEIGHTS_CM), { "${it / 12} ft ${it % 12} in" }) {
                    onChange(body.copy(heightCm = (it * INCH).roundToInt()))
                }
                Measure("Weight", body.weightKg?.let { (it * LB).roundToInt() }, 155, pounds(BodyProfile.WEIGHTS_KG), { "$it lb" }) {
                    onChange(body.copy(weightKg = it / LB))
                }
            } else {
                Measure("Height", body.heightCm, 175, BodyProfile.HEIGHTS_CM, { "$it cm" }) { onChange(body.copy(heightCm = it)) }
                Measure("Weight", body.weightKg?.roundToInt(), 70, BodyProfile.WEIGHTS_KG, { "$it kg" }) { onChange(body.copy(weightKg = it.toDouble())) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!body.imperial, { onChange(body.copy(imperial = false)) }, label = { Text("cm · kg") })
            FilterChip(body.imperial, { onChange(body.copy(imperial = true)) }, label = { Text("ft · lb") })
            Spacer(Modifier.weight(1f))
            if (body.known) TextButton(onClick = { onChange(BodyProfile(imperial = body.imperial, onAthlete = body.onAthlete, lowImpact = body.lowImpact)) }) {
                Text("Clear", color = EsfColors.TextMuted)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Shape my athlete", fontWeight = FontWeight.Bold)
                Text("Your 3D athlete gets your height, build and age.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            }
            Switch(body.onAthlete, { onChange(body.copy(onAthlete = it)) }, Modifier.semantics { contentDescription = "Shape my athlete" })
        }
        Column {
            Text("Jumping exercises", fontWeight = FontWeight.Bold)
            Text("Without jumps, workouts are easier on your knees, hips and back.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "Auto", false to "With jumps", true to "No jumps").forEach { (v, label) ->
                    FilterChip(body.lowImpact == v, { onChange(body.copy(lowImpact = v)) }, label = { Text(label) })
                }
            }
        }
        Text(
            "Optional. These numbers fit your workouts to you, stay on this phone and are never on your share card.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted, modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

private fun inches(cm: IntRange) = (cm.first / INCH).roundToInt()..(cm.last / INCH).roundToInt()
private fun pounds(kg: IntRange) = (kg.first * LB).roundToInt()..(kg.last * LB).roundToInt()

/** A big number, a slider to get close and − / + for the last step. Nothing is saved until it is touched. */
@Composable
private fun Measure(title: String, value: Int?, start: Int, range: IntRange, show: (Int) -> String, onChange: (Int) -> Unit) {
    val at = value ?: start
    fun set(v: Int) { v.coerceIn(range).let { if (it != value) onChange(it) } }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(
                if (value == null) "Not set" else show(value),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black,
                color = if (value == null) EsfColors.TextMuted else EsfColors.Accent,
            )
        }
        Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            RepeatIconButton({ set(if (value == null) start else at - 1) }, Modifier.size(44.dp)) { Icon(Icons.Filled.Remove, contentDescription = "$title down") }
            Slider(
                value = at.toFloat(), onValueChange = { set(it.roundToInt()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp).semantics {
                    contentDescription = title
                    stateDescription = if (value == null) "Not set" else show(value)
                },
            )
            RepeatIconButton({ set(if (value == null) start else at + 1) }, Modifier.size(44.dp)) { Icon(Icons.Filled.Add, contentDescription = "$title up") }
        }
    }
}
