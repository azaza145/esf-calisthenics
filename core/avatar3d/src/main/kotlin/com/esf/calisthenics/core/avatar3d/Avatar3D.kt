package com.esf.calisthenics.core.avatar3d

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.avatar.AvatarPalette
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.AvatarPose
import com.esf.calisthenics.core.domain.avatar.AvatarRig
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.avatar.BodyShape
import com.esf.calisthenics.core.domain.avatar.BodyPart
import com.esf.calisthenics.core.domain.avatar.Joint
import com.esf.calisthenics.core.domain.avatar.LookEngine
import com.esf.calisthenics.core.domain.avatar.MoveMotion
import com.esf.calisthenics.core.domain.avatar.MoveProp
import com.esf.calisthenics.core.domain.avatar.V3
import com.esf.calisthenics.core.model.AvatarStyle
import com.esf.calisthenics.core.model.Presentation
import com.esf.calisthenics.core.model.Tier
import com.google.android.filament.LightManager
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Skybox
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.WatchedRenderer
import com.google.android.filament.android.UiHelper
import dev.romainguy.kotlin.math.Float3
import dev.romainguy.kotlin.math.Quaternion
import io.github.sceneview.Scene
import io.github.sceneview.SceneView
import io.github.sceneview.geometries.Cube
import io.github.sceneview.math.Position
import io.github.sceneview.math.Scale
import io.github.sceneview.math.Size
import io.github.sceneview.node.CubeNode
import io.github.sceneview.node.CylinderNode
import io.github.sceneview.node.LightNode
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import io.github.sceneview.node.RenderableNode
import io.github.sceneview.node.SphereNode
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberNode
import io.github.sceneview.rememberView
import io.github.sceneview.safeDestroyRenderer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Avatar3D {
    /**
     * Filament needs a real OpenGL ES 3.0 GPU. Software renderers, GPUs whose shader limits are too small, and
     * devices where the 3D view crashed before all fall back to the shaded 2D view. See [GpuProbe].
     */
    fun isSupported(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        if (am.deviceConfigurationInfo.reqGlEsVersion < 0x30000) return false
        if (GpuProbe.crashedBefore(context)) return false
        return GpuProbe.gpuOk(GpuProbe.gpu())
    }

    /**
     * Draws the athlete without a real GPU too, for the test emulator on GitHub: far slower, but the same code and the same
     * picture. Call it before anything asks [isSupported].
     */
    fun allowSoftwareGpu() {
        GpuProbe.softwareAllowed = true
    }

    /**
     * Call as soon as the athlete of this phone is known, before any screen shows them, and again when they change. Checks the
     * graphics chip and gets the athlete ready off the main thread, then keeps the result for the next time the app opens.
     */
    suspend fun warmUp(context: Context, athlete: AvatarSpec) {
        val keep = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching {
                if (!isSupported(context)) return@runCatching false
                val startedAt = android.os.SystemClock.elapsedRealtime()
                HumanAthlete.restore(context, athlete).also {
                    android.util.Log.i("Avatar3D", "Athlete prepared in ${android.os.SystemClock.elapsedRealtime() - startedAt} ms")
                }
            }.onFailure { android.util.Log.w("Avatar3D", "Warming up failed", it) }.getOrDefault(false)
        }
        if (!keep) return
        // Writing waits until the first screen is there, or until the look has settled.
        kotlinx.coroutines.delay(5_000)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { HumanAthlete.keep(context, athlete) }
    }

    /** Call when the look of [athlete] is about to be changed: what every look has in common is made ready before the first choice. */
    suspend fun startEditing(context: Context, athlete: AvatarSpec) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        runCatching { if (isSupported(context)) HumanAthlete.startEditing(context, athlete) }
            .onFailure { android.util.Log.w("Avatar3D", "Preparing the look editor failed", it) }
        Unit
    }

    /** Removes what [warmUp] kept. */
    fun forget(context: Context) = AthleteFile.delete(context)

    /**
     * Everything a view needs before it can show [specs]: the athletes are painted in the background while the 3D engine
     * starts. The engine holds up the main thread, so what stands in for the athlete is drawn first, and a [page] that
     * slides in comes to rest first: it is resumed only then, and SceneView draws nothing before.
     */
    suspend fun open(context: Context, page: Lifecycle, specs: List<AvatarSpec>) = kotlinx.coroutines.coroutineScope {
        launch {
            page.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            repeat(2) { androidx.compose.runtime.withFrameNanos { } }
            // The view tries again, and then a failure is not hidden.
            runCatching { Stage3D.start(context) }.onFailure { android.util.Log.w("Avatar3D", "Starting the 3D engine early failed", it) }
        }
        prepare(context, specs)
    }

    /** [open] while the page before the one that shows [specs] is still there. A phone without 3D has nothing to open. */
    suspend fun openEarly(context: Context, page: Lifecycle, specs: List<AvatarSpec>) {
        if (kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { isSupported(context) }) open(context, page, specs)
    }

    /** The athlete who performs exercises: the plain standing body to start from, without floating crowns, hair tied up. */
    internal fun training(s: AvatarSpec): AvatarSpec =
        s.copy(pose = AvatarPose.STANDING, crowns = 0, prefs = s.prefs.copy(look = LookEngine.tiedUp(s.look)))

    /** Paints the athlete's skin and outfit ahead of time, off the main thread. A failure here is retried by the view itself. */
    suspend fun prepare(context: Context, specs: List<AvatarSpec>) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        specs.forEach { s ->
            runCatching { HumanAthlete.prepare(context, s) }.onFailure { android.util.Log.w("Avatar3D", "Preparing the athlete failed", it) }
        }
    }
}

/**
 * The athlete in real-time 3D (Google Filament through SceneView): physically based materials, image-based
 * lighting, a key light with soft shadows, a tier-coloured rim light from behind, screen-space ambient occlusion
 * and contact shadows on the floor. The body is built from the same [AvatarRig] skeleton as the 2D view, so its
 * proportions follow the athlete's real scores. Drag to orbit, pinch to zoom.
 *
 * [rival], when given, stands next to the athlete for a side-by-side comparison.
 *
 * [move], the id of an exercise, makes the athlete perform it on a loop with the bar or bench it needs. Changing it
 * keeps the athlete and goes straight to the next movement.
 */
