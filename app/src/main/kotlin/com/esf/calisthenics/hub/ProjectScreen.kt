package com.esf.calisthenics.hub

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.events.Sponsors
import com.esf.calisthenics.core.domain.growth.AthleteProjects
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AthleteProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The athlete's file for a sponsor: goal, steps, words, costs and open accounts, to send as a PDF or as text. */
@Composable
fun ProjectScreen(c: AppContainer, onBack: () -> Unit) {
    val me = athleteOf(c) ?: return
    val scope = rememberCoroutineScope()
    val p = growthOf(c).project ?: AthleteProject()
    var accounts by rememberSaveable { mutableStateOf(false) }
    // On the file as it is saved now, not as it was drawn.
    fun change(how: (AthleteProject) -> AthleteProject) {
        scope.launch { c.growth.update { g -> g.copy(project = how(g.project ?: AthleteProject())) } }
    }
    BackHandler(enabled = accounts) { accounts = false }
    if (accounts) Screen("Your accounts", "Your athlete file", { accounts = false }) {
        Accounts(
            c, p.book, mine = true, by = me.name, report = { Sponsors.lines(p.book).joinToString("\n") }, currencyFixed = p.costs.isNotEmpty(),
            intro = "Did a sponsor or a partner help you? Write down what they gave and what you spent it on. It is a part of your file.",
            after = "Send your file again so that your sponsors have the new accounts.",
        ) { how -> change { AthleteProjects.accounts(it, how) } }
    } else Screen("Your athlete file", "For a sponsor or a partner", onBack) { File(c, me, p, ::change) { accounts = true } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.File(c: AppContainer, me: Athlete, p: AthleteProject, change: ((AthleteProject) -> AthleteProject) -> Unit, onAccounts: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val now = remember { c.clock.nowMillis() }
    var problem by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    Text("Show a club, a brand or someone you know what you work for, what it costs and what was already given. The app fills in your training by itself. It stays on your phone until you share it.", color = EsfColors.TextMuted)

    SectionHeader("Your goal")
    val goals = remember(me) { AthleteProjects.goals(me) }
    val chosen = AthleteProjects.goal(p)
    var all by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOfNotNull(chosen) + goals.filter { it.id != chosen?.id }).take(if (all) Int.MAX_VALUE else 6).forEach { s ->
            FilterChip(s.id == p.goal, { change { it.copy(goal = if (it.goal == s.id) null else s.id) } }, label = { Text(s.name) })
        }
    }
    if (!all && goals.size > 6) TextButton(onClick = { all = true }) { Text("Show all ${goals.size}") }

    SectionHeader("In your words")
    var about by rememberSaveable { mutableStateOf(p.about) }
    // The saved words arrive a moment after the first picture of the page.
    LaunchedEffect(p.about) { if (about.isEmpty()) about = p.about }
    OutlinedTextField(
        about, { t -> about = t.take(AthleteProjects.MAX_ABOUT); val words = about; change { AthleteProjects.write(it, words) } },
        label = { Text("Why this goal, and what you offer a sponsor") }, minLines = 3, supportingText = { Text("${about.length} of ${AthleteProjects.MAX_ABOUT}. No address, phone number or bank details.") }, modifier = Modifier.fillMaxWidth(),
    )

    SectionHeader("What it costs")
    p.costs.forEach { cost ->
        RankingLine("•", cost.what, Sponsors.amount(cost.cents, p.book.currency)) { TextButton(onClick = { change { AthleteProjects.removeCost(it, cost) } }) { Text("Remove", color = EsfColors.Loss) } }
    }
    if (p.costs.isNotEmpty()) EsfCard(Modifier.fillMaxWidth()) {
        Text("Together: ${Sponsors.amount(AthleteProjects.needed(p), p.book.currency)}", fontWeight = FontWeight.Bold)
        Text("Not covered yet: ${Sponsors.amount(AthleteProjects.missing(p), p.book.currency)}", fontWeight = FontWeight.Bold, color = EsfColors.Gold)
    }
    if (p.costs.size < AthleteProjects.MAX_COSTS) {
        var what by rememberSaveable { mutableStateOf("") }
        var amount by rememberSaveable { mutableStateOf("") }
        val cents = Sponsors.cents(amount)
        OutlinedTextField(what, { what = it.take(Sponsors.MAX_WHAT) }, label = { Text("Rings, travel, a coach") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            amount, { amount = it.take(14) }, label = { Text("Price") }, singleLine = true, isError = amount.isNotBlank() && cents == null, suffix = { Text(p.book.currency) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
        )
        if (p.costs.isEmpty() && p.book.lines.isEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Sponsors.CURRENCIES.forEach { code -> FilterChip(p.book.currency == code, { change { AthleteProjects.currency(it, code) } }, label = { Text(code) }) }
        }
        OutlinedButton(onClick = {
            val w = what
            cents?.let { n -> change { AthleteProjects.addCost(it, w, n) } }
            what = ""; amount = ""
        }, enabled = what.isNotBlank() && (cents ?: 0) > 0, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("Add this cost") }
    }

    SectionHeader("What was given")
    if (p.book.lines.isEmpty()) Text("Nothing yet.", color = EsfColors.TextMuted)
    else Text("Given ${Sponsors.amount(Sponsors.given(p.book), p.book.currency)}, spent ${Sponsors.amount(Sponsors.spent(p.book), p.book.currency)}, left ${Sponsors.amount(Sponsors.left(p.book), p.book.currency)}", fontWeight = FontWeight.Bold)
    OutlinedButton(onClick = onAccounts, modifier = Modifier.fillMaxWidth()) { Text("Open the accounts") }

    SectionHeader("What they will read")
    EsfCard(Modifier.fillMaxWidth()) {
        AthleteProjects.parts(me, p, now).forEach { part ->
            Text(part.title, fontWeight = FontWeight.Bold, color = EsfColors.Accent, modifier = Modifier.padding(top = 6.dp))
            part.lines.forEach { Text(it, fontSize = 14.sp) }
        }
    }

    val young = AthleteProjects.under18(me)
    if (young == true) Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(p.guardianAgreed, role = Role.Checkbox) { yes -> change { it.copy(guardianAgreed = yes) } },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(p.guardianAgreed, null)
        Text("My parent or guardian read this file and agrees that I show it", Modifier.padding(start = 10.dp))
    } else if (young == null) Text("Under 18? Show this file to your parent or guardian first, and let them talk to the sponsor.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))

    val ready = AthleteProjects.mayShare(me, p)
    val day = PassportCard.day(now)
    Button(onClick = {
        scope.launch {
            problem = runCatching {
                val uri = withContext(Dispatchers.IO) { AthleteFilePdf.save(context, me.name.ifBlank { "Athlete" }, AthleteProjects.parts(me, p, now), AthleteProjects.note(me, day)) }
                ShareCard.share(context, uri, "application/pdf", "${me.name.ifBlank { "Athlete" }}, calisthenics: my file")
            }.exceptionOrNull()?.let { "The PDF could not be made. Share it as text instead." }
        }
    }, enabled = ready, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 50.dp)) { Text("Share as a PDF", fontWeight = FontWeight.Bold) }
    OutlinedButton(onClick = {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, AthleteProjects.report(me, p, now, day))
        context.startActivity(Intent.createChooser(send, "Share your file"))
    }, enabled = ready, modifier = Modifier.fillMaxWidth()) { Text("Share as text") }
    problem?.let { Text(it, color = EsfColors.Loss) }
    if (!ready) Text(if (young == true && !p.guardianAgreed) "Ask your parent or guardian first." else "Choose a goal or write a few words first.", color = EsfColors.TextMuted, fontSize = 13.sp)
    Text(
        "This is for people and companies you talk to yourself. Asking the public for donations needs a permission in many countries, Morocco too: ask before you post this file in public. " +
            "The app never collects money, and what you agree with a sponsor is between you and them.",
        color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
    )
    TextButton(onClick = { deleting = true }) { Text("Delete this file", color = EsfColors.Loss) }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete your file?") },
        text = { Text("Your goal, your words, the costs and the accounts are deleted from this phone. Your training stays.") },
        confirmButton = { TextButton(onClick = { deleting = false; about = ""; scope.launch { c.growth.update { it.copy(project = null) } } }) { Text("Delete", color = EsfColors.Loss) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Keep it") } },
    )
}
