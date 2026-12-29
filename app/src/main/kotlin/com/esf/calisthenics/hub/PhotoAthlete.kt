package com.esf.calisthenics.hub

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.avatar.AvatarPalette
import com.esf.calisthenics.core.designsystem.avatar.Chips
import com.esf.calisthenics.core.designsystem.avatar.Swatches
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.LookEngine
import com.esf.calisthenics.core.domain.avatar.PhotoColors
import com.esf.calisthenics.core.domain.avatar.PhotoFrame
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AthleteLook
import com.esf.calisthenics.core.model.AthletePhoto
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.Beard
import com.esf.calisthenics.core.model.HairCut
import com.esf.calisthenics.feature.home.AthleteStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The 3D athlete in the colours of the athlete's photo. Nothing is read before they say so; what is read is a first guess of two colours,
 * shown next to the photo and changed by hand. The face of the 3D athlete isn't made from the photo, and the page says that.
 */
@Composable
internal fun PhotoAthlete(athlete: Athlete, photo: AthletePhoto, bitmap: Bitmap, onSave: suspend (AvatarPrefs) -> Unit, onSee: () -> Unit) {
    val scope = rememberCoroutineScope()
    val spec = remember(athlete) { AvatarEngine.forAthlete(athlete) }
    val female = LookEngine.isFemale(spec.prefs, spec.seed)
    var draft by remember(photo.id) { mutableStateOf<AthleteLook?>(null) }
    var said by remember(photo.id) { mutableStateOf<String?>(null) }
    var before by remember(photo.id) { mutableStateOf<AvatarPrefs?>(null) }
    var busy by remember { mutableStateOf(false) }
    EsfCard(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Text("Your 3D athlete from this photo", fontWeight = FontWeight.Black, fontSize = 18.sp, lineHeight = 23.sp)
        val now = draft
        if (now == null) {
            Text(
                "With your OK, the app reads two colours from this photo: skin and hair. You check them, then your athlete wears them in every exercise. " +
                    "It doesn't copy or measure your face, it works without internet, and only your choices are kept. Use a photo of yourself.",
                color = EsfColors.TextMuted, modifier = Modifier.padding(top = 6.dp),
            )
            said?.let { Text(it, color = EsfColors.Accent, modifier = Modifier.padding(top = 8.dp)) }
            Button(
                onClick = {
                    busy = true
                    scope.launch {
                        val found = withContext(Dispatchers.Default) { PhotoColors.read(photo) { x, y -> bitmap.getPixel(x.coerceIn(0, bitmap.width - 1), y.coerceIn(0, bitmap.height - 1)) and 0xFFFFFF } }
                        said = when {
                            found?.skin != null && found.hair != null -> "A first guess: light changes colours. Correct what is wrong."
                            found?.skin != null -> "The hair can't be seen well enough. Choose its colour."
                            found?.hair != null -> "The skin can't be seen well enough. Choose its tone."
                            else -> "The colours can't be read from this photo. Choose them yourself, or try a photo in daylight."
                        }
                        draft = spec.look.let { it.copy(skin = found?.skin ?: it.skin, hairColor = found?.hair ?: it.hairColor) }
                        busy = false
                    }
                },
                enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 50.dp),
            ) { Text(if (busy) "Reading…" else "OK, read the colours", fontWeight = FontWeight.Bold) }
            before?.let { old ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSee, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("See my athlete") }
                    TextButton(onClick = { before = null; said = "Your athlete looks as before."; scope.launch { onSave(old) } }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Undo") }
                }
            }
        } else {
            val shown = remember(now) { spec.copy(prefs = PhotoColors.wear(spec.prefs, now, female, now.skin, now.hairColor, now.hair, now.beard)) }
            val shape = RoundedCornerShape(12.dp)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(Modifier.weight(1f).aspectRatio(PhotoFrame.PROFILE.aspect).clip(shape).semantics { contentDescription = "Your photo" }) { drawPhoto(bitmap, photo, PhotoFrame.PROFILE) }
                AthleteStage(shown, Modifier.weight(1f).aspectRatio(PhotoFrame.PROFILE.aspect).clip(shape), closeUp = true)
            }
            said?.let { Text(it, color = EsfColors.Accent, modifier = Modifier.padding(top = 8.dp)) }
            Choice("Skin tone") { Swatches(LookEngine.skins.map { AvatarPalette.rgb(it.rgb) }, now.skin, { "Skin tone ${it + 1}" }) { draft = now.copy(skin = it) } }
            Choice("Hair colour") { Swatches(LookEngine.hairColors.map(AvatarPalette::rgb), now.hairColor, { LookEngine.hairColorNames[it] }) { draft = now.copy(hairColor = it) } }
            Choice("Haircut") { Chips(HairCut.entries, now.hair, { it.displayName }) { draft = now.copy(hair = it) } }
            if (!female) Choice("Beard") { Chips(Beard.entries, now.beard, { it.displayName }) { draft = now.copy(beard = it) } }
            Button(
                onClick = {
                    before = spec.prefs
                    said = "Done. Your athlete wears it everywhere in the app."
                    draft = null
                    scope.launch { onSave(shown.prefs) }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 52.dp),
            ) { Text("This is me", fontWeight = FontWeight.Bold) }
            TextButton(onClick = { draft = null; said = null }, modifier = Modifier.fillMaxWidth()) { Text("Keep my athlete as it is") }
        }
    }
}

@Composable
private fun Choice(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
        content()
    }
}