@Composable
fun Avatar3DView(
    athlete: AvatarSpec,
    modifier: Modifier = Modifier,
    rival: AvatarSpec? = null,
    background: Color = Color(0xFF0E0E16),
    /** Quaternius human body; false shows the shape-built figure. */
    lifelike: Boolean = true,
    /** Change this value to play the anime "power-up" burst (tier up, skill grade-up). */
    powerUpKey: Any? = null,
    /** Shows the head large, to choose a face, hair and beard. */
    closeUp: Boolean = false,
    /** Called once, when the graphics driver has finished drawing the athlete for the first time. */
    onVisible: () -> Unit = {},
    move: String? = null,
    /** Where the movement is, in milliseconds, when somebody else keeps the time (a set with a counter). Without it the movement repeats by itself. */
    clock: (() -> Int)? = null,
    /** Walls, windows and a wooden floor around the athlete instead of an empty stage. */
    room: Room? = null,
) {
    // An exercise starts from the plain standing body, without the crowns that float above it.
    val spec = remember(athlete, move != null) { if (move == null) athlete else Avatar3D.training(athlete) }
    val reducedMotion = LocalReducedMotion.current
    val guardContext = androidx.compose.ui.platform.LocalContext.current
    // Crash guard: if Filament aborts the process while compiling shaders, the next launch shows the 2D avatar.
    remember { GpuProbe.markStarting(guardContext) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(12_000)
        GpuProbe.markStarted(guardContext)
    }
    val createdAt = remember { android.os.SystemClock.elapsedRealtime() }
    // The engine outlives this view, so everything made below is either freed by its own remember function or handed to
    // an AthleteResources.
    val stage = remember { Stage3D.Lease(guardContext) }.stage
    val engine = stage.engine
    val frames = remember(engine) { FrameCount() }
    val firstFrame = remember(engine) { FirstFrame(engine, frames) }
    val skyResources = remember(background) { Stage3D.AthleteResources(stage) }
    val environment = remember(background) {
        stage.environment.copy(
            skybox = skyResources.skybox(Skybox.Builder().color(lin(background.red), lin(background.green), lin(background.blue), 1f).build(engine)),
        )
    }
    val view = rememberView(engine).also { v ->
        remember(v) {
            v.setShadowingEnabled(true)
            v.setShadowType(View.ShadowType.PCF)
            v.ambientOcclusionOptions = v.ambientOcclusionOptions.apply {
                enabled = stage.warm
                radius = 0.25f
                intensity = 1.1f
                quality = View.QualityLevel.MEDIUM
            }
            v.bloomOptions = v.bloomOptions.apply { enabled = stage.warm; strength = 0.08f; levels = 5 }
            v.antiAliasing = View.AntiAliasing.FXAA
            v.multiSampleAntiAliasingOptions = v.multiSampleAntiAliasingOptions.apply { enabled = true; sampleCount = 4 }
            true
        }
    }
    // Key light: a warm sun from the upper front-left with soft shadows and contact shadows.
    val keyLight = rememberNode {
        LightNode(engine, LightManager.Type.SUN) {
            color(1.0f, 0.96f, 0.9f)
            intensity(95_000f)
            direction(0.55f, -1.0f, -0.7f)
            sunAngularRadius(1.8f)
            castShadows(true)
            shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 2048
                screenSpaceContactShadows = true
            })
        }
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    // Height, weight and age change the body that is already there (see [HumanAthlete.reshape]); only new hair colour needs a new one.
    // Hair is dyed once the age has settled, or a drag along the slider would build an athlete for every shade.
    var grey by remember { mutableFloatStateOf(spec.shape.grey) }
    LaunchedEffect(spec.shape.grey) {
        if (grey != spec.shape.grey) kotlinx.coroutines.delay(450)
        grey = spec.shape.grey
    }
    // A new look is made in the background, and the athlete on screen stays until it is ready.
    val wanted = spec.copy(shape = BodyShape(grey = grey)) to rival
    var ready by remember { mutableStateOf(wanted) }
    LaunchedEffect(wanted) {
        if (ready != wanted) { Avatar3D.prepare(context, listOfNotNull(wanted.first, wanted.second)); ready = wanted }
    }
    val (look, other) = ready
    val athletes = listOfNotNull(look.copy(shape = spec.shape) to (if (other != null) -0.55f else 0f), other?.let { it to 0.75f })
    val athleteResources = remember(look, other, lifelike) { Stage3D.AthleteResources(stage) }
    val humans = remember(look, other, lifelike) { mutableListOf<HumanAthlete>() }
    val built = remember(look, other, lifelike) {
        val startedAt = android.os.SystemClock.elapsedRealtime()
        athletes.map { (s, x) ->
            // Lifelike body first; the shape-built figure stays as the fallback.
            val human = if (lifelike) runCatching { HumanAthlete.create(context, stage, athleteResources, s, x).also { it.still = !firstFrame.drawn; humans += it } }
                .onFailure { android.util.Log.w("Avatar3D", "Human model failed, using primitives", it) }
                .getOrNull() else null
            AthleteBuilder(stage, athleteResources, s).build(x, human)
        }.also { android.util.Log.i("Avatar3D", "Athlete built in ${android.os.SystemClock.elapsedRealtime() - startedAt} ms") }
    }
    // Where the build is now and where it is going: it glides there in about a third of a second.
    val shape = remember(built) { arrayOf(spec.shape, spec.shape) }
    shape[1] = spec.shape
    val rimResources = remember(spec.tier, spec.verified) { Stage3D.AthleteResources(stage) }
    val rim = remember(spec.tier, spec.verified) {
        rimResources.node(LightNode(engine, LightManager.Type.DIRECTIONAL) {
            val c = rimColor(spec)
            color(c.red, c.green, c.blue)
            intensity(70_000f)
            direction(-0.35f, -0.25f, 1.0f) // from behind, toward the camera
            castShadows(false)
        })
    }
    val fill = rememberNode {
        LightNode(engine, LightManager.Type.DIRECTIONAL) {
            color(0.75f, 0.82f, 1.0f)
            intensity(18_000f)
            direction(-0.8f, -0.2f, -0.4f)
            castShadows(false)
        }
    }
    val motion = remember(built, move) { move?.let { humans.firstOrNull()?.motion(it) } }
    val floorResources = remember(motion == null, room) { Stage3D.AthleteResources(stage) }
    val floor = remember(motion == null, room) {
        if (room != null) roomNodes(stage, floorResources, room) else floorNodes(stage, floorResources, spec, podium = motion == null)
    }
    val equipmentResources = remember(motion) { Stage3D.AthleteResources(stage) }
    val equipment = remember(motion) { motion?.let { equipmentNodes(stage, equipmentResources, it.props, humans.first().metre) }.orEmpty() }
    // Weights, rings that move, bands and ropes follow the athlete.
    val carried = remember(motion) { motion?.let { equipmentNodes(stage, equipmentResources, it.carried(0), humans.first().metre) }.orEmpty() }
    val carriedLengths = remember(motion) { motion?.carried(0).orEmpty().map { (it as? MoveProp.Tube)?.let { t -> (t.b - t.a).length() } ?: 1f } }
    val reveal = remember(built, floor, equipment, carried) { Reveal(stage, view, frames, floor + equipment + carried + built.map { it.root }) }
    // The clock of the movement starts again with each exercise.
    val moveStart = remember(motion) { longArrayOf(0L) }
    val momentShown = remember(motion) { intArrayOf(-1) }

    // Frame everything that is drawn.
    val bounds = remember(built) {
        val b = built.map { it.bounds }
        V3(b.minOf { it.first.x }, b.minOf { it.first.y }, 0f) to V3(b.maxOf { it.second.x }, b.maxOf { it.second.y }, 0f)
    }
    val face = if (closeUp && motion == null) remember(built) { humans.firstOrNull()?.face } else null
    val stand = Position((bounds.first.x + bounds.second.x) / 2, (bounds.first.y + bounds.second.y) / 2, 0f)
    // The frame has some room above the head; only a very tall athlete needs more.
    val tall = maxOf(1f, spec.shape.height / 1.06f)
    val extent = maxOf(bounds.second.x - bounds.first.x, (bounds.second.y - bounds.first.y) * 1.05f) * tall
    val (home, center) = remember(motion, stand, extent, face) {
        if (face != null) Position(face.x + 0.22f, face.y + 0.04f, face.z + 1.05f) to Position(face.x, face.y, face.z)
        else if (motion == null) Position(stand.x + extent * 0.18f, stand.y + extent * 0.12f, extent * 1.55f + 0.4f) to stand
        else watch(motion, humans.first().metre)
    }
    // The manipulator only drives the camera after the first touch, so the camera starts at the same home pose.
    val cameraManipulator = remember(home, center) {
        SceneView.createDefaultCameraManipulator(orbitHomePosition = home, targetPosition = center)
    }
    val cameraNode = rememberCameraNode(engine)
    remember(home, center) {
        cameraNode.position = home
        cameraNode.lookAt(center)
        true
    }
    val description = remember(spec) { AvatarEngine.describe(spec) }
    // Power-up burst: plays when powerUpKey or the tier changes (not on first show).
    val burst = remember { floatArrayOf(-1f) }
    val firstKey = remember { arrayOf<Any?>(powerUpKey to spec.tier) }
    LaunchedEffect(powerUpKey, spec.tier) {
        if (firstKey[0] != (powerUpKey to spec.tier)) { firstKey[0] = powerUpKey to spec.tier; burst[0] = 0f }
    }

    // The surface comes last. Taking one back, or giving it a size, makes the main thread wait for everything Filament's own
    // thread still has to do. On a busy phone the engine and the athlete keep that thread at work for seconds, and Android
    // closes an app that waits for five. Without a surface nothing waits, so the page can be left at any moment. Later
    // athletes come at once: the engine runs and the shaders are there, so little is left to do.
    var loaded by remember { mutableStateOf(stage.warm) }
    if (!loaded) LaunchedEffect(Unit) {
        val fence = engine.createFence()
        try {
            while (fence.wait(com.google.android.filament.Fence.Mode.FLUSH, 0L) == com.google.android.filament.Fence.FenceStatus.TIMEOUT_EXPIRED) {
                androidx.compose.runtime.withFrameNanos { }
            }
        } finally {
            engine.destroyFence(fence)
        }
        android.util.Log.i("Avatar3D", "Athlete loaded after ${android.os.SystemClock.elapsedRealtime() - createdAt} ms")
        loaded = true
    }
    if (!loaded) {
        Box(modifier)
        return
    }

    val renderer = remember(engine) { WatchedRenderer(engine.createRenderer()) { frames.drawn++ } }
    DisposableEffect(renderer) { onDispose { engine.safeDestroyRenderer(renderer) } }
    // Android puts the surface on the screen together with a drawing of the page, and takes no picture from it before. A page at
    // rest may not be drawn again for a minute, and then Filament's own thread waits with its first pictures that long. So the
    // page is drawn now and then until the athlete is there: seldom while shaders are compiled, which every drawing slows down.
    val surface = remember(engine) { arrayOfNulls<SceneView>(1) }
    LaunchedEffect(engine) {
        while (!firstFrame.drawn) {
            kotlinx.coroutines.delay(if (stage.warm) 250 else 2_000)
            surface[0]?.run { requestLayout(); invalidate() }
        }
    }
    Scene(
        modifier = modifier.semantics { contentDescription = description },
        engine = engine,
        view = view,
        renderer = renderer,
        modelLoader = stage.modelLoader,
        materialLoader = stage.materialLoader,
        environmentLoader = stage.environmentLoader,
        environment = environment,
        mainLightNode = keyLight,
        cameraNode = cameraNode,
        cameraManipulator = cameraManipulator,
        childNodes = buildList {
            addAll(floor)
            addAll(equipment)
            addAll(carried)
            built.forEach { add(it.root) }
            add(rim)
            add(fill)
        },
        onViewCreated = { surface[0] = this; uiHelper.renderCallback = QuickResize(this, firstFrame) },
        onFrame = { nanos ->
            if (reveal.finished() && firstFrame.justDrawn()) {
                stage.warm = true
                android.util.Log.i("Avatar3D", "Athlete visible after ${android.os.SystemClock.elapsedRealtime() - createdAt} ms")
                onVisible()
            }
            // Every movement is sent to Filament's own thread. While that compiles a shader the movements pile up, and after about
            // a second the whole app would wait until the shader is done. So nothing moves before the athlete can be seen.
            val seen = firstFrame.drawn
            humans.forEach { it.still = !seen }
            if (shape[0] != shape[1]) {
                val next = shape[0].lerp(shape[1], 0.2f)
                shape[0] = if (reducedMotion || next.near(shape[1])) shape[1] else next
                humans.firstOrNull()?.reshape(shape[0])
            }
            val t0 = nanos / 1_000_000_000.0
            if (burst[0] == 0f) burst[0] = t0.toFloat()
            val since = if (burst[0] > 0f) t0.toFloat() - burst[0] else 99f
            // 0 → 1 in 0.3 s, holds, fades out by 2.6 s.
            val p = when { since < 0.3f -> since / 0.3f; since < 1.4f -> 1f; since < 2.6f -> 1f - (since - 1.4f) / 1.2f; else -> 0f }
            humans.forEach { it.powerUp = if (reducedMotion) p * 0.5f else p }
            if (reducedMotion && humans.any { it.anime }) humans.forEach { it.animate(0.0) }
            fun perform() {
                val m = motion ?: return
                if (moveStart[0] == 0L || !seen) moveStart[0] = nanos
                val millis = if (clock != null && !reducedMotion) clock() else ((nanos - moveStart[0]) / 1_000_000L).toInt()
                // With reduced motion the positions follow each other as still pictures.
                val moment = if (reducedMotion) m.positions[millis / STILL_MILLIS % m.positions.size] else millis % m.loopMillis
                if (moment == momentShown[0] && (reducedMotion || !seen)) return
                momentShown[0] = moment
                val frame = m.at(moment)
                humans.firstOrNull()?.show(frame)
                if (carried.isNotEmpty()) m.carried(moment, frame).forEachIndexed { i, p -> if (p is MoveProp.Tube) carried[i].follow(p, carriedLengths[i], humans.first().metre) }
                // A cartwheel travels, but the athlete stays in view: the marks on the floor pass by.
                if (m.travels) equipment.forEachIndexed { i, node ->
                    val at = (m.props[i] as? MoveProp.Slab ?: return@forEachIndexed).center * humans.first().metre
                    node.position = Position(at.x - m.travelled(moment) * humans.first().metre, at.y, at.z)
                }
            }
            if (!reducedMotion && seen) {
                val t = t0
                built.forEach { it.animate(t) }
                if (spec.tier == Tier.LEGEND) {
                    val c = rainbow(t)
                    rim.color = dev.romainguy.kotlin.math.Float4(c.red, c.green, c.blue, 1f)
                }
            }
            perform()
        },
    )
}

