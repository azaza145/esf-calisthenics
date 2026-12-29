package com.esf.calisthenics.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.esf.calisthenics.core.avatar3d.Avatar3D
import com.esf.calisthenics.core.avatar3d.Avatar3DView
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.Motion
import com.esf.calisthenics.core.designsystem.PageWidth
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.designsystem.closeKeyboard
import com.esf.calisthenics.core.designsystem.avatar.AvatarEditor
import com.esf.calisthenics.core.designsystem.avatar.AvatarView
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.AvatarPose
import com.esf.calisthenics.core.domain.avatar.LookEngine
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** A believable mid-level body for previews before the athlete has any scores. */
fun previewSpec(prefs: AvatarPrefs, pose: AvatarPose = AvatarPose.STANDING, tier: Tier = Tier.INTERMEDIATE, body: BodyProfile? = null): AvatarSpec =
    AvatarEngine.forAthlete(Athlete("preview", "", prefs = prefs, body = body)).copy(
        shoulders = 1.08f, vTaper = 0.55f, arms = 1.06f, legs = 1.05f, abs = 0.55f, lean = 0.3f,
        tier = tier, verified = true, pose = pose,
    )

/**
 * Shows the 3D athlete where the device supports it, the shaded 2D one elsewhere. The 3D view takes a while to
 * start and is black until then, so the 2D athlete stands in front of it until the first 3D picture is ready.
 */
@Composable
fun AthleteStage(
    spec: AvatarSpec, modifier: Modifier = Modifier, rival: AvatarSpec? = null, force2D: Boolean = false, powerUpKey: Any? = null, closeUp: Boolean = false,
    /** Waits for whatever still moves when this comes into view. */
    atRest: suspend () -> Unit = {},
    /** Called once, when the athlete can be seen. */
    onVisible: () -> Unit = {},
) {
    val context = LocalContext.current
    val use3D = remember { Avatar3D.isSupported(context) } && !force2D
    if (use3D) {
        var prepared by remember { mutableStateOf(false) }
        var visible by remember { mutableStateOf(false) }
        val page = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(Unit) {
            atRest()
            Avatar3D.open(context, page, listOfNotNull(spec, rival))
            prepared = true
        }
        Box(modifier.clip(RoundedCornerShape(24.dp))) {
            if (prepared) Avatar3DView(spec, Modifier.fillMaxSize(), rival = rival, powerUpKey = powerUpKey, closeUp = closeUp, onVisible = { visible = true; onVisible() })
            AnimatedVisibility(!visible, Modifier.fillMaxSize(), exit = androidx.compose.animation.fadeOut()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF0E0E16)), contentAlignment = Alignment.Center) { Athlete2D(spec, rival, like3D = true) }
            }
        }
    } else {
        LaunchedEffect(Unit) { onVisible() }
        Box(modifier, contentAlignment = Alignment.Center) {
            Athlete2D(spec, rival)
        }
    }
}

@Composable
private fun Athlete2D(spec: AvatarSpec, rival: AvatarSpec?, like3D: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AvatarView(spec, size = if (rival == null) 260.dp else 170.dp, like3D = like3D)
        if (rival != null) AvatarView(rival, size = 170.dp, like3D = like3D)
    }
}

/**
 * First launch: the athlete's name first, then three cinematic steps, then the self-report test.
 * 0. Name: "What should we call you?" Nothing else can be reached until a name is entered.
 * 1. Hero: animated logo, the promise, the athlete cycling through the skills it can earn.
 * 2. Create: age, height, weight and look, and the athlete changes live with every choice.
 * 3. Prove: how the app keeps it honest (self-report → live verification → world ladder).
 */
