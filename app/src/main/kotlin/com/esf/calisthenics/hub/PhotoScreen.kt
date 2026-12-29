@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.esf.calisthenics.hub

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.avatar.PhotoFit
import com.esf.calisthenics.core.domain.avatar.PhotoFrame
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AthletePhoto
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The part of the photo that belongs in [frame], over the given place. */
internal fun DrawScope.drawPhoto(bitmap: Bitmap, photo: AthletePhoto, frame: PhotoFrame, at: Offset = Offset.Zero, size: Size = this.size) {
    val c = PhotoFit.crop(photo, frame)
    drawImage(
        bitmap.asImageBitmap(),
        srcOffset = IntOffset(c.left.roundToInt(), c.top.roundToInt()),
        srcSize = IntSize(c.width.roundToInt().coerceAtLeast(1), (c.width / frame.aspect).roundToInt().coerceAtLeast(1)),
        dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        filterQuality = FilterQuality.High,
    )
}

/** The athlete's photo when it shows in [frame], or null: then the drawn portrait stands there. */
@Composable
internal fun rememberPhoto(c: AppContainer, athlete: Athlete, frame: PhotoFrame): Bitmap? {
    val photo = athlete.photo?.takeIf { PhotoFit.shows(it, frame) }
    val bitmap by produceState<Bitmap?>(null, photo?.id) { value = photo?.let { c.photos.load(it) } }
    return bitmap.takeIf { photo != null }
}

/** For [com.esf.calisthenics.core.designsystem.avatar.ProfilePicture]: the photo, or null for the drawn portrait. */
@Composable
internal fun profilePhoto(c: AppContainer, athlete: Athlete): (@Composable (Modifier) -> Unit)? {
    val bitmap = rememberPhoto(c, athlete, PhotoFrame.PROFILE) ?: return null
    val photo = athlete.photo ?: return null
    return { m -> Canvas(m.semantics { contentDescription = "Photo of ${athlete.name}" }) { drawPhoto(bitmap, photo, PhotoFrame.PROFILE) } }
}

