package com.esf.calisthenics.hub

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.BuildConfig
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader

@Composable
fun FeedbackScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Screen("Help us improve", "What should we change?", onBack) {
        FeedbackContent(
            about = "ESF ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
            onForm = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.FEEDBACK_URL))) } },
            onMail = { subject, text -> mail(context, subject, text) },
            onShare = { text -> context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Send with")) },
        )
    }
}

/** False when the phone has no e-mail app. Only opens it: the athlete reads the message there and sends it. */
private fun mail(context: Context, subject: String, text: String): Boolean = runCatching {
    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${BuildConfig.CONTACT_MAIL}?subject=${Uri.encode(subject)}&body=${Uri.encode(text)}")))
}.isSuccess

private val KINDS = listOf("Something is broken" to "What did you do, and what happened?", "I have an idea" to "What would you add or change?", "Hard to understand" to "Which page, and what was unclear?", "I like this" to "What should never change?")

/** Nothing leaves the phone from here: [onForm] opens the browser, [onMail] and [onShare] another app with the message. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeedbackContent(about: String, onForm: () -> Unit, onMail: (String, String) -> Boolean, onShare: (String) -> Unit) {
    var kind by rememberSaveable { mutableIntStateOf(0) }
    var words by rememberSaveable { mutableStateOf("") }
    var withPhone by rememberSaveable { mutableStateOf(true) }
    var noMail by rememberSaveable { mutableStateOf(false) }
    val (title, question) = KINDS[kind]
    fun message() = "$title\n\n${words.trim()}" + if (withPhone) "\n\n$about" else ""
    Button(onClick = onForm, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Answer a short form", fontWeight = FontWeight.Bold) }
    Text("It opens in your browser.", color = EsfColors.TextMuted, modifier = Modifier.padding(top = 4.dp))
    SectionHeader("Or write to us")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KINDS.forEachIndexed { i, k -> FilterChip(i == kind, { kind = i }, label = { Text(k.first) }) }
    }
    OutlinedTextField(words, { words = it.take(1500) }, label = { Text(question) }, minLines = 5, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    // The whole line is the switch, so a screen reader says what the box is for.
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(min = 48.dp).toggleable(withPhone, role = Role.Checkbox) { withPhone = it }) {
        Checkbox(withPhone, null)
        Text("Add this, it helps us find the fault: $about", color = EsfColors.TextMuted, modifier = Modifier.weight(1f))
    }
    OutlinedButton(onClick = { noMail = !onMail("ESF: $title", message()) }, enabled = words.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp)) { Text("Write the e-mail") }
    OutlinedButton(onClick = { onShare(message()) }, enabled = words.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) { Text("Send it another way") }
    if (noMail) Text("This phone has no e-mail app. Use \"Send it another way\".", color = EsfColors.Loss, modifier = Modifier.padding(top = 8.dp))
    Text("Your message opens in your own app. You can add a screenshot there, and nothing is sent before you press send. We then see the address or number you write from.", color = EsfColors.TextMuted, modifier = Modifier.padding(top = 12.dp))
}