/**
 * Shows the parts of the first athlete one kind of material at a time.
 *
 * Filament compiles a shader when something first needs it, and leaving the page has to wait until everything already
 * asked for is done: Android takes the surface back. With all the shaders asked for in one frame that wait could pass
 * five seconds, and Android then closes the app. So the next parts are asked for only when the ones before are drawn, and
 * leaving waits for those at most. Filament compiles two shaders at the same time, so parts come in pairs. A phone that
 * remembers its shaders from the last time draws a part within a few frames, and then more come at once.
 * Once the shaders are there ([Stage3D.warm]) everything shows at once.
 */
private class Reveal(private val stage: Stage3D, private val view: View, private val frames: FrameCount, nodes: List<Node>) : RememberObserver {
    private val steps = ArrayDeque<() -> Unit>()
    private var fence: com.google.android.filament.Fence? = null
    private var asked = false
    private var askedAfter = 0
    private var step = 0
    private var together = 1
    private var since = 0L

    init {
        val parts = nodes.flatMap(::shapes).distinct()
        parts.forEach { it.isVisible = stage.warm }
        if (!stage.warm) {
            // The empty scene comes first, then its effects, then the parts.
            steps += { }
            steps += { view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply { enabled = true } }
            steps += { view.bloomOptions = view.bloomOptions.apply { enabled = true } }
            parts.groupBy { p -> p.materialInstances.map { it.material.nativeObject }.toSet() }.values
                .forEach { group -> steps += { group.forEach { it.isVisible = true } } }
        }
    }

