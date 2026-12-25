package com.esf.calisthenics.hub

import android.content.ClipData
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.KeepScreenOn
import com.esf.calisthenics.core.designsystem.rememberVideoCapture
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.domain.records.RecordFormat
import com.esf.calisthenics.core.domain.records.WorldRecords
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.OfficialAttempt
import com.esf.calisthenics.core.model.Witness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

private val WitnessSaver = listSaver<SnapshotStateList<Witness>, String>(
    save = { list -> list.flatMap { listOf(it.name, it.contact, it.role) } },
    restore = { v -> v.chunked(3).map { Witness(it[0], it[1], it[2]) }.toMutableStateList() },
)
private val LogSaver = listSaver<SnapshotStateList<String>, String>(save = { it.toList() }, restore = { it.toMutableStateList() })

private val EvidenceJson = Json { prettyPrint = true; encodeDefaults = true }

/**
 * Official Record Attempt (Pro): prepares the evidence record bodies ask for: continuous uncut video,
 * a clock visible for the whole attempt, two independent witnesses, a timekeeper, and a time-stamped log.
 * The pack (video + PDF + JSON with the video's SHA-256) can then be attached to a record application.
 * ESF is not affiliated with any record organisation and does not certify records.
 */
@Composable
fun RecordAttemptScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = c.observeAthlete().collectAsState(null).value ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val records = remember { WorldRecords.all }
    // Saved, not only remembered: Android may close the app while the camera app is recording a long attempt.
    var recordIdx by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val record = records[recordIdx]
    var location by rememberSaveable { mutableStateOf("") }
    val witnesses = rememberSaveable(saver = WitnessSaver) { mutableStateListOf(Witness("", ""), Witness("", ""), Witness("", "", "Timekeeper")) }
    val timekeeper = witnesses[2]
    val id = rememberSaveable { "ORA-${c.clock.nowMillis()}" }
    val dir = remember(id) { File(context.filesDir, "evidence/$id") }
    val video = remember(dir) { File(dir, "attempt_uncut.mp4") }
    var hasVideo by rememberSaveable { mutableStateOf(false) }
    var videoProblem by remember { mutableStateOf<String?>(null) }
    var running by rememberSaveable { mutableStateOf(false) }
    var startedAt by rememberSaveable { mutableLongStateOf(0L) }
    var elapsed by rememberSaveable { mutableLongStateOf(0L) }
    var count by rememberSaveable { mutableIntStateOf(0) }
    val log = rememberSaveable(saver = LogSaver) { mutableStateListOf<String>() }
    var bigTimer by rememberSaveable { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var packUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val recordVideo = rememberVideoCapture(seconds = null) { _, problem -> hasVideo = video.length() > 0; videoProblem = problem }
    if (running || bigTimer) KeepScreenOn()
    BackHandler(enabled = bigTimer) { bigTimer = false }
    LaunchedEffect(running) { while (running) { elapsed = c.clock.nowMillis() - startedAt; delay(31) } }
    fun stamp(e: Long) = "%02d:%02d.%d".format(e / 60000, (e / 1000) % 60, (e / 100) % 10)

    if (bigTimer) {
        // Full-screen clock to keep in the frame (put this phone or a second one next to the athlete).
        Box(Modifier.fillMaxSize().background(Color.Black).clickable { bigTimer = false }, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // As wide as the screen allows, whatever text size the phone is set to: it has to be readable in the video.
                val wide = with(androidx.compose.ui.platform.LocalDensity.current) { (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.21f).dp.toSp() }
                Text(stamp(elapsed), maxLines = 1, softWrap = false, fontSize = wide, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, color = Color(0xFFC6FF3D))
                Text("${record.title} · ${athlete.name}", color = Color.White, fontSize = 18.sp)
                Text(if (record.format == RecordFormat.MAX_HOLD_SECONDS) "HOLD" else "$count", color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Black)
                Text("Tap to exit", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.padding(top = 24.dp))
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp)) {
        TextButton(onClick = onBack) { Text("← Back", color = EsfColors.Cyan) }
        Text("OFFICIAL RECORD ATTEMPT", fontSize = 12.sp, color = EsfColors.Accent, fontWeight = FontWeight.Bold)
        Text("Evidence pack", fontSize = 28.sp, lineHeight = 33.sp, fontWeight = FontWeight.Black)
        Text(
            "Collects what record organisations usually ask for. Check the official guidelines for your record before you start. " +
                "ESF prepares the evidence; it doesn't certify records and isn't affiliated with any record organisation.",
            color = EsfColors.TextMuted, fontSize = 13.sp,
        )

        SectionHeader("1 · Record and place")
        Box {
            OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) { Text(record.title) }
            DropdownMenu(menu, { menu = false }) {
                records.forEachIndexed { i, r -> DropdownMenuItem(text = { Text(r.title) }, onClick = { recordIdx = i; menu = false }) }
            }
        }
        Text("Current best: ${record.value.toInt()} by ${record.holder}${record.year?.let { " ($it)" } ?: ""}", color = EsfColors.TextMuted, fontSize = 13.sp)
        OutlinedTextField(location, { location = it }, label = { Text("Venue, city, country") }, modifier = Modifier.fillMaxWidth())

        SectionHeader("2 · Witnesses (2) and timekeeper")
        witnesses.take(2).forEachIndexed { i, w ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(w.name, { witnesses[i] = w.copy(name = it) }, label = { Text("Witness ${i + 1} name") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(w.contact, { witnesses[i] = w.copy(contact = it) }, label = { Text("Email / phone") }, singleLine = true, modifier = Modifier.weight(1f))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(timekeeper.name, { witnesses[2] = timekeeper.copy(name = it) }, label = { Text("Timekeeper name") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(timekeeper.contact, { witnesses[2] = timekeeper.copy(contact = it) }, label = { Text("Email / phone") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Text("Witnesses must be independent adults (not relatives). Their details stay on this phone and only go into the pack you share.", fontSize = 12.sp, color = EsfColors.TextMuted)

        SectionHeader("3 · Uncut video")
        Text("One continuous take, no cuts or pauses, the athlete and a running clock in frame from setup to finish.", fontSize = 13.sp, color = EsfColors.TextMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { recordVideo(video) }) { Text(if (hasVideo) "Re-record video" else "Record video") }
            OutlinedButton(onClick = { bigTimer = true }) { Text("Big timer for the frame") }
        }
        videoProblem?.let { Text(it, color = EsfColors.Loss, fontSize = 13.sp) }
        if (hasVideo) Text("✓ Video saved (${video.length() / 1_048_576} MB)", color = EsfColors.Win, fontWeight = FontWeight.Bold)

        SectionHeader("4 · Timer and log")
        EsfCard(Modifier.fillMaxWidth()) {
            Text(stamp(elapsed), fontSize = 48.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, color = EsfColors.Cyan, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!running) Button(onClick = { startedAt = c.clock.nowMillis() - elapsed; running = true; log += "${stamp(elapsed)} start" }, Modifier.weight(1f)) { Text(if (elapsed == 0L) "Start" else "Resume") }
                else Button(onClick = { running = false; log += "${stamp(elapsed)} stop · $count" }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = EsfColors.Loss)) { Text("Stop") }
                if (record.format != RecordFormat.MAX_HOLD_SECONDS) Button(onClick = { count++; log += "${stamp(elapsed)} rep $count" }, Modifier.weight(1f), enabled = running) { Text("+1 rep") }
                OutlinedButton(onClick = { log += "${stamp(elapsed)} judge: no rep"; }, Modifier.weight(1f), enabled = running) { Text("No rep") }
            }
            log.takeLast(5).forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = EsfColors.TextMuted) }
        }

        SectionHeader("5 · Build the pack")
        val ready = witnesses.take(2).all { it.name.isNotBlank() && it.contact.isNotBlank() } && timekeeper.name.isNotBlank() && location.isNotBlank() && elapsed > 0
        if (!ready) Text("Needs: venue, both witnesses, the timekeeper and a timed attempt.", fontSize = 13.sp, color = EsfColors.Sakura)
        Button(onClick = {
            scope.launch {
                val value = if (record.format == RecordFormat.MAX_HOLD_SECONDS) elapsed / 1000.0 else count.toDouble()
                val attempt = OfficialAttempt(
                    id = id, recordId = record.id, recordName = record.title, athleteName = athlete.name,
                    startedAtMillis = c.clock.nowMillis() - elapsed, durationSeconds = (elapsed / 1000).toInt(),
                    result = value, unit = record.unit.name.lowercase(), location = location,
                    witnesses = witnesses.take(2), timekeeper = timekeeper, log = log.toList(),
                    videoPath = if (hasVideo) video.absolutePath else null,
                    videoSha256 = if (hasVideo) withContext(Dispatchers.IO) { sha256(video) } else null,
                    device = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})",
                    appVersion = com.esf.calisthenics.BuildConfig.VERSION_NAME,
                )
                val files = withContext(Dispatchers.IO) { writePack(dir, attempt) } + listOfNotNull(video.takeIf { hasVideo })
                c.growth.update { g: GrowthState -> g.copy(attempts = (listOf(attempt) + g.attempts).take(20)) }
                packUris = files.map { FileProvider.getUriForFile(context, context.packageName + ".fileprovider", it) }
                result = "Pack ready: ${files.size} files" + (attempt.videoSha256?.let { " · video SHA-256 ${it.take(12)}…" } ?: " (no video)")
            }
        }, enabled = ready, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Create evidence pack") }
        result?.let { Text(it, color = EsfColors.Win, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
        if (packUris.isNotEmpty()) OutlinedButton(onClick = {
            val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(packUris))
                clipData = ClipData.newRawUri("evidence", packUris.first()).apply { packUris.drop(1).forEach { addItem(ClipData.Item(it)) } }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Send evidence pack"))
        }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Share / save the pack") }
        Spacer(Modifier.height(40.dp))
    }
}

private fun sha256(f: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    f.inputStream().use { input -> val buf = ByteArray(1 shl 16); while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
    return md.digest().joinToString("") { "%02x".format(it) }
}

/** evidence.json (machine-readable) + evidence.pdf (one page per section, for printing and signatures). */
private fun writePack(dir: File, a: OfficialAttempt): List<File> {
    dir.mkdirs()
    val json = File(dir, "evidence.json").apply { writeText(EvidenceJson.encodeToString(OfficialAttempt.serializer(), a)) }
    val pdf = PdfDocument()
    val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD }
    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }
    val mono = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; typeface = Typeface.MONOSPACE }
    val lines = buildList {
        add("Athlete: ${a.athleteName}")
        add("Record: ${a.recordName} (${a.recordId})")
        add("Result: ${a.result} ${a.unit}   Duration: ${a.durationSeconds} s")
        add("Date/time (UTC ms): ${a.startedAtMillis}  ${java.util.Date(a.startedAtMillis)}")
        add("Venue: ${a.location}")
        add("")
        a.witnesses.forEachIndexed { i, w -> add("Witness ${i + 1}: ${w.name}  ·  ${w.contact}     Signature: ____________________") }
        add("Timekeeper: ${a.timekeeper.name}  ·  ${a.timekeeper.contact}     Signature: ____________________")
        add("")
        add("Video: ${a.videoPath?.substringAfterLast('/') ?: "none"}")
        add("Video SHA-256: ${a.videoSha256 ?: "-"}")
        add("Device: ${a.device}   App: ESF Calisthenics ${a.appVersion}")
        add("")
        add("Attempt log:")
    }
    var page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
    var y = 60f
    page.canvas.drawText("Official Record Attempt: evidence summary", 40f, y, title); y += 30f
    lines.forEach { page.canvas.drawText(it, 40f, y, body); y += 17f }
    var pageNo = 1
    a.log.forEach { l ->
        if (y > 800f) { pdf.finishPage(page); pageNo++; page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo).create()); y = 50f }
        page.canvas.drawText(l, 50f, y, mono); y += 12f
    }
    y += 16f
    if (y > 790f) { pdf.finishPage(page); pageNo++; page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo).create()); y = 50f }
    page.canvas.drawText("Prepared with ESF Calisthenics. ESF is not affiliated with any record organisation and does not certify records.", 40f, y, mono)
    pdf.finishPage(page)
    val pdfFile = File(dir, "evidence.pdf")
    pdfFile.outputStream().use { pdf.writeTo(it) }
    pdf.close()
    return listOf(json, pdfFile)
}
