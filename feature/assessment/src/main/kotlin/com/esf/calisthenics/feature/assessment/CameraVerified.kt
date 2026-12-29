package com.esf.calisthenics.feature.assessment

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.challenge.LiveResult
import com.esf.calisthenics.core.designsystem.challenge.MoveOverlay
import com.esf.calisthenics.core.designsystem.challenge.PainStopButton
import com.esf.calisthenics.core.designsystem.challenge.noteOnPicture
import com.esf.calisthenics.core.designsystem.challenge.rememberCountSound
import com.esf.calisthenics.core.designsystem.challenge.sensorNow
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.challenge.BodyPart
import com.esf.calisthenics.core.domain.challenge.CountTrust
import com.esf.calisthenics.core.domain.challenge.FramingResult
import com.esf.calisthenics.core.domain.challenge.Landmark
import com.esf.calisthenics.core.domain.challenge.LiveTrace
import com.esf.calisthenics.core.domain.challenge.PocketCue
import com.esf.calisthenics.core.domain.challenge.PoseExercise
import com.esf.calisthenics.core.domain.challenge.PoseHoldTimer
import com.esf.calisthenics.core.domain.challenge.PoseMath
import com.esf.calisthenics.core.domain.challenge.PoseRepCounter
import com.esf.calisthenics.core.domain.challenge.PoseRhythmCounter
import com.esf.calisthenics.core.domain.challenge.PoseSmoother
import com.esf.calisthenics.core.domain.challenge.RepJudge
import com.esf.calisthenics.core.domain.challenge.SensorMode
import com.esf.calisthenics.core.model.AssessmentTest
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import java.util.concurrent.Executors

/** Without a rep for so long, a set counted by its rhythm is over. */
private const val IDLE_END_MS = 10_000L

/** On-device pose model shipped in the APK (Google MediaPipe, Apache-2.0). */
object PoseModel {
    const val ASSET = "pose/pose_landmarker_lite.task"
    fun installed(context: Context): Boolean = runCatching { context.assets.openFd(ASSET).close(); true }.getOrDefault(false)
}

fun poseExerciseFor(test: AssessmentTest): PoseExercise = when (test) {
    AssessmentTest.PUSH_UPS -> PoseExercise.PUSH_UP
    AssessmentTest.PULL_UPS -> PoseExercise.PULL_UP
    AssessmentTest.DIPS -> PoseExercise.DIP
    AssessmentTest.PISTOL_SQUATS, AssessmentTest.BURPEES_3MIN -> PoseExercise.SQUAT
    AssessmentTest.L_SIT -> PoseExercise.L_SIT
    AssessmentTest.HOLLOW_HOLD -> PoseExercise.HOLLOW
}

/**
 * Runs MediaPipe Pose Landmarker (LIVE_STREAM) on CameraX frames and hands smoothed landmarks to [onPose].
 * Everything runs on the phone; frames are never stored or sent anywhere.
 */