    /** Call on every frame, on the main thread. True once every part has been drawn. */
    fun finished(): Boolean {
        if (asked) {
            // This runs before its own frame is drawn, so the parts are in the first frame drawn since they were asked for.
            if (frames.drawn == askedAfter) return false
            val f = fence ?: stage.engine.createFence().also { fence = it }
            if (f.wait(com.google.android.filament.Fence.Mode.FLUSH, 0L) == com.google.android.filament.Fence.FenceStatus.TIMEOUT_EXPIRED) return false
            stage.engine.destroyFence(f)
            fence = null
            asked = false
            val took = android.os.SystemClock.elapsedRealtime() - since
            android.util.Log.i("Avatar3D", "Step ${++step} drawn in $took ms")
            together = if (took < QUICK_MILLIS) (together * 2).coerceAtMost(4) else 2
        }
        if (steps.isEmpty()) return true
        since = android.os.SystemClock.elapsedRealtime()
        repeat(minOf(together, steps.size)) { steps.removeFirst()() }
        asked = true
        askedAfter = frames.drawn
        return false
    }

    private fun shapes(node: Node): List<RenderableNode> =
        listOfNotNull(node as? RenderableNode) + (node as? ModelNode)?.renderableNodes.orEmpty() + node.childNodes.flatMap(::shapes)

    override fun onRemembered() = Unit
    override fun onAbandoned() = onForgotten()
    override fun onForgotten() {
        steps.clear()
        fence?.let { stage.engine.destroyFence(it) }
        fence = null
        asked = false
    }

    private companion object {
        /** A step without a shader to compile is drawn in less: a few frames. */
        const val QUICK_MILLIS = 150L
    }
}

/** How many frames were really drawn, see [WatchedRenderer]. */
private class FrameCount {
    var drawn = 0
}

/**
 * Tells when the first frames have really been drawn. Compiling the shaders happens on Filament's own thread and can take
 * seconds, and until then the view is black. A fence passes only once that thread has finished everything before it.
 */
