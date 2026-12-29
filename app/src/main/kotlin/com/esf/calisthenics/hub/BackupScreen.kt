package com.esf.calisthenics.hub

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.data.Progress
import com.esf.calisthenics.core.data.ProgressBackup
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.growth.LevelRoad
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

/** Your progress in one file you keep, locked with your password. From Settings, and from the welcome page of a new phone. */
@Composable
fun BackupScreen(c: AppContainer, onBack: () -> Unit, onRestored: () -> Unit) {
    val athlete = athleteOf(c)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var good by rememberSaveable { mutableStateOf(true) }
    fun say(text: String, ok: Boolean = true) { message = text; good = ok }
    fun work(block: suspend () -> Unit) { if (!busy) { busy = true; scope.launch { try { block() } finally { busy = false } } } }

    // Never saved with the page: a password is not written anywhere.
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf(false) }
    var found by remember { mutableStateOf<Progress?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) work {
            if (c.backups.saveTo(uri)) { password = ""; again = ""; say("Backup saved and checked. Keep the file and its password somewhere safe, not only on this phone.") }
            else say("The backup could not be written there. Try another folder.", ok = false)
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work {
            chosen = c.backups.take(uri)
            if (chosen) message = null else say("This file can't be read as a backup.", ok = false)
        }
    }
    val noFiles = "This phone has no app to choose files with."

    Screen("Your backup", "Your progress, in your hands", onBack) {
        Text("One file with your athlete, level, Elo, history, skills, events and gems. Only your password opens it. We can't see it, and we can't bring back a forgotten password.", color = EsfColors.TextMuted)
        message?.let {
            Text(it, color = if (good) EsfColors.Accent else EsfColors.Loss, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (athlete != null) {
            SectionHeader("Save a backup")
            Secret(password, "Password (${ProgressBackup.MIN_PASSWORD} characters or more)") { password = it }
            Secret(again, "The same password again") { again = it }
            val short = password.length < ProgressBackup.MIN_PASSWORD
            if (again.isNotEmpty() && !short && again != password) Text("The two passwords are not the same.", color = EsfColors.Loss, fontSize = 13.sp)
            Button(onClick = {
                work {
                    if (c.backups.prepare(password.toCharArray())) try { save.launch("ESF-backup-${LocalDate.now()}.esfb") } catch (_: ActivityNotFoundException) { say(noFiles, ok = false) }
                }
            }, enabled = !busy && !short && again == password, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp)) { Text("Save backup") }
            Text("Your photo, videos and ESF Pro are not in it.", color = EsfColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
        SectionHeader("Open a backup")
        OutlinedButton(onClick = {
            try { pick.launch(arrayOf("*/*")) } catch (_: ActivityNotFoundException) { say(noFiles, ok = false) }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (chosen) "Choose another file" else "Choose the file") }
        if (chosen) {
            Secret(key, "Password of this backup") { key = it }
            Button(onClick = {
                work {
                    when (val r = c.backups.open(key.toCharArray())) {
                        is ProgressBackup.Opened.Ok -> { message = null; found = r.progress }
                        ProgressBackup.Opened.Locked -> say("Wrong password, or the file was changed.", ok = false)
                        ProgressBackup.Opened.NotABackup -> say("This file is not an ESF backup.", ok = false)
                        ProgressBackup.Opened.Newer -> say("This backup comes from a newer version of ESF. Update the app first.", ok = false)
                    }
                }
            }, enabled = !busy && key.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp)) { Text("Open") }
        }
        if (busy) Text("One moment…", color = EsfColors.TextMuted, modifier = Modifier.padding(top = 8.dp))
    }

    found?.let { p ->
        val day = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(p.savedAtMillis))
        AlertDialog(
            onDismissRequest = { found = null },
            title = { Text("Welcome back, ${p.athlete.name}?") },
            text = {
                Text(
                    "Level ${LevelRoad.level(p.athlete)} · Elo ${p.athlete.rating} · ${p.athlete.workouts.size} workouts · saved on $day." +
                        (athlete?.let { "\n\nIt takes the place of ${it.name} (level ${LevelRoad.level(it)}, Elo ${it.rating}) on this phone. This can't be undone." } ?: ""),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    found = null
                    work { c.backups.bringBack(p); key = ""; chosen = false; onRestored() }
                }) { Text(if (athlete == null) "Bring it back" else "Replace", color = if (athlete == null) EsfColors.Accent else EsfColors.Loss) }
            },
            dismissButton = { TextButton(onClick = { found = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Secret(value: String, label: String, onValue: (String) -> Unit) = OutlinedTextField(
    value, { onValue(it.take(128)) }, label = { Text(label) }, singleLine = true,
    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
)