@Composable
fun OnboardingScreen(
    /** What was entered before the app was closed. */
    initialName: String,
    initialPrefs: AvatarPrefs?,
    initialBody: BodyProfile?,
    /** Called on every change, to keep it on the phone. */
    onChange: suspend (AvatarPrefs, String, BodyProfile?) -> Unit,
    onStart: (AvatarPrefs, String, BodyProfile?) -> Unit,
    /** They already have an athlete, in a backup from another phone. */
    onBackup: () -> Unit,
) {
    val pager = rememberPagerState { 4 }
    val backScope = rememberCoroutineScope()
    androidx.activity.compose.BackHandler(enabled = pager.currentPage > 0) { backScope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
    var name by rememberSaveable { mutableStateOf(initialName) }
    val hasName = name.isNotBlank()
    val last = 3
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var prefs by remember { mutableStateOf(initialPrefs ?: LookEngine.newcomer(System.nanoTime().toInt())) }
    var body by remember { mutableStateOf(initialBody) }
    LaunchedEffect(name, prefs, body) { if (hasName) { delay(150); onChange(prefs, name, body) } }
    val closeKeyboard = closeKeyboard()
    // Only the first page has a text box: close the keyboard as soon as the athlete moves on.
    LaunchedEffect(pager.targetPage) { if (pager.targetPage != 0) closeKeyboard() }
    LaunchedEffect(pager.currentPage) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    // The 3D engine and the first athlete are made ready while the name is typed, once the keyboard has come up.
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) { delay(1_000); Avatar3D.openEarly(context, lifecycle, listOf(heroSpec(prefs, HERO_POSES.first()))) }
    // Until the first athlete can be seen, nothing else moves on their page: every new picture takes time from the shaders.
    var seen by remember { mutableStateOf(false) }
    val atRest: suspend () -> Unit = { snapshotFlow { pager.isScrollInProgress }.first { !it } }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF1A1033), Color(0xFF0B0B12), Color(0xFF05050A))),
        ),
    ) {
        ParallaxOrbs(pager, still = !seen && pager.targetPage in 1..2)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = hasName) { page ->
                val offset = (pager.currentPage - page + pager.currentPageOffsetFraction)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        // depth: the page content drifts slower than the swipe and fades at the edges. The drift ends at
                        // zero, or the pages beside the current one would stay a quarter in view behind it.
                        val away = offset.absoluteValue.coerceIn(0f, 1f)
                        translationX = offset * (1f - away) * size.width * 0.25f
                        alpha = 1f - away
                    },
                ) {
                    when (page) {
                        // Left behind, the text box takes no focus: Android 8 gives it back, and the pages would return to it.
                        0 -> NamePage(name, onName = { name = it.take(24) }, Modifier.focusProperties { canFocus = pager.targetPage == 0 }, onDone = {
                            if (hasName) scope.launch { pager.animateScrollToPage(1) }
                        }, onBackup = { closeKeyboard(); onBackup() })
                        1 -> HeroPage(prefs, name.trim(), seen, atRest) { seen = true }
                        2 -> CreatePage(prefs, { prefs = it }, body, { body = it }, atRest) { seen = true }
                        else -> ProvePage(pager.currentPage == last)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Dots(pager)
                Spacer(Modifier.weight(1f))
                if (pager.currentPage == 0) {
                    Button(onClick = { scope.launch { pager.animateScrollToPage(1) } }, enabled = hasName) {
                        Text("Continue", fontWeight = FontWeight.Bold)
                    }
                } else if (pager.currentPage < last) {
                    TextButton(onClick = { scope.launch { pager.animateScrollToPage(last) } }) { Text("Skip", color = EsfColors.TextMuted) }
                    Button(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) {
                        Text(if (pager.currentPage == 1) "Create my athlete" else "Next", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(onClick = { onStart(prefs, name.trim(), body) }, enabled = hasName, modifier = Modifier.heightIn(min = 52.dp)) {
                        Text("Start my test", fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun ParallaxOrbs(pager: PagerState, still: Boolean) {
    val position = remember { Animatable(0f) }
    if (!still && !LocalReducedMotion.current) LaunchedEffect(Unit) {
        while (true) for (end in listOf(1f, 0f)) position.animateTo(end, tween((9000 * (end - position.value).absoluteValue).toInt(), easing = LinearEasing))
    }
    Canvas(Modifier.fillMaxSize()) {
        val drift = position.value
        val page = pager.currentPage + pager.currentPageOffsetFraction
        val orbs = listOf(
            Triple(Offset(0.15f, 0.18f), 0.45f, Color(0xFF7C4DFF)),
            Triple(Offset(0.9f, 0.4f), 0.38f, Color(0xFFC6FF3D)),
            Triple(Offset(0.3f, 0.85f), 0.5f, Color(0xFF29B6F6)),
        )
        orbs.forEachIndexed { i, (o, r, c) ->
            val depth = 0.25f + i * 0.2f
            val center = Offset(
                size.width * (o.x - page * depth * 0.35f) + drift * 40f * (i - 1),
                size.height * o.y + drift * 30f * (1 - i),
            )
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.32f), Color.Transparent), center, size.width * r), size.width * r, center)
        }
    }
}

@Composable
private fun Dots(pager: PagerState) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(pager.pageCount) { i ->
            val w by animateFloatAsState(if (pager.currentPage == i) 22f else 8f, Motion.bouncy(), label = "dot")
            Box(
                Modifier.height(8.dp).width(w.dp).clip(CircleShape)
                    .background(if (pager.currentPage == i) EsfColors.Accent else EsfColors.OnBackground.copy(alpha = 0.3f)),
            )
        }
    }
}

/** The ESF mark drawing itself: a ring sweeps in, the letters rise. */
@Composable
fun AnimatedLogo(modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    var started by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) { started = true }
    val sweep by animateFloatAsState(if (started) 1f else 0f, tween(if (reduced) 0 else 1100), label = "sweep")
    val rise by animateFloatAsState(if (started) 1f else 0f, Motion.bouncy(), label = "rise")
    Box(modifier.size(120.dp).semantics { contentDescription = "ESF Calisthenics" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawArc(
                Brush.sweepGradient(listOf(Color(0xFFC6FF3D), Color(0xFF29B6F6), Color(0xFF7C4DFF), Color(0xFFC6FF3D))),
                -90f, 360f * sweep, false, style = Stroke(size.minDimension * 0.06f, cap = StrokeCap.Round),
            )
        }
        Text(
            "ESF", fontSize = cappedSp(40f, 1f), fontWeight = FontWeight.Black, color = Color.White,
            modifier = Modifier.graphicsLayer { translationY = (1f - rise) * 40f; alpha = rise.coerceIn(0f, 1f) },
        )
    }
}