private class FirstFrame(private val engine: com.google.android.filament.Engine, private val frames: FrameCount) : RememberObserver {
    private var before = -1
    private var fence: com.google.android.filament.Fence? = null
    private var done = false
    val drawn get() = done

    /** Call on every frame, on the main thread. True exactly once. */
    fun justDrawn(): Boolean {
        if (done) return false
        if (before < 0) before = frames.drawn
        if (frames.drawn < before + 2) return false
        val f = fence ?: engine.createFence().also { fence = it }
        if (f.wait(com.google.android.filament.Fence.Mode.DONT_FLUSH, 0L) == com.google.android.filament.Fence.FenceStatus.TIMEOUT_EXPIRED) return false
        engine.destroyFence(f)
        fence = null
        done = true
        return true
    }

    override fun onRemembered() = Unit
    override fun onAbandoned() = onForgotten()

    /** The view closed before its first picture was ready. */
    override fun onForgotten() {
        done = true
        fence?.let { engine.destroyFence(it) }
        fence = null
    }
}

/**
 * Every time the surface gets a size, SceneView makes the main thread wait until Filament's own thread has finished everything
 * it was asked for, however long that takes, such as the shaders of a first picture or a new look. The wait only keeps a
 * picture of the old size from being stretched for a moment. Nobody sees that before the first picture, as the drawn athlete
 * stands in front, and later a short wait is enough.
 */
private class QuickResize(private val scene: SceneView, private val firstFrame: FirstFrame) : UiHelper.RendererCallback {
    private val usual = checkNotNull(scene.uiHelper.renderCallback)

    override fun onNativeWindowChanged(surface: android.view.Surface) = usual.onNativeWindowChanged(surface)

    /** Has to wait: Android takes the surface back. See [Reveal]. */
    override fun onDetachedFromSurface() = usual.onDetachedFromSurface()

    override fun onResized(width: Int, height: Int) {
        // The same as SceneView does with a new size.
        scene.view.viewport = Viewport(0, 0, width, height)
        scene.cameraManipulator?.setViewport(width, height)
        scene.cameraNode.updateProjection()
        if (!firstFrame.drawn) return
        val fence = scene.engine.createFence()
        fence.wait(com.google.android.filament.Fence.Mode.FLUSH, WAIT_NANOS)
        scene.engine.destroyFence(fence)
    }

    private companion object {
        /** Enough for the pictures under way, a few frames. */
        const val WAIT_NANOS = 100_000_000L
    }
}

private fun rimColor(s: AvatarSpec): Color =
    if (s.verified) AvatarPalette.tierColor(s.tier) else Color(0xFF9FA8DA)

private fun rainbow(t: Double): Color {
    val h = ((t * 40) % 360).toFloat()
    return Color.hsv(h, 0.75f, 1f)
}

private const val STILL_MILLIS = 1600

/** Where the camera stands and looks to see a whole movement, with [metre] scene units to a model metre. */
private fun watch(m: MoveMotion, metre: Float): Pair<Position, Position> {
    val (lo, hi) = m.space
    val size = (hi - lo) * metre
    val c = (lo + hi) * (0.5f * metre)
    val sine = sin(m.lookFrom); val cosine = cos(m.lookFrom)
    val wide = size.x * cosine + size.z * abs(sine)
    // The view is about 46 degrees high; the page shows it a little wider than high.
    val away = maxOf(size.y, wide / 1.1f) / 0.857f * 1.04f + (size.x * abs(sine) + size.z * cosine) * 0.3f
    return Position(c.x + sine * away, c.y + away * 0.16f, c.z + cosine * away) to Position(c.x, c.y, c.z)
}

/** Puts a bar, strap or plate where [p] is now. One made [length] long, in the movement's metres, stretches along itself. */
private fun Node.follow(p: MoveProp.Tube, length: Float, metre: Float) {
    val along = p.b - p.a
    val mid = p.a.lerp(p.b, 0.5f) * metre
    position = Position(mid.x, mid.y, mid.z)
    quaternion = alignY(AvatarRig.norm(along))
    scale = Scale(1f, along.length() / length, 1f)
}

/** The bar, rings, bench or wall of an exercise. */
private fun equipmentNodes(stage: Stage3D, res: Stage3D.AthleteResources, props: List<MoveProp>, metre: Float): List<Node> {
    if (props.isEmpty()) return emptyList()
    val engine = stage.engine
    val steel = res.material(stage.materialLoader.createColorInstance(Color(0xFFB9C3CC), metallic = 1f, roughness = 0.3f, reflectance = 0.8f))
    val board = res.material(stage.materialLoader.createColorInstance(Color(0xFF3A4152), metallic = 0f, roughness = 0.75f, reflectance = 0.35f))
    val cloth = if (props.any { it is MoveProp.Tube && it.soft }) res.material(stage.materialLoader.createColorInstance(Color(0xFFD9A85B), metallic = 0f, roughness = 0.9f, reflectance = 0.3f)) else board
    return props.map { p ->
        val node = when (p) {
            is MoveProp.Tube -> {
                val along = p.b - p.a
                CylinderNode(engine, radius = p.radius * metre, height = along.length() * metre, sideCount = 20, materialInstance = if (p.soft) cloth else steel).apply {
                    val mid = p.a.lerp(p.b, 0.5f) * metre
                    position = Position(mid.x, mid.y, mid.z)
                    quaternion = alignY(AvatarRig.norm(along))
                }
            }
            is MoveProp.Slab -> CubeNode(
                engine, Cube.Builder().size(Size(p.size.x * metre, p.size.y * metre, p.size.z * metre)).build(engine), board,
            ).apply { position = Position(p.center.x * metre, p.center.y * metre, p.center.z * metre) }
        }
        node.isShadowCaster = true
        node.isShadowReceiver = true
        res.node(node)
    }
}

/** The colours of a room. */
data class Room(val wall: Color, val floor: Color, val window: Color)

