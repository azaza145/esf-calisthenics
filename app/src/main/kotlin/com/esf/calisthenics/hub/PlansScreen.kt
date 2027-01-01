package com.esf.calisthenics.hub

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.growth.Entitlements
import com.esf.calisthenics.core.domain.growth.Plan
import com.esf.calisthenics.core.domain.growth.ProFeature
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.model.ProEntitlement
import com.esf.calisthenics.money.Products
import com.esf.calisthenics.money.StoreOffer
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/** What everybody has for good. */
private val ALWAYS_FREE = listOf(
    "Training, the level test and every exercise of the library",
    "Counting reps with the camera, the pocket or taps, and Free Flow",
    "The muscles in 3D with their names, and your week",
    "Elo, duels, tournaments, matches with a judge and your passport",
    "Skills, gates, quests, clubs and the free season track",
)

/** Free, Pro and Ultra side by side: what each has, the price, what happens after the trial, and how to leave. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProScreen(c: AppContainer, first: Plan = Plan.PRO, onBack: () -> Unit) {
    val g = growthOf(c)
    val me = athleteOf(c)
    val offers by c.money.store.offers.collectAsState()
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { c.money.store.connect() }
    val now = c.clock.nowMillis()
    val mine = Entitlements.plan(g, now)
    var seen by rememberSaveable { mutableStateOf(if (mine == Plan.FREE) first else Plan.ULTRA) }

    Screen("Plans", if (mine == Plan.FREE) "You have Free" else "You have ESF ${mine.title}", onBack) {
        g.pro?.takeIf { mine != Plan.FREE }?.let { Active("ESF ${mine.title}", it) }
        g.pass?.takeIf { p -> p.expiresAtMillis.let { it == null || it > now } }?.let { Active("Event Organizer Pass", it) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Plan.entries.forEach { p -> FilterChip(seen == p, { seen = p }, label = { Text(p.title + if (p == mine) " ✓" else "", fontWeight = FontWeight.Bold) }) }
        }
        Text(seen.promise, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
        if (seen == Plan.FREE) ALWAYS_FREE.forEach { Has(it, null) }
        else {
            if (seen == Plan.ULTRA) Has("Everything of Pro", null)
            ProFeature.entries.filter { it.plan == seen }.forEach { Has(it.title, it.detail) }
        }
        Text("No plan changes a score, a judge's point or your Elo.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        if (seen > mine) Offers(c, offers.filter { it.productId == seen.productId }) { msg = it }

        val pass = offers.filter { it.productId == Products.PASS }
        if (seen == Plan.ULTRA && pass.isNotEmpty() && !Entitlements.has(g, ProFeature.ORGANIZER, now)) {
            SectionHeader("Only the organizer tools")
            Text("The Event Organizer Pass has them without the rest of Ultra.", color = EsfColors.TextMuted)
            Offers(c, pass) { msg = it }
        }
        if (c.money.takesCodes) me?.let { EnterCode(c, Passports.number(it.id)) { m -> msg = m } }
        msg?.let { Text(it, color = EsfColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp)) }
        if (offers.isNotEmpty()) TextButton(onClick = { scope.launch { msg = c.money.restore() } }) { Text("Restore purchases", color = EsfColors.Cyan) }
    }
}

@Composable
private fun Active(name: String, p: ProEntitlement) = EsfCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
    Text("★ $name", color = EsfColors.Gold, fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 25.sp)
    val until = p.expiresAtMillis?.let { DateFormat.getDateInstance().format(Date(it)) }
    Text((if (p.trial) "Free trial" else "Active") + when { until == null -> ""; p.source == "code" -> " until $until. If it was paid as a subscription, the next code comes by itself"; else -> " · renews or ends $until" }, color = EsfColors.TextMuted)
}

@Composable
private fun Has(title: String, detail: String?) = Row(Modifier.padding(vertical = 5.dp)) {
    Text("✓", color = EsfColors.Accent, fontWeight = FontWeight.Black, modifier = Modifier.width(24.dp))
    Column { Text(title, fontWeight = FontWeight.Bold); detail?.let { Text(it, color = EsfColors.TextMuted, fontSize = 13.sp) } }
}

@Composable
private fun ColumnScope.Offers(c: AppContainer, all: List<StoreOffer>, say: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    if (all.isEmpty()) return
    var pick by remember(all) { mutableStateOf(all.firstOrNull { it.plan == Products.PLAN_YEARLY } ?: all.first()) }
    if (all.size > 1) SectionHeader("Choose a plan")
    all.forEach { o ->
        val on = o == pick
        Column(
            Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp))
                .border(if (on) 2.dp else 1.dp, if (on) EsfColors.Accent else EsfColors.OnBackground.copy(alpha = 0.15f), RoundedCornerShape(16.dp)).clickable { pick = o }.padding(14.dp),
        ) {
            val each = if (o.plan == Products.PLAN_YEARLY) "a year" else "a month"
            Text(if (o.plan == Products.PLAN_YEARLY) "Yearly" else "Monthly", fontWeight = FontWeight.Bold)
            Text(if (o.trialDays > 0) "${o.trialDays} days free, then ${o.price} $each" else "${o.price} $each", color = EsfColors.TextMuted, fontSize = 13.sp)
        }
    }
    Button(
        onClick = { val act = context.findActivity() ?: return@Button; scope.launch { say(c.money.buy(act, pick)) } },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 54.dp),
    ) { Text(if (pick.trialDays > 0) "Start ${pick.trialDays}-day free trial" else "Subscribe", fontWeight = FontWeight.Bold) }
    Text(
        (if (pick.trialDays > 0) "If you cancel during the trial you won't be charged. " else "") +
            "It renews by itself at the price shown until you cancel, anytime, in Google Play → Subscriptions.",
        fontSize = 12.sp, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 8.dp),
    )
}

/** For a plan that came as a code. It doesn't say where codes are sold: Google Play asks for that. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.EnterCode(c: AppContainer, number: String, say: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by rememberSaveable { mutableStateOf("") }
    fun use(text: String) { scope.launch { say(c.money.redeem(text)); code = "" } }
    SectionHeader("Have a code?")
    Text("It is made for one passport. Yours is $number.", color = EsfColors.TextMuted, fontSize = 13.sp)
    OutlinedTextField(code, { code = it.take(600) }, label = { Text("Unlock code") }, maxLines = 4, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii), modifier = Modifier.fillMaxWidth())
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = { use(code) }, enabled = code.isNotBlank(), modifier = Modifier.heightIn(min = 48.dp)) { Text("Use the code") }
        OutlinedButton(onClick = { use(copiedText(context)) }, Modifier.heightIn(min = 48.dp)) { Text("Paste it") }
    }
}
