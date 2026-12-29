package com.esf.calisthenics.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.growth.AthleteReport
import com.esf.calisthenics.core.domain.growth.ProFeature
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** In place of something that belongs to a plan the athlete doesn't have: what it is, and the way to the plans. */
@Composable
internal fun ColumnScope.LockedFeature(f: ProFeature, onPro: () -> Unit) {
    EsfCard(Modifier.fillMaxWidth()) {
        Text("This is part of ESF ${f.plan.title}", color = EsfColors.Gold, fontWeight = FontWeight.Black)
        Text(f.detail + ".", modifier = Modifier.padding(top = 4.dp))
    }
    Button(onClick = onPro, Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 52.dp)) { Text("See the plans", fontWeight = FontWeight.Black) }
}

/** The athlete's training on paper, for a coach, a club or a sponsor. */
@Composable
fun ReportScreen(c: AppContainer, onPro: () -> Unit, onBack: () -> Unit) {
    val a = athleteOf(c) ?: return
    val g = growthOf(c)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val now = remember { c.clock.nowMillis() }
    Screen("Athlete report", DateFormat.getDateInstance().format(Date(now)), onBack) {
        if (!unlocked(c, g, ProFeature.REPORT)) { LockedFeature(ProFeature.REPORT, onPro); return@Screen }
        val sections by produceState<List<AthleteReport.Section>?>(null, a, g) { value = withContext(Dispatchers.Default) { AthleteReport.of(a, g, now) } }
        val all = sections
        if (all == null) { Text("Reading your log…", color = EsfColors.TextMuted); return@Screen }
        Text("Without age, height, weight, sore joints or pauses, so that you can hand it to anybody.", color = EsfColors.TextMuted)
        Button(
            onClick = {
                busy = true
                scope.launch {
                    val uri = withContext(Dispatchers.Default) { ReportPdf.write(context, "ESF athlete report · ${a.name}", DateFormat.getDateInstance().format(Date(now)), all) }
                    ShareCard.share(context, uri, "application/pdf", "Athlete report of ${a.name}, from ESF Calisthenics.")
                    busy = false
                }
            },
            enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 52.dp),
        ) { Text(if (busy) "…" else "Share as PDF", fontWeight = FontWeight.Black) }
        all.forEach { s ->
            SectionHeader(s.title)
            s.lines.forEach { l ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(l.text)
                    l.share?.let { x ->
                        Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(EsfColors.OnBackground.copy(alpha = 0.12f))) {
                            Box(Modifier.fillMaxWidth(x).height(6.dp).background(EsfColors.Accent))
                        }
                    }
                }
            }
            Text(s.source, color = EsfColors.TextMuted, fontSize = 12.sp)
        }
        Text(AthleteReport.FOOTER, color = EsfColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp))
    }
}