/** Step 0: the athlete's name, asked before anything else. */
@Composable
private fun NamePage(name: String, onName: (String) -> Unit, field: Modifier, onDone: () -> Unit, onBackup: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    Column(
        // Scrolls, because a small screen has little room left above the keyboard.
        Modifier.widthIn(max = PageWidth).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (!typing && LocalConfiguration.current.screenHeightDp >= 620) {
            AnimatedLogo()
            Spacer(Modifier.height(24.dp))
        }
        Text(
            "What should we call you?", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() },
        )
        Text(
            "Your athlete name shows on your card, the rankings and your challenges. You can change it later.",
            color = EsfColors.TextMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        )
        OutlinedTextField(
            value = name,
            onValueChange = onName,
            label = { Text("Athlete name") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = field.fillMaxWidth().focusRequester(focus),
        )
        Text(
            "Not medical advice. Warm up first, and stop if you feel pain.",
            color = EsfColors.TextMuted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp),
        )
        TextButton(onClick = onBackup, modifier = Modifier.padding(top = 4.dp)) { Text("I have a backup", color = EsfColors.Cyan) }
    }
}

private val HERO_POSES = listOf(AvatarPose.STANDING, AvatarPose.MUSCLE_UP, AvatarPose.FRONT_LEVER, AvatarPose.HUMAN_FLAG, AvatarPose.PLANCHE, AvatarPose.HANDSTAND)

private fun heroSpec(prefs: AvatarPrefs, pose: AvatarPose) = previewSpec(prefs, pose, Tier.LEGEND)