/** Four walls with tall windows around the athlete, so that there is a wall behind them from every side. The camera stays inside. */
private fun roomNodes(stage: Stage3D, res: Stage3D.AthleteResources, room: Room): List<Node> {
    val engine = stage.engine
    fun paint(c: Color, rough: Float) = res.material(stage.materialLoader.createColorInstance(c, metallic = 0f, roughness = rough, reflectance = 0.3f))
    val wall = paint(room.wall, 0.95f); val boards = paint(room.floor, 0.7f); val glass = paint(room.window, 0.4f)
    val frame = paint(Color(0xFF14161C), 0.6f)
    fun box(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, m: MaterialInstance) = res.node(
        CubeNode(engine, Cube.Builder().size(Size(w, h, d)).build(engine), m).apply { position = Position(x, y, z); isShadowCaster = false; isShadowReceiver = true },
    )
    return buildList {
        add(box(0f, -0.02f, 0f, WALL * 2, 0.04f, WALL * 2, boards))
        for (side in 0 until 4) {
            // [along] the wall and [off] it, toward the middle of the room.
            fun put(along: Float, y: Float, off: Float, w: Float, h: Float, d: Float, m: MaterialInstance) {
                val far = WALL - off
                add(if (side % 2 == 0) box(along, y, if (side == 0) -far else far, w, h, d, m) else box(if (side == 1) -far else far, y, along, d, h, w, m))
            }
            put(0f, WALL_HEIGHT / 2, 0f, WALL * 2, WALL_HEIGHT, 0.1f, wall)
            for (x in listOf(-3.2f, 0f, 3.2f)) {
                put(x, 2.5f, 0.06f, 1.7f, 2.4f, 0.06f, frame)
                for (i in 0..1) put(x - 0.4f + 0.8f * i, 2.5f, 0.1f, 0.7f, 2.2f, 0.06f, glass)
            }
        }
    }
}

private const val WALL = 5.4f
private const val WALL_HEIGHT = 5f

private fun floorNodes(stage: Stage3D, res: Stage3D.AthleteResources, s: AvatarSpec, podium: Boolean): List<Node> {
    val engine = stage.engine
    val ml = stage.materialLoader
    val floorMat = ml.createColorInstance(Color(if (podium) 0xFF15151F else 0xFF262838), metallic = 0f, roughness = 0.92f, reflectance = 0.2f)
    // A thin slab rather than a plane: SceneView's plane geometry lies in XY, so it would stand up as a wall.
    val plane = CubeNode(engine, Cube.Builder().size(Size(30f, 0.02f, 30f)).build(engine), floorMat).apply {
        // Under the podium, or right under the hands and feet of an exercise.
        position = Position(0f, if (podium) -0.05f else -0.01f, 0f)
        isShadowReceiver = true
        isShadowCaster = false
    }
    if (!podium) {
        res.material(floorMat)
        return listOf(res.node(plane))
    }
    val podiumMat = ml.createColorInstance(Color(0xFF22222E), metallic = 0.6f, roughness = 0.35f, reflectance = 0.5f)
    val ringMat = ml.createColorInstance(rimColor(s), metallic = 0.2f, roughness = 0.3f, reflectance = 0.6f)
    val stand = CylinderNode(engine, radius = 0.62f, height = 0.04f, materialInstance = podiumMat).apply {
        position = Position(0f, -0.02f, 0f)
        isShadowReceiver = true
    }
    val ring = CylinderNode(engine, radius = 0.64f, height = 0.012f, materialInstance = ringMat).apply {
        position = Position(0f, -0.034f, 0f)
    }
    listOf(floorMat, podiumMat, ringMat).forEach { res.material(it) }
    return listOf(plane, ring, stand).onEach { res.node(it) }
}

