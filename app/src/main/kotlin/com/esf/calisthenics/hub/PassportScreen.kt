package com.esf.calisthenics.hub

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.avatar.AvatarPalette
import com.esf.calisthenics.core.domain.avatar.PhotoFit
import com.esf.calisthenics.core.domain.avatar.PhotoFrame
import com.esf.calisthenics.core.domain.story.Passport
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.domain.story.WelcomeLines
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun rememberPassport(c: AppContainer, a: Athlete, g: GrowthState): Pair<Passport, ImageBitmap?> {
    val passport = remember(a, g) { Passports.of(a, g) }
    val picture by produceState<ImageBitmap?>(null, a, g) {
        value = withContext(Dispatchers.Default) { PassportCard.render(a, g, passport, c.passportPhoto(a)) }.asImageBitmap()
    }
    return passport to picture
}

private suspend fun AppContainer.passportPhoto(a: Athlete) = a.photo?.takeIf { PhotoFit.shows(it, PhotoFrame.PASSPORT) }?.let { photos.load(it) }

/** The card. [scan] is where the light bar stands, 0 at the top and 1 at the bottom, or null without one. */
@Composable
private fun PassportPicture(passport: Passport, picture: ImageBitmap?, modifier: Modifier = Modifier, scan: () -> Float? = { null }) {
    val light = AvatarPalette.tierColor(passport.tier)
    Box(modifier.aspectRatio(PassportCard.WIDTH.toFloat() / PassportCard.HEIGHT).semantics { contentDescription = passport.spoken }) {
        if (picture != null) Image(
            picture, null,
            Modifier.fillMaxSize().drawWithContent {
                drawContent()
                val y = scan()?.times(size.height) ?: return@drawWithContent
                val tail = size.height * 0.14f
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, light.copy(alpha = 0.55f)), y - tail, y), Offset(0f, (y - tail).coerceAtLeast(0f)), Size(size.width, y - (y - tail).coerceAtLeast(0f)))
                drawRect(Color.White, Offset(0f, y - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
            },
        )
    }
}

/** From the Hub: the passport with its stamps, to look at or to share. */
@Composable
fun PassportScreen(c: AppContainer, onBack: () -> Unit, onPhoto: () -> Unit, onAchievements: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val growth = growthOf(c)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val (passport, picture) = rememberPassport(c, athlete, growth)
    Screen("Athlete passport", passport.number, onBack) {
        PassportPicture(passport, picture, Modifier.widthIn(max = 480.dp).fillMaxWidth().align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                busy = true
                scope.launch {
                    val uri = withContext(Dispatchers.Default) { ShareCard.save(context, PassportCard.render(athlete, growth, passport, c.passportPhoto(athlete)), "esf_passport.png") }
                    ShareCard.share(context, uri, "image/png", "My athlete passport on ESF Calisthenics: ${passport.tier.displayName}, ${passport.title}, Elo ${passport.elo}.")
                    busy = false
                }
            },
            enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        ) { Text(if (busy) "…" else "Share my passport", fontWeight = FontWeight.Bold) }
        OutlinedButton(onClick = onAchievements, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Share one achievement") }
        OutlinedButton(onClick = onPhoto, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(if (athlete.photo == null) "Use my own photo" else "Change my photo") }
        Text(
            "Your number stays the same for life. Skills, verified levels, gates, duels and training days add stamps. Your age, height and weight are never on it.",
            color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** Right after the level test: the athlete gets their passport, with the music and the voice of their level. */
@Composable
fun PassportIssuedScreen(c: AppContainer, onEnter: () -> Unit, onPhoto: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val (passport, picture) = rememberPassport(c, athlete, growthOf(c))
    val still = LocalReducedMotion.current
    val turn = remember { Animatable(if (still) 1f else 0f) }
    var greeted by rememberSaveable { mutableStateOf(false) }
    if (picture != null) LaunchedEffect(Unit) {
        if (!greeted) c.voice.welcome(WelcomeLines.forLevel(athlete.tier).random(), athlete.name, athlete.tier)
        greeted = true
        c.voice.due(System.currentTimeMillis())  // the next opening doesn't need another welcome
        turn.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessVeryLow))
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("WELCOME, ${athlete.name.uppercase()}", color = EsfColors.Accent, fontWeight = FontWeight.Black, fontSize = 14.sp, textAlign = TextAlign.Center)
        Text("Your athlete passport", fontSize = 28.sp, lineHeight = 33.sp, fontWeight = FontWeight.Black, color = EsfColors.OnBackground, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        PassportPicture(
            passport, picture,
            Modifier.widthIn(max = 420.dp).fillMaxWidth().graphicsLayer {
                rotationY = (1 - turn.value) * -80f
                alpha = (turn.value * 2).coerceIn(0f, 1f)
                cameraDistance = 14 * density
            },
        )
        Spacer(Modifier.height(14.dp))
        Button(onClick = { c.voice.stop(); onEnter() }, Modifier.widthIn(max = 420.dp).fillMaxWidth().heightIn(min = 52.dp)) { Text("Enter", fontWeight = FontWeight.Bold) }
        TextButton(onClick = onPhoto) { Text(if (athlete.photo == null) "Use my own photo" else "Change my photo", color = EsfColors.Cyan) }
        Text("You find it again in the Hub, where it fills with stamps.", color = EsfColors.TextMuted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
    }
}

/** When the app opens: the passport is checked, then the way is free. A tap goes straight in. */
@Composable
fun PassportCheck(c: AppContainer, onDone: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val (passport, picture) = rememberPassport(c, athlete, growthOf(c))
    val still = LocalReducedMotion.current
    val enter = remember { Animatable(if (still) 1f else 0f) }
    val scan = remember { Animatable(0f) }
    val leave = remember { Animatable(1f) }
    var confirmed by remember { mutableStateOf(still) }
    if (picture != null) LaunchedEffect(Unit) {
        if (!still) {
            enter.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow))
            scan.animateTo(1f, tween(1_300, easing = FastOutSlowInEasing))
            confirmed = true
        }
        delay(1_800)
        if (!still) leave.animateTo(0f, tween(350))
        onDone()
    }
    BackHandler(onBack = onDone)
    Column(
        Modifier.fillMaxSize().graphicsLayer { alpha = leave.value }.background(Color(0xF20B0A1A))
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Enter", onClick = onDone).safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        PassportPicture(
            passport, picture,
            Modifier.weight(1f, fill = false).widthIn(max = 420.dp).graphicsLayer {
                translationY = (1 - enter.value) * size.height * 0.5f
                alpha = enter.value.coerceIn(0f, 1f)
            },
        ) { scan.value.takeIf { it > 0f && it < 1f } }
        Spacer(Modifier.height(18.dp))
        Text(if (confirmed) "✓ IDENTITY CONFIRMED" else "CHECKING PASSPORT", color = if (confirmed) Color(0xFF7CE38B) else Color(0xFFB9B6D8), fontWeight = FontWeight.Black, fontSize = 15.sp)
        Text(if (confirmed) "Welcome back, ${athlete.name}" else passport.number, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = TextAlign.Center)
        Text("Tap to enter", color = Color(0xFFB9B6D8), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