@Composable
private fun HeroPage(prefs: AvatarPrefs, name: String, seen: Boolean, atRest: suspend () -> Unit, onVisible: () -> Unit) {
    val reduced = LocalReducedMotion.current
    var i by remember { mutableIntStateOf(0) }
    // Every pose is an athlete of its own to build, so the first one gets to be seen before the next.
    if (!reduced && seen) LaunchedEffect(Unit) { while (true) { delay(2600); i = (i + 1) % HERO_POSES.size } }
    @Composable
    fun Promise(modifier: Modifier, logo: Boolean) = Column(modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        if (logo) {
            Spacer(Modifier.height(12.dp))
            AnimatedLogo()
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (name.isNotEmpty()) "$name, train like the planet is watching" else "Train like the planet is watching", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() },
        )
        Text(
            "Measured reps, verified levels and a ladder against 24 world records. Your athlete grows with every rep.",
            color = EsfColors.TextMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
        )
    }
    @Composable
    fun Show(modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AthleteStage(heroSpec(prefs, HERO_POSES[i]), Modifier.fillMaxWidth().weight(1f), atRest = atRest, onVisible = onVisible)
        Text(poseName(HERO_POSES[i]), color = EsfColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp))
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        val high = maxHeight
        // On its side, the words stand next to the athlete. A small phone does without the logo.
        if (maxWidth > high) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Promise(Modifier.weight(1f), logo = high > 420.dp)
            Show(Modifier.weight(1f).fillMaxHeight())
        }
        else Column(Modifier.fillMaxSize()) {
            Promise(Modifier.fillMaxWidth().heightIn(max = high * 0.55f), logo = high > 560.dp)
            Spacer(Modifier.height(16.dp))
            Show(Modifier.fillMaxWidth().weight(1f))
        }
    }
}

fun poseName(p: AvatarPose) = when (p) {
    AvatarPose.STANDING -> "Ready"
    AvatarPose.MUSCLE_UP -> "Muscle-up"
    AvatarPose.FRONT_LEVER -> "Front lever"
    AvatarPose.HUMAN_FLAG -> "Human flag"
    AvatarPose.PLANCHE -> "Full planche"
    AvatarPose.HANDSTAND -> "Handstand"
}

@Composable
private fun CreatePage(
    prefs: AvatarPrefs, onChange: (AvatarPrefs) -> Unit, body: BodyProfile?, onBody: (BodyProfile) -> Unit, atRest: suspend () -> Unit, onVisible: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text("Create your athlete", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, modifier = Modifier.padding(vertical = 8.dp).semantics { heading() })
        AvatarEditor(
            previewSpec(prefs), prefs, onChange, body ?: BodyProfile(), onBody,
            shape = { previewSpec(prefs, body = it).shape }, modifier = Modifier.weight(1f),
        ) { spec, stage, closeUp -> AthleteStage(spec, stage, closeUp = closeUp, atRest = atRest, onVisible = onVisible) }
    }
}

@Composable
private fun ProvePage(visible: Boolean) {
    val steps = listOf(
        Triple(Icons.Filled.FitnessCenter, "1 · Self-report", "Seven quick numbers place you on a provisional level."),
        Triple(Icons.Filled.Verified, "2 · Verify it live", "The app counts and times the tests itself. Only verified athletes enter the ranking."),
        Triple(Icons.Filled.Public, "3 · Climb the planet", "Every rep is compared with the official and community world records."),
    )
    Column(Modifier.widthIn(max = PageWidth).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Honest by design", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(20.dp))
        steps.forEachIndexed { i, (icon, title, body) ->
            var shown by remember { mutableStateOf(false) }
            LaunchedEffect(visible) { if (visible) { delay(Motion.STAGGER * 2L * i); shown = true } }
            AnimatedVisibility(shown, enter = fadeIn(tween(Motion.MEDIUM)) + slideInVertically(Motion.bouncy()) { it / 2 }) {
                StepCard(icon, title, body)
            }
        }
    }
}

@Composable
private fun StepCard(icon: ImageVector, title: String, body: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(20.dp)).background(EsfColors.OnBackground.copy(alpha = 0.06f)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(EsfColors.Accent), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.Black)
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold)
            Text(body, style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
        }
    }
}
