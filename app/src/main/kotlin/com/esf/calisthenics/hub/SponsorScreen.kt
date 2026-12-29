package com.esf.calisthenics.hub

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.domain.events.Sponsors
import com.esf.calisthenics.core.model.OwnEvent
import com.esf.calisthenics.core.model.SponsorBook
import kotlinx.coroutines.launch

/** What sponsors gave for [e] and where it went. The organizer writes, everyone in the event reads. No money passes through the app. */
@Composable
internal fun ColumnScope.SponsorAccounts(c: AppContainer, e: OwnEvent) {
    val scope = rememberCoroutineScope()
    Accounts(
        c, e.book ?: SponsorBook(), mine = e.mine, by = e.organizer, report = { Sponsors.report(e) },
        intro = "Does a company or a person help your event? Write down what they gave and what you spent it on. Everyone in the event can read it.",
        after = "A sponsor changes nothing in the ranking. Send the ranking again so that everyone has the new accounts.",
    ) { how ->
        // On the event as it is saved now, not as it was drawn.
        scope.launch { c.growth.update { g -> g.ownEvents.firstOrNull { it.id == e.id }?.let { OwnEvents.save(g, Sponsors.write(it, how)) } ?: g } }
    }
}

/** Open accounts: who gave what, what it was spent on, and what is left. [change] gets what to do with the book as it is saved. */
@Composable
internal fun ColumnScope.Accounts(c: AppContainer, book: SponsorBook, mine: Boolean, by: String, report: () -> String, intro: String, after: String, currencyFixed: Boolean = false, change: ((SponsorBook) -> SponsorBook) -> Unit) {
    val context = LocalContext.current
    var cancelling by remember { mutableStateOf<Int?>(null) }

    if (book.lines.isEmpty()) Text(intro, color = EsfColors.TextMuted)
    else {
        EsfCard(Modifier.fillMaxWidth()) {
            Text("Given: ${Sponsors.amount(Sponsors.given(book), book.currency)}", fontWeight = FontWeight.Bold)
            Text("Spent: ${Sponsors.amount(Sponsors.spent(book), book.currency)}", fontWeight = FontWeight.Bold)
            val left = Sponsors.left(book)
            Text("Left: ${Sponsors.amount(left, book.currency)}", fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 25.sp, color = if (left < 0) EsfColors.Loss else EsfColors.Win)
            if (left < 0) Text("More was spent than the sponsors gave.", color = EsfColors.TextMuted, fontSize = 13.sp)
        }
        for (given in listOf(true, false)) {
            SectionHeader(if (given) "Given by sponsors" else "Spent on")
            if (book.lines.none { it.given == given }) Text("Nothing yet.", color = EsfColors.TextMuted)
            book.lines.forEachIndexed { i, l ->
                if (l.given == given) RankingLine("•", "${l.who}: ${l.what}", (if (l.cents == 0L) "goods" else Sponsors.amount(l.cents, book.currency)) + l.cancelled?.let { " · cancelled: $it" }.orEmpty()) {
                    if (mine && l.cancelled == null) TextButton(onClick = { cancelling = i }) { Text("Cancel", color = EsfColors.Loss) }
                }
            }
        }
        OutlinedButton(onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report())
            context.startActivity(Intent.createChooser(send, "Share the accounts"))
        }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Share the accounts") }
    }
    Text(
        "Written by $by. The app doesn't check it and never moves money. $after",
        color = EsfColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
    )
    if (mine && book.lines.size < Sponsors.MAX_LINES) AddLine(book, currencyFixed, { code -> change { Sponsors.currency(it, code) } }) { given, who, what, cents ->
        val now = c.clock.nowMillis()
        change { Sponsors.add(it, given, who, what, cents, now) }
    }

    cancelling?.let { i ->
        var reason by remember(i) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancelling = null },
            title = { Text("Cancel this line?") },
            text = { OutlinedTextField(reason, { reason = it.take(Sponsors.MAX_REASON) }, label = { Text("Reason, everyone can read it") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { val r = reason; change { Sponsors.cancel(it, i, r) }; cancelling = null }, enabled = reason.isNotBlank()) { Text("Cancel the line", color = EsfColors.Loss) } },
            dismissButton = { TextButton(onClick = { cancelling = null }) { Text("Keep it") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.AddLine(book: SponsorBook, currencyFixed: Boolean, onCurrency: (String) -> Unit, onAdd: (given: Boolean, who: String, what: String, cents: Long) -> Unit) {
    var given by rememberSaveable { mutableStateOf(true) }
    var who by rememberSaveable { mutableStateOf("") }
    var what by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    val cents = if (amount.isBlank()) 0L else Sponsors.cents(amount)
    SectionHeader("Add a line")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(given, { given = true }, label = { Text("A sponsor gave") })
        FilterChip(!given, { given = false }, label = { Text("I spent") })
    }
    OutlinedTextField(who, { who = it.take(Sponsors.MAX_WHO) }, label = { Text(if (given) "Sponsor's name" else "Paid to") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(what, { what = it.take(Sponsors.MAX_WHAT) }, label = { Text("What for") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(
        amount, { amount = it.take(14) }, label = { Text("Amount, empty for goods") }, singleLine = true, isError = cents == null, suffix = { Text(book.currency) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
    )
    if (cents == null) Text("Only numbers, like 1500 or 1500.50.", color = EsfColors.Loss, fontSize = 13.sp)
    if (book.lines.isEmpty() && !currencyFixed) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Sponsors.CURRENCIES.forEach { code -> FilterChip(book.currency == code, { onCurrency(code) }, label = { Text(code) }) }
    }
    Button(
        onClick = { cents?.let { onAdd(given, who, what, it) }; who = ""; what = ""; amount = "" },
        enabled = who.isNotBlank() && what.isNotBlank() && cents != null, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) { Text("Write it down") }
    Text(
        "Only names the sponsor agreed to show, never bank details. A line can't be erased, only cancelled with a reason.",
        color = EsfColors.TextMuted, fontSize = 12.sp,
    )
}