/** Choose a photo, and see and move how it sits in the passport and in the profile. */
@Composable
fun PhotoScreen(c: AppContainer, onBack: () -> Unit, onAthlete: () -> Unit = {}) {
    val athlete = athleteOf(c) ?: return
    val scope = rememberCoroutineScope()
    var frame by rememberSaveable { mutableStateOf(PhotoFrame.PASSPORT) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    // Under the fingers, ahead of the file.
    var photo by remember(athlete.photo?.id) { mutableStateOf(athlete.photo) }
    val bitmap by produceState<Bitmap?>(null, photo?.id) { value = photo?.let { c.photos.load(it) } }

    suspend fun save(p: AthletePhoto?) = c.athleteRepo.current()?.let { if (it.photo != p) c.athleteRepo.save(it.copy(photo = p)) }
    LaunchedEffect(photo) {
        if (photo == athlete.photo) return@LaunchedEffect
        delay(250)
        save(photo)
    }
    // Leaving right after the last move keeps it too.
    val last by rememberUpdatedState(photo)
    val kept by rememberUpdatedState(athlete.photo)
    DisposableEffect(Unit) { onDispose { if (last != kept && last?.id == kept?.id) MainScope().launch { save(last) } } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val chosen = c.photos.import(uri, System.currentTimeMillis())
            if (chosen == null) message = "This picture can't be opened. Try another one."
            else {
                save(chosen)
                c.photos.keepOnly(chosen.id)
                message = when {
                    chosen.face == null -> "No face found, so the photo is centred. Move it until it fits."
                    !PhotoFit.sharp(chosen) -> "Placed on your face, but it is far away and looks blurry. A closer photo is sharper."
                    else -> "Placed on your face. Move it if you like."
                }
            }
            busy = false
        }
    }

    Screen("Your picture", "Passport and profile", onBack) {
        val p = photo
        val b = bitmap
        if (p == null) {
            Text("Your drawn portrait is on your passport and your profile now. You can put a photo of yourself there instead.", color = EsfColors.TextMuted)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(frame == PhotoFrame.PASSPORT, { frame = PhotoFrame.PASSPORT }, label = { Text("Passport") })
                FilterChip(frame == PhotoFrame.PROFILE, { frame = PhotoFrame.PROFILE }, label = { Text("Profile") })
            }
            if (b != null) PhotoEditor(b, p, frame, Modifier.widthIn(max = 320.dp).fillMaxWidth().align(Alignment.CenterHorizontally)) { dx, dy, zoom ->
                photo = photo?.let { PhotoFit.moved(it, frame, dx, dy, zoom) }
            }
            Text("Drag to move it, spread two fingers to come closer.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { photo = PhotoFit.moved(p, frame, 0f, 0f, 1 / 1.15f) }) { Text("−", Modifier.semantics { contentDescription = "Further away" }) }
                OutlinedButton(onClick = { photo = PhotoFit.moved(p, frame, 0f, 0f, 1.15f) }) { Text("+", Modifier.semantics { contentDescription = "Closer" }) }
                TextButton(onClick = { photo = PhotoFit.with(p, frame, null) }) { Text("Place it for me", color = EsfColors.Cyan) }
            }
            Toggle("Photo on my passport", p.onPassport) { photo = p.copy(onPassport = it) }
            Toggle("Photo on my profile", p.onProfile) { photo = p.copy(onProfile = it) }
        }
        message?.let { Text(it, color = EsfColors.Accent, modifier = Modifier.padding(vertical = 6.dp)) }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { message = null; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        ) { Text(if (busy) "Placing…" else if (p == null) "Choose a photo" else "Choose another photo", fontWeight = FontWeight.Bold) }
        if (p != null) TextButton(
            onClick = { message = null; photo = null; scope.launch { save(null); c.photos.keepOnly(null) } }, Modifier.fillMaxWidth(),
        ) { Text("Remove the photo, use my drawn portrait", color = EsfColors.Loss) }
        Text(
            "The photo stays on this phone, without its place and date. The app can only see the photo you choose. If it is on your passport, people you share the passport with see it.",
            color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
        )
        if (p != null && b != null && p.face != null) PhotoAthlete(athlete, p, b, onSave = { look -> c.athleteRepo.current()?.let { c.athleteRepo.save(it.copy(prefs = look)) } }, onSee = onAthlete)
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(on, null)
    }
}

@Composable
private fun PhotoEditor(bitmap: Bitmap, photo: AthletePhoto, frame: PhotoFrame, modifier: Modifier, onMove: (Float, Float, Float) -> Unit) {
    val move by rememberUpdatedState(onMove)
    val shape = RoundedCornerShape(if (frame == PhotoFrame.PASSPORT) 4.dp else 16.dp)
    Box(modifier.padding(top = 8.dp).aspectRatio(frame.aspect).clip(shape).background(Color.Black).border(2.dp, EsfColors.Accent, shape)) {
        Canvas(
            Modifier.fillMaxSize().semantics { contentDescription = "Your photo as it sits in the ${if (frame == PhotoFrame.PASSPORT) "passport" else "profile"}" }
                .pointerInput(frame) { detectTransformGestures { _, pan, zoom, _ -> move(pan.x / size.width, pan.y / size.width, zoom) } },
        ) {
            drawPhoto(bitmap, photo, frame)
            // Where the head belongs in a passport picture.
            if (frame == PhotoFrame.PASSPORT) {
                val h = size.height * frame.head
                val top = size.height * frame.eyes - h / 2
                drawOval(Color.White.copy(alpha = 0.6f), Offset(size.width / 2 - h * 0.36f, top), Size(h * 0.72f, h), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 14f))))
            }
        }
    }
}