@Composable
private fun PoseCamera(modifier: Modifier, /** The pose, when, and the width of the picture divided by its height. */ onPose: (List<Landmark>?, Long, Float) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val cb by rememberUpdatedState(onPose)
    val err by rememberUpdatedState(onError)
    val smoother = remember { PoseSmoother() }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val landmarker = remember {
        runCatching {
            PoseLandmarker.createFromOptions(
                context,
                PoseLandmarker.PoseLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath(PoseModel.ASSET).build())
                    .setRunningMode(RunningMode.LIVE_STREAM)
                    .setNumPoses(1)
                    .setMinPoseDetectionConfidence(0.5f).setMinPosePresenceConfidence(0.5f).setMinTrackingConfidence(0.5f)
                    .setResultListener { result, picture ->
                        val shape = picture.width.toFloat() / picture.height
                        val t = sensorNow()
                        val pose = result.landmarks().firstOrNull()?.map { Landmark(it.x().toDouble(), it.y().toDouble(), it.visibility().orElse(0f).toDouble()) }
                        val smooth = pose?.let { smoother.smooth(it, t) }
                        ContextCompat.getMainExecutor(context).execute { cb(smooth, t, shape) }
                    }
                    .setErrorListener { e -> ContextCompat.getMainExecutor(context).execute { err(e.message ?: "Pose model error") } }
                    .build(),
            )
        }.onFailure { err("Pose model failed to load: ${it.message}") }.getOrNull()
    }
    DisposableEffect(Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var frames: ImageAnalysis? = null
        var gone = false
        future.addListener({
            // The camera can answer after the athlete has already left this screen.
            if (!gone) runCatching {
                val p = future.get(); provider = p
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                frames = analysis
                analysis.setAnalyzer(executor) { proxy ->
                    val lm = landmarker
                    if (lm == null) { proxy.close(); return@setAnalyzer }
                    val bmp = proxy.toBitmap()
                    val rot = proxy.imageInfo.rotationDegrees
                    // The phone can be turned while the camera runs: the next pictures then come upright again.
                    val turned = previewView.display?.rotation
                    if (turned != null && turned != analysis.targetRotation) ContextCompat.getMainExecutor(context).execute {
                        analysis.targetRotation = turned
                        preview.targetRotation = turned
                    }
                    val ts = proxy.imageInfo.timestamp / 1_000_000
                    proxy.close()
                    val upright = if (rot == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
                    runCatching { lm.detectAsync(BitmapImageBuilder(upright).build(), ts) }
                }
                val selector = if (p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                p.unbindAll()
                p.bindToLifecycle(owner, selector, preview, analysis)
            }.onFailure { err("Camera unavailable: ${it.message}") }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            gone = true
            frames?.clearAnalyzer()
            provider?.unbindAll()
            // The model is closed after the frame it is working on: closing it from here, in the middle of a
            // frame, ends the whole app in native code, without a Java error.
            executor.execute { runCatching { landmarker?.close() } }
            executor.shutdown()
        }
    }
    AndroidView({ previewView }, modifier)
}

/**
 * The first sentence is true because of [PoseCamera]: each picture goes to the model on the phone and is then dropped.
 * The second one is from Google's terms for MediaPipe, which ask apps to tell people about it (see docs/PRIVACY_POLICY.md).
 */
@Composable
fun CameraPrivacyNote(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text("🔒 The video stays on this phone. It is only used to count, and is never saved or sent.", style = MaterialTheme.typography.bodyMedium)
        Text("Google's camera library sends Google numbers about its own speed and use, never pictures.", style = MaterialTheme.typography.bodySmall, color = EsfColors.TextMuted)
    }
}

/**
 * The camera with the body drawn on it, for pages that count in their own way. [onPose] gets the smoothed body, the time
 * and the width of the picture divided by its height. A [replay] (debug) stands in for the camera.
 */
@Composable
fun PoseFeed(replay: ((Long) -> List<Landmark>?)?, onPose: (List<Landmark>?, Long, Float) -> Unit, onError: (String) -> Unit, /** Angles and trail, and the parts to show in red. */ view: LiveTrace.View? = null, faulty: Set<BodyPart> = emptySet()) {
    var pose by remember { mutableStateOf<List<Landmark>?>(null) }
    val give by rememberUpdatedState(onPose)
    if (replay != null) {
        val smoother = remember { PoseSmoother() }
        LaunchedEffect(Unit) {
            val start = sensorNow()
            while (true) {
                val now = sensorNow()
                val raw = replay(now - start) ?: break
                pose = smoother.smooth(raw, now)
                give(pose, now, 1f)
                kotlinx.coroutines.delay(com.esf.calisthenics.core.domain.challenge.PoseReplay.FRAME_MS)
            }
        }
    } else PoseCamera(Modifier.fillMaxSize(), onPose = { lm, t, shape -> pose = lm; give(lm, t, shape) }, onError = onError)
    MoveOverlay(pose, PoseMath.framing(pose).ok, view, faulty)
}

/** Asks for the camera with the reason and the privacy note, then shows [content]. */
@Composable
fun CameraAccess(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (granted) return content()
    Text("The camera counts for you.", fontWeight = FontWeight.Bold)
    CameraPrivacyNote()
    Spacer(Modifier.height(8.dp))
    Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.fillMaxWidth()) { Text("Allow camera") }
}

/**
 * Camera verified mode: framing check, then a countdown, then on-device pose rules count the reps
 * (or run the hold clock). Feedback comes at the end of each rep. [PoseExercise.ANY] has no rules: it is counted by its rhythm,
 * where [perCycle] reps make one movement that comes back.
 */