/** Builds one athlete as a tree of PBR primitives (capsules and ellipsoids). */
private class AthleteBuilder(
    stage: Stage3D,
    private val res: Stage3D.AthleteResources,
    val s: AvatarSpec,
) {
    class Built(val root: Node, val bounds: Pair<V3, V3>, val animate: (Double) -> Unit)

    private val engine = stage.engine
    private val ml = stage.materialLoader
    private val root = res.node(Node(engine))
    private val cache = HashMap<String, MaterialInstance>()

    private fun mat(c: Color, metallic: Float = 0f, roughness: Float = 0.6f, reflectance: Float = 0.4f): MaterialInstance =
        cache.getOrPut("${c.value}-$metallic-$roughness-$reflectance") { res.material(ml.createColorInstance(c, metallic, roughness, reflectance)) }

    private fun p(v: V3, dx: Float) = Position(v.x + dx, v.y, v.z)

    private fun <T : Node> add(n: T): T = n.also {
        if (it is io.github.sceneview.node.RenderableNode) { it.isShadowCaster = true; it.isShadowReceiver = true }
        root.addChildNode(res.node(it))
    }

    private fun ball(at: V3, r: Float, m: MaterialInstance, dx: Float, scale: Scale? = null, q: Quaternion? = null) =
        add(SphereNode(engine, radius = 1f, stacks = 18, slices = 24, materialInstance = m).apply {
            position = p(at, dx)
            this.scale = scale?.let { Scale(it.x * r, it.y * r, it.z * r) } ?: Scale(r)
            if (q != null) quaternion = q
        })

    private fun capsule(a: V3, b: V3, ra: Float, rb: Float, m: MaterialInstance, dx: Float) {
        val d = b - a
        val len = d.length()
        if (len < 1e-4f) return
        add(CylinderNode(engine, radius = 1f, height = 1f, sideCount = 24, materialInstance = m).apply {
            position = p(a.lerp(b, 0.5f), dx)
            quaternion = alignY(AvatarRig.norm(d))
            scale = Scale((ra + rb) / 2, len, (ra + rb) / 2)
        })
        ball(a, ra, m, dx)
        ball(b, rb, m, dx)
    }

    fun build(dx: Float, human: HumanAthlete? = null): Built {
        val k = AvatarRig.skeleton(s)
        val f = AvatarRig.frame(k)
        val torso = AvatarRig.torso(s, k)
        val skinC = AvatarPalette.skin(s)
        val (topC, legC, shoeC) = AvatarPalette.outfit(s)
        val accent = AvatarPalette.accent(s)
        val skin = mat(skinC, roughness = 0.48f, reflectance = 0.35f)
        val top = topC?.let { mat(it, roughness = 0.82f, reflectance = 0.3f) }
        val legs = mat(legC, roughness = 0.85f, reflectance = 0.3f)
        val shoes = mat(shoeC, roughness = 0.45f, reflectance = 0.45f)
        val hair = mat(AvatarPalette.hairColor(s), roughness = 0.55f, reflectance = 0.45f)
        val gold = mat(Color(0xFFFFC94A), metallic = 1f, roughness = 0.22f, reflectance = 0.9f)
        val metal = mat(Color(0xFFB9C3CC), metallic = 1f, roughness = 0.28f, reflectance = 0.8f)
        val frameQ = basis(f.across, f.up, f.forward)

        // Props first (bar, pole).
        k.props.forEach { pr -> capsule(pr.a, pr.b, pr.radius, pr.radius, metal, dx) }
        if (human != null) {
            root.addChildNode(human.node)
            return crowns(k, gold, dx, topY = human.topY.takeIf { !human.anime }) { t -> human.animate(t) }
        }

        // Torso: abdomen, chest (breathes), pelvis/shorts.
        val absNode = ball(torso.absCenter, 1f, top ?: skin, dx, Scale(torso.absHalf.x, torso.absHalf.y, torso.absHalf.z), frameQ)
        val chestNode = ball(torso.chestCenter, 1f, top ?: skin, dx, Scale(torso.chestHalf.x, torso.chestHalf.y, torso.chestHalf.z), frameQ)
        val chestScale = chestNode.scale
        val hw = AvatarRig.hipHalf(s)
        ball(k[Joint.PELVIS] + f.up * 0.02f, 1f, legs, dx, Scale(hw * 1.35f, 0.1f, torso.absHalf.z * 1.05f), frameQ)

        // Bare torso: pecs and a six-pack that catch the key light.
        if (top == null) {
            if (s.prefs.presentation != Presentation.FEM) {
                for (side in listOf(-1f, 1f)) {
                    ball(
                        torso.chestCenter + f.across * (side * torso.chestHalf.x * 0.42f) + f.forward * (torso.chestHalf.z * 0.74f) + f.up * (torso.chestHalf.y * 0.22f),
                        1f, skin, dx, Scale(torso.chestHalf.x * 0.5f, torso.chestHalf.y * 0.34f, torso.chestHalf.z * 0.3f), frameQ,
                    )
                }
            }
            if (s.visibleAbs >= 0.35f) {
                val rows = if (s.visibleAbs >= 0.7f) 3 else 2
                for (row in 0 until rows) for (side in listOf(-1f, 1f)) {
                    ball(
                        torso.absCenter + f.across * (side * 0.036f) + f.up * (0.07f - row * 0.06f) + f.forward * (torso.absHalf.z * 0.86f),
                        0.03f, skin, dx, Scale(1f, 0.8f, 0.45f), frameQ,
                    )
                }
            }
        } else if (s.prefs.style == AvatarStyle.WARRIOR || s.prefs.style == AvatarStyle.NINJA) {
            // belt
            ball(k[Joint.PELVIS] + f.up * 0.09f, 1f, mat(accent, roughness = 0.6f), dx, Scale(hw * 1.42f, 0.025f, torso.absHalf.z * 1.1f), frameQ)
        }
        if (s.prefs.style == AvatarStyle.WARRIOR) {
            // sash across the chest
            capsule(
                k[Joint.SH_L] + f.forward * (torso.chestHalf.z * 0.9f), k[Joint.PELVIS] + f.across * hw + f.forward * (torso.absHalf.z * 0.95f),
                0.018f, 0.018f, mat(accent, roughness = 0.7f), dx,
            )
        }

        // Limbs.
        AvatarRig.segments(s, k).forEach { seg ->
            val m = when (seg.part) {
                BodyPart.UPPER_ARM -> if (s.prefs.style == AvatarStyle.NINJA) top ?: skin else skin
                BodyPart.THIGH -> legs
                BodyPart.SHIN -> if (s.prefs.style == AvatarStyle.GYMNAST || s.prefs.style == AvatarStyle.STREET) skin else legs
                else -> skin
            }
            capsule(seg.a, seg.b, seg.ra, seg.rb, m, dx)
        }
        // Shoulders (deltoids) sized by push, hands, shoes.
        val deltoid = 0.062f * s.arms * (0.9f + 0.2f * s.shoulders)
        listOf(Joint.SH_L, Joint.SH_R).forEach { ball(k[it], deltoid, top?.takeIf { s.prefs.style == AvatarStyle.NINJA } ?: skin, dx) }
        listOf(Joint.HA_L, Joint.HA_R).forEach { ball(k[it], 0.047f * s.arms, skin, dx, Scale(1f, 1.15f, 0.8f), frameQ) }
        listOf(Joint.FT_L, Joint.FT_R).forEach { ball(k[it] + f.forward * 0.04f, 0.06f, shoes, dx, Scale(1f, 0.7f, 1.6f), frameQ) }

        // Head, face, hair.
        val head = k[Joint.HEAD]
        val hr = AvatarRig.HEAD_RADIUS
        ball(head, hr, skin, dx, Scale(0.92f, 1.05f, 0.98f), frameQ)
        val white = mat(Color(0xFFF7F7F7), roughness = 0.15f, reflectance = 0.6f)
        val pupil = mat(Color(0xFF241A12), roughness = 0.1f, reflectance = 0.7f)
        for (side in listOf(-1f, 1f)) {
            val e = head + f.forward * (hr * 0.86f) + f.across * (side * hr * 0.36f) + f.up * (hr * 0.08f)
            ball(e, hr * 0.15f, white, dx)
            ball(e + f.forward * (hr * 0.1f), hr * 0.08f, pupil, dx)
        }
        ball(head + f.forward * (hr * 0.95f) - f.up * (hr * 0.12f), hr * 0.14f, skin, dx, Scale(0.8f, 1.1f, 1f), frameQ) // nose
        if (s.prefs.style == AvatarStyle.NINJA) {
            ball(head - f.up * (hr * 0.35f) + f.forward * (hr * 0.1f), hr * 1.02f, mat(Color(0xFF1C1C26), roughness = 0.9f), dx, Scale(1f, 0.55f, 1f), frameQ)
        }
        when (s.prefs.hair.coerceIn(0, 4)) {
            0 -> ball(head + f.up * (hr * 0.12f) - f.forward * (hr * 0.08f), hr * 1.0f, hair, dx, Scale(0.95f, 0.95f, 0.96f), frameQ)
            1 -> ball(head + f.up * (hr * 0.25f) - f.forward * (hr * 0.15f), hr * 1.02f, hair, dx, Scale(0.97f, 0.9f, 1f), frameQ)
            2 -> {
                ball(head + f.up * (hr * 0.22f) - f.forward * (hr * 0.15f), hr * 1.06f, hair, dx, Scale(1f, 0.95f, 1f), frameQ)
                ball(head - f.up * (hr * 0.6f) - f.forward * (hr * 0.55f), hr, hair, dx, Scale(0.95f, 1.3f, 0.45f), frameQ)
            }
            3 -> {
                ball(head + f.up * (hr * 0.22f) - f.forward * (hr * 0.15f), hr * 1.02f, hair, dx, Scale(0.97f, 0.9f, 1f), frameQ)
                ball(head + f.up * (hr * 0.85f) - f.forward * (hr * 0.55f), hr * 0.42f, hair, dx)
            }
            else -> ball(head + f.up * (hr * 0.85f), hr, hair, dx, Scale(0.18f, 0.42f, 0.95f), frameQ)
        }
        if (s.prefs.style == AvatarStyle.WARRIOR) {
            ball(head + f.up * (hr * 0.45f), hr * 1.01f, mat(accent, roughness = 0.7f), dx, Scale(1f, 0.16f, 1f), frameQ)
        }

        // Medals and skill emblems on the chest/belt; floating champion crowns above.
        repeat(s.medals.coerceAtMost(3)) { i ->
            ball(torso.chestCenter + f.forward * (torso.chestHalf.z * 1.02f) + f.across * ((i - 1) * 0.06f) - f.up * 0.05f, 0.026f, mat(Color(0xFFCFD8DC), 1f, 0.25f, 0.9f), dx, Scale(1f, 1f, 0.3f), frameQ)
        }
        s.emblems.take(5).forEachIndexed { i, _ ->
            ball(k[Joint.PELVIS] + f.up * 0.09f + f.forward * (torso.absHalf.z * 1.08f) + f.across * ((i - 2) * 0.04f), 0.016f, gold, dx)
        }
        return crowns(k, gold, dx) { t ->
            val b = (sin(t * 2 * PI / 3.6)).toFloat()
            chestNode.scale = Scale(chestScale.x * (1f + 0.025f * b), chestScale.y * (1f + 0.01f * b), chestScale.z * (1f + 0.03f * b))
        }
    }

    /** Floating champion crowns above the head, then the finished athlete. */
    private fun crowns(
        k: com.esf.calisthenics.core.domain.avatar.Skeleton, gold: MaterialInstance, dx: Float,
        /** Real top of the body when a human model is shown (its head is smaller than the rig's). */
        topY: Float? = null,
        body: (Double) -> Unit,
    ): Built {
        val (lo, hi0) = AvatarRig.bounds(k)
        // Crowns float 0.12 above hi; on a real head (with hair) 0.06 is enough to clear it without drifting off.
        val hi = if (topY != null) V3(hi0.x, topY - 0.06f, hi0.z) else hi0
        val crowns = mutableListOf<Node>()
        val n = s.crowns.coerceAtMost(3)
        repeat(n) { i ->
            val c = V3((lo.x + hi.x) / 2 + (i - (n - 1) / 2f) * 0.2f, hi.y + 0.12f, 0f)
            crowns += add(CylinderNode(engine, radius = 0.075f, height = 0.06f, sideCount = 10, materialInstance = gold).apply { position = p(c, dx) })
            repeat(5) { spike ->
                val a = spike / 5.0 * 2 * PI
                crowns += ball(V3(c.x + 0.075f * kotlin.math.cos(a).toFloat(), c.y + 0.045f, c.z + 0.075f * sin(a).toFloat()), 0.018f, gold, dx)
            }
        }
        val crownBase = crowns.map { it.position }

        val baseRootQ = root.quaternion
        return Built(root, V3(lo.x + dx, minOf(lo.y, 0f), lo.z) to V3(hi.x + dx, hi.y + if (n > 0) 0.2f else 0f, hi.z)) { t ->
            body(t)
            crowns.forEachIndexed { i, node ->
                val bp = crownBase[i]
                node.position = Position(bp.x, bp.y + 0.015f * sin(t * 2.0).toFloat(), bp.z)
            }
            root.quaternion = baseRootQ
        }
    }
}

