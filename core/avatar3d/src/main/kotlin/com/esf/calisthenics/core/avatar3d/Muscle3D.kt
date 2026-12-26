package com.esf.calisthenics.core.avatar3d

import android.content.Context
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.TextureView
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.avatar.AvatarDrawing
import com.esf.calisthenics.core.domain.body.MuscleMesh
import com.esf.calisthenics.core.domain.body.Orbit
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The body of the atlas, read once and kept: 2.6 MB. */
object MuscleBody {
    @Volatile private var kept: MuscleMesh? = null

    suspend fun load(context: Context): MuscleMesh = kept ?: withContext(Dispatchers.IO) {
        kept ?: MuscleMesh.read(context.assets.open("anatomy/muscles.bin").use { it.readBytes() }).also { kept = it }
    }
}

/** The eye of a [Muscle3D], to turn it with buttons too. */
class MuscleCamera {
    var orbit by mutableStateOf(Orbit())
        internal set
    /** True while the back is seen, for the flat picture that stands in. */
    val behind: Boolean get() = cos(orbit.yaw) < 0
    internal var aspect = 0.6f
    /** Where the eye should go next. A new object each time, so the same place can be asked for twice. */
    internal var goal by mutableStateOf<Goal?>(null)

    internal class Goal(val muscle: String?, val yaw: Float)

    /** The whole body, seen from [yaw]: 0 the front, π the back. */
    fun whole(yaw: Float) { goal = Goal(null, yaw) }
    fun muscle(id: String) { goal = Goal(id, 0f) }
}

/**
 * The muscles in 3D. One finger turns, two fingers zoom and move, a tap on a muscle calls [onMuscle].
 * The flat picture of the same side stands in until the first 3D picture is there, and stays when the phone can't draw it.
 */
@Composable
fun Muscle3D(
    camera: MuscleCamera, modifier: Modifier = Modifier, tints: Map<String, FloatArray> = emptyMap(), depth: Int = 1, chosen: String? = null,
    description: String = "The muscles of the body in 3D", onMuscle: (String?) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val still = LocalReducedMotion.current
    val mesh by produceState<MuscleMesh?>(null) { value = runCatching { MuscleBody.load(context) }.getOrNull() }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var gliding by remember { mutableStateOf<Job?>(null) }
    val scene = MuscleScene(camera.orbit, tints, depth, chosen)
    val shown by rememberUpdatedState(scene)
    val touched by rememberUpdatedState(onMuscle)

    LaunchedEffect(camera.goal, mesh, size.height > 0) {
        val body = mesh ?: return@LaunchedEffect
        val goal = camera.goal ?: return@LaunchedEffect
        if (size.height == 0) return@LaunchedEffect
        gliding?.cancel()
        val to = goal.muscle?.let(body::frame)?.let { Orbit.on(it, camera.aspect) } ?: Orbit.whole(camera.aspect, goal.yaw)
        val from = camera.orbit
        if (still || !ready) camera.orbit = to
        else animate(0f, 1f, animationSpec = tween(650, easing = FastOutSlowInEasing)) { t, _ -> camera.orbit = from.toward(to, t) }
    }

    Box(
        modifier.semantics { contentDescription = description }
            .onSizeChanged {
                size = it
                if (it.height > 0) {
                    camera.aspect = it.width / it.height.toFloat()
                    if (!ready && camera.goal == null) camera.orbit = Orbit.whole(camera.aspect)
                }
            }
            .pointerInput(mesh, ready && !failed) {
                val body = mesh ?: return@pointerInput
                if (!ready || failed) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    gliding?.cancel()
                    var way = 0f; var fingers = 1; var last = down.uptimeMillis; var speed = 0f; var turning = false
                    val slop = viewConfiguration.touchSlop
                    do {
                        val event = awaitPointerEvent()
                        val on = event.changes.count { it.pressed }
                        fingers = maxOf(fingers, on)
                        val pan = event.calculatePan()
                        way += hypot(pan.x, pan.y)
                        if (fingers > 1) {
                            camera.orbit = camera.orbit.zoomed(event.calculateZoom()).moved(pan.x / this.size.height, pan.y / this.size.height)
                            event.changes.forEach { it.consume() }
                        } else {
                            // A finger that goes straight up or down scrolls the page, one that goes sideways turns the body.
                            if (!turning && way > slop) {
                                val moved = event.changes.first().position - down.position
                                if (abs(moved.y) > abs(moved.x) * 1.3f) break
                                turning = true
                            }
                            if (turning) {
                                val time = event.changes.first().uptimeMillis
                                val turn = -pan.x / this.size.height * TURN
                                if (time > last) speed = 0.6f * turn / (time - last) + 0.4f * speed
                                last = time
                                camera.orbit = camera.orbit.turned(turn, pan.y / this.size.height * TURN * 0.7f)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (fingers == 1 && way <= slop) {
                        val x = down.position.x / this.size.width; val y = down.position.y / this.size.height
                        val at = shown; val aspect = camera.aspect
                        scope.launch { touched(withContext(Dispatchers.Default) { at.hit(body, x, y, aspect) }) }
                    } else if (turning && !still && abs(speed) > 0.0006f) {
                        // Let go while moving: it turns on a little and comes to rest.
                        val begin = speed.coerceIn(-0.012f, 0.012f) * 16
                        gliding = scope.launch { animate(begin, 0f, animationSpec = tween(700)) { v, _ -> camera.orbit = camera.orbit.turned(v, 0f) } }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val body = mesh
        if (body != null && !failed && !AvatarDrawing.plain) {
            AndroidView(
                factory = { MuscleTexture(it, body, { ready = true }, { failed = true }) },
                modifier = Modifier.fillMaxSize(),
                update = { it.show(scene) },
            )
        }
        if (!ready || failed) MuscleMap(camera.behind, tints, Modifier.fillMaxSize(), onMuscle)
    }
}

/** Radians for a finger that crosses the height of the picture. */
private const val TURN = 4.2f

private class MuscleTexture(context: Context, private val mesh: MuscleMesh, private val onReady: () -> Unit, private val onFailed: () -> Unit) :
    TextureView(context), TextureView.SurfaceTextureListener {
    private var gl: MuscleGl? = null
    private var scene = MuscleScene()
    private val main = Handler(Looper.getMainLooper())
    private val since = SystemClock.elapsedRealtime()

    init { isOpaque = false; surfaceTextureListener = this }

    fun show(s: MuscleScene) { scene = s; gl?.show(s) }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        gl = MuscleGl(
            context.assets, mesh,
            { Log.i("Muscle3D", "Muscles visible after ${SystemClock.elapsedRealtime() - since} ms"); main.post(onReady) },
            { Log.w("Muscle3D", "The flat body stays: $it"); main.post(onFailed) },
        ).also { it.show(scene); it.attach(surface, width, height) }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) { gl?.resize(width, height) }

    /** False: the texture is given back by the thread that draws on it, when it is done. */
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        val g = gl ?: return true
        gl = null
        g.detach { surface.release() }
        return false
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
}