@Composable
fun CameraVerifiedPanel(key: String, exercise: PoseExercise, cap: Int?, countdownSeconds: Int?, onDone: (LiveResult) -> Unit, onCancel: () -> Unit, perCycle: Int = 1, /** Also looks at the form of this exercise. */ watch: com.esf.calisthenics.core.model.Exercise? = null) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val replay = com.esf.calisthenics.core.designsystem.challenge.SensorSimulator.replay
        ?.takeIf { com.esf.calisthenics.core.domain.challenge.PoseReplay.supports(exercise, it) }
    if (!granted && replay == null) {
        Text("The camera counts for you.", fontWeight = FontWeight.Bold)
        CameraPrivacyNote()
        Spacer(Modifier.height(8.dp))
        Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.fillMaxWidth()) { Text("Allow camera") }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Use another mode") }
        return
    }
    val isHold = exercise in setOf(PoseExercise.L_SIT, PoseExercise.HOLLOW, PoseExercise.PLANK, PoseExercise.HORIZONTAL_HOLD)
    var pose by remember { mutableStateOf<List<Landmark>?>(null) }
    // Upright until the camera says otherwise: a phone or a tablet on its side gives a wide picture.
    var shape by remember { mutableStateOf(3f / 4f) }
    var framing by remember { mutableStateOf(FramingResult(false, "Looking for you…")) }
    var framedSince by remember { mutableStateOf<Long?>(null) }
    var countdownAt by remember(key) { mutableStateOf<Long?>(null) }
    var running by remember(key) { mutableStateOf(false) }
    var startedAt by remember(key) { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var finished by remember(key) { mutableStateOf(false) }
    val counter = remember(key) { PoseRepCounter(exercise) }
    val watcher = remember(key) { watch?.let { com.esf.calisthenics.core.domain.challenge.SetWatch.of(it) } }
    val timer = remember(key) { PoseHoldTimer(exercise) }
    val trace = remember(key) { LiveTrace() }
    var view by remember(key) { mutableStateOf<LiveTrace.View?>(null) }
    val rhythm = remember(key) { if (exercise == PoseExercise.ANY) PoseRhythmCounter(perCycle) else null }
    var felt by remember(key) { mutableIntStateOf(0) }
    val reps = if (rhythm != null) felt else counter.reps

    fun finish(pain: Boolean = false, capHit: Boolean = false) {
        if (finished) return
        finished = true
        rhythm?.let { it.take(it.whole()()) }
        val v = if (isHold) (timer.heldMs / 1000).toDouble() else (rhythm?.reps ?: counter.reps).toDouble()
        onDone(LiveResult(v, SensorMode.CAMERA, pain, capHit, counter.stopped || timer.stopped, (rhythm?.events ?: counter.events).toList(), simulated = replay != null, trust = rhythm?.trust ?: CountTrust.JUDGED, form = watcher?.seen(v.toInt())))
    }

    fun handle(lm: List<Landmark>?, t: Long, widthToHeight: Double = 1.0) {
        pose = lm
        view = trace.feed(lm, t, widthToHeight)
        framing = PoseMath.framing(lm)
        if (framing.ok) { if (framedSince == null) framedSince = t } else if (!running) framedSince = null
        if (running && lm != null) PoseMath.inProportion(lm, widthToHeight).let { watcher?.feed(it, t); if (isHold) timer.feed(it, t) else if (rhythm != null) rhythm.feed(it, t) else counter.feed(it, t) }
        tick++
    }

    // From 3 m away the screen can hardly be read: every rep is heard.
    val sound = rememberCountSound()
    LaunchedEffect(running) { if (running) sound(PocketCue.READY) }
    LaunchedEffect(counter.events.size) { counter.events.lastOrNull()?.let { sound(if (it.counted) PocketCue.REP else PocketCue.NO_REP) } }

    // The whole set is counted again every second, away from the thread that draws the page.
    if (rhythm != null) LaunchedEffect(running) {
        while (running && !finished) {
            rhythm.work(sensorNow())?.let { work ->
                rhythm.take(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { work() })
                if (rhythm.reps > felt) sound(PocketCue.REP)
                felt = rhythm.reps
            }
            val last = rhythm.events.lastOrNull()?.atMs
            if (last != null && sensorNow() - last > IDLE_END_MS) finish()
            kotlinx.coroutines.delay(200)
        }
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Never higher than most of the screen, or the count and Stop are out of sight on a wide one.
        Box(Modifier.heightIn(max = shareOfHeight(0.62f, 200.dp, 900.dp)).aspectRatio(shape).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
            if (replay != null) {
                // Debug replay: synthetic landmarks through the same smoother, framing check and rules.
                val smoother = remember(key) { com.esf.calisthenics.core.domain.challenge.PoseSmoother() }
                LaunchedEffect(key, replay) {
                    while (!finished) {
                        val now = sensorNow()
                        val rt = if (running) now - startedAt else 0L
                        val raw = com.esf.calisthenics.core.domain.challenge.PoseReplay.frame(replay, rt)
                        if (raw == null) { finish(); break }
                        handle(smoother.smooth(raw, now), now)
                        kotlinx.coroutines.delay(com.esf.calisthenics.core.domain.challenge.PoseReplay.FRAME_MS)
                    }
                }
                Text(
                    "⚙ SIMULATED · replay: ${replay.title}", color = com.esf.calisthenics.core.designsystem.challenge.SimColor,
                    fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                )
            } else {
                PoseCamera(Modifier.fillMaxSize(), onPose = { lm, t, s -> shape = s; handle(lm, t, s.toDouble()) }, onError = { error = it })
            }
            // Marks only for an exercise whose form is watched. The count has its own rules and is never changed by them.
            val judged = watcher?.live
            val marks = remember(judged?.count, judged?.startMs) { judged?.let(RepJudge::marks).orEmpty() }
            MoveOverlay(pose, framing.ok, view, marks.lastOrNull()?.faults?.map { it.part(judged!!.move) }?.toSet().orEmpty())
            marks.lastOrNull()?.takeIf { running }?.let { m ->
                Text(
                    RepJudge.words(m.note), fontSize = 34.sp, fontWeight = FontWeight.Black, color = noteOnPicture(m.note),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp),
                )
            }
            Text(
                framing.message, color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopCenter).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
            if (running) Text(
                if (isHold) formatClock(timer.heldMs / 1000) else "$reps",
                fontSize = 64.sp, fontWeight = FontWeight.Black, color = EsfColors.Accent,
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
            )
        }
        error?.let { Text(it, color = EsfColors.Loss) }
        Spacer(Modifier.height(8.dp))
        val now = sensorNow()
        // Countdown starts once the whole body has been framed for 1 s; the set starts 3 s later.
        LaunchedEffect(framedSince, tick / 15) {
            val fs = framedSince
            if (!running && countdownAt == null && fs != null && sensorNow() - fs > 1000) countdownAt = sensorNow()
            val ca = countdownAt
            if (!running && ca != null && sensorNow() - ca >= 3000) { running = true; startedAt = sensorNow() }
            if (running) {
                val done = if (isHold) (timer.heldMs / 1000).toInt() else rhythm?.reps ?: counter.reps
                when {
                    cap != null && done >= cap -> finish(capHit = true)
                    counter.stopped || timer.stopped -> finish()
                    countdownSeconds != null && sensorNow() - startedAt >= countdownSeconds * 1000L -> finish()
                }
            }
        }
        when {
            running -> {
                Text(
                    if (isHold) (if (timer.inside) "In position · clock running" else "Out of position · clock paused")
                    else if (rhythm != null) (if (felt == 0) "Go! It counts once it knows your movement" else "Counting by rhythm")
                    else counter.events.lastOrNull()?.let { if (it.counted) "Good rep" else "No rep: ${it.fault}" } ?: "Go!",
                    fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { finish() }) { Text("Stop") }
                    PainStopButton({ finish(pain = true) })
                }
            }
            countdownAt != null -> Text("Starting in ${(3 - (now - countdownAt!!) / 1000).coerceAtLeast(1)}…", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
            else -> {
                Text("Put the phone on the floor 2–3 m away, side-on, and step back until your whole body shows green.", color = EsfColors.TextMuted)
                CameraPrivacyNote(Modifier.padding(vertical = 8.dp))
                OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Use another mode") }
            }
        }
    }
}