/** Rotation that maps local +Y onto [dir]. */
private fun alignY(dir: V3): Quaternion {
    val y = V3(0f, 1f, 0f)
    val d = AvatarRig.dot(y, dir).coerceIn(-1f, 1f)
    if (d > 0.9999f) return Quaternion()
    if (d < -0.9999f) return Quaternion.fromAxisAngle(Float3(1f, 0f, 0f), 180f)
    val axis = AvatarRig.norm(AvatarRig.cross(y, dir))
    val angle = Math.toDegrees(kotlin.math.acos(d.toDouble())).toFloat()
    return Quaternion.fromAxisAngle(Float3(axis.x, axis.y, axis.z), angle)
}

/** Rotation whose local x, y, z axes are [x], [y], [z] (an orthonormal basis). */
private fun basis(x: V3, y: V3, z: V3): Quaternion {
    val m00 = x.x; val m10 = x.y; val m20 = x.z
    val m01 = y.x; val m11 = y.y; val m21 = y.z
    val m02 = z.x; val m12 = z.y; val m22 = z.z
    val trace = m00 + m11 + m22
    return if (trace > 0) {
        val s = sqrt(trace + 1f) * 2f
        Quaternion((m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s, 0.25f * s)
    } else if (m00 > m11 && m00 > m22) {
        val s = sqrt(1f + m00 - m11 - m22) * 2f
        Quaternion(0.25f * s, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s)
    } else if (m11 > m22) {
        val s = sqrt(1f + m11 - m00 - m22) * 2f
        Quaternion((m01 + m10) / s, 0.25f * s, (m12 + m21) / s, (m02 - m20) / s)
    } else {
        val s = sqrt(1f + m22 - m00 - m11) * 2f
        Quaternion((m02 + m20) / s, (m12 + m21) / s, 0.25f * s, (m10 - m01) / s)
    }
}

/** sRGB → linear, for colours handed straight to Filament. */
private fun lin(c: Float): Float = Math.pow(c.toDouble(), 2.2).toFloat()
