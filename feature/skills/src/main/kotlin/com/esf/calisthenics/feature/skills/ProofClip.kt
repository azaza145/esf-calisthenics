package com.esf.calisthenics.feature.skills

import android.content.Context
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
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.rememberVideoCapture
import java.io.File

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
    var error by remember { mutableStateOf<String?>(null) }
    val record = rememberVideoCapture(ProofClips.SECONDS) { file, problem ->
        error = problem
        if (file != null) onProof(ProofClips.PREFIX + file.name)
    }
    val recorded = ProofClips.file(context, proof)
    Column(Modifier.fillMaxWidth()) {
        Text("Proof clip (required)", fontWeight = FontWeight.Bold)
        Text(
            "Record one continuous ${ProofClips.SECONDS} s clip of the skill, whole body in view. It stays on this phone. Ask anyone else in the picture first.",
            style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted,
        )
        if (recorded != null) Text("✓ Clip saved (${recorded.length() / 1024} KB)", color = EsfColors.Accent, fontWeight = FontWeight.Bold)
        error?.let { Text(it, color = EsfColors.Loss) }
        OutlinedButton(onClick = {
            error = null
            record(File(ProofClips.dir(context), "${skillId}_${System.currentTimeMillis()}.mp4"))
        }, modifier = Modifier.fillMaxWidth()) { Text(if (recorded != null) "Record again" else "Record ${ProofClips.SECONDS} s proof clip") }
    }
}
