package com.esf.calisthenics.feature.skills

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.FileProvider
import com.esf.calisthenics.core.designsystem.EsfColors
import java.io.File

/** The phone's own camera app, limited to [seconds], writing straight into the app's private folder. */
private class CaptureClip(private val seconds: Int) : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(context: Context, input: Uri) = Intent(MediaStore.ACTION_VIDEO_CAPTURE)
        .putExtra(MediaStore.EXTRA_OUTPUT, input)
        .putExtra(MediaStore.EXTRA_DURATION_LIMIT, seconds)
        .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)

    override fun parseResult(resultCode: Int, intent: Intent?) = resultCode == android.app.Activity.RESULT_OK
}

object ProofClips {
    const val SECONDS = 15
    const val PREFIX = "clip:"
    fun dir(context: Context) = File(context.filesDir, "proof_clips").apply { mkdirs() }
    fun file(context: Context, proof: String): File? =
        proof.takeIf { it.startsWith(PREFIX) }?.let { File(dir(context), it.removePrefix(PREFIX)) }?.takeIf { it.length() > 0 }
}

/**
 * Proof clip for Iconic, Rare and Ultra Rare skills: a 10–15 s continuous clip recorded now.
 * It stays in the app's private storage on this phone; nothing is uploaded.
 */
@Composable
fun ProofClipButton(skillId: String, proof: String, onProof: (String) -> Unit) {
    val context = LocalContext.current
    var pendingName by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(CaptureClip(ProofClips.SECONDS)) { ok ->
        val name = pendingName
        val f = name?.let { File(ProofClips.dir(context), it) }
        if (ok && f != null && f.length() > 0) onProof(ProofClips.PREFIX + name) else { f?.delete(); error = "No clip saved. Try again." }
    }
    val recorded = ProofClips.file(context, proof)
    Column(Modifier.fillMaxWidth()) {
        Text("Proof clip (required)", fontWeight = FontWeight.Bold)
        Text(
            "Record one continuous ${ProofClips.SECONDS} s clip of the skill, whole body in view. It stays on this phone.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
        )
        if (recorded != null) Text("✓ Clip saved (${recorded.length() / 1024} KB)", color = EsfColors.Accent, fontWeight = FontWeight.Bold)
        error?.let { Text(it, color = EsfColors.Loss) }
        OutlinedButton(onClick = {
            error = null
            val name = "${skillId}_${System.currentTimeMillis()}.mp4"
            pendingName = name
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(ProofClips.dir(context), name))
            try { launcher.launch(uri) } catch (e: ActivityNotFoundException) { error = "No camera app on this phone." }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (recorded != null) "Record again" else "Record ${ProofClips.SECONDS} s proof clip") }
    }
}
