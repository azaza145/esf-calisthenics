package com.esf.calisthenics.core.avatar3d

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.avatar.AvatarDrawing
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.designsystem.challenge.MoveGuideLoop
import com.esf.calisthenics.core.domain.avatar.MoveMotion
import com.esf.calisthenics.core.domain.companion.Kairo
import com.esf.calisthenics.core.domain.companion.KairoSet
import com.esf.calisthenics.core.domain.companion.Light
import com.esf.calisthenics.core.domain.training.MoveGuides
import kotlinx.coroutines.delay

/** The Loft in the light of the hour. */
fun loft(light: Light): Room = when (light) {
    Light.DAWN -> Room(wall = Color(0xFF6B4A44), floor = Color(0xFF5A4334), window = Color(0xFFFFC9A0))
    Light.DAY -> Room(wall = Color(0xFF7A5B50), floor = Color(0xFF6B5240), window = Color(0xFFDDEBFF))
    Light.EVENING -> Room(wall = Color(0xFF54342E), floor = Color(0xFF47311F), window = Color(0xFFFF9A55))
    Light.NIGHT -> Room(wall = Color(0xFF2C2A3A), floor = Color(0xFF2A2228), window = Color(0xFF2E4A7D))
}

/**
 * Kairo in his room. With a [set] he does it at his own pace, and the number on the screen counts the same reps his body
 * does; then he stands and rests for [breakMillis] and starts again (null: he does it once). Without a set he just stands there.
 *
 * His drawn figure or his portrait stands in until the 3D is ready, and on phones without it. His clock starts only when
 * he can be seen: nothing should move while the 3D is getting ready.
 */
@Composable
fun KairoStage(set: KairoSet?, light: Light, modifier: Modifier = Modifier, breakMillis: Long? = 9_000L) {
    val context = LocalContext.current
    val still = LocalReducedMotion.current
    val supported = remember { !AvatarDrawing.plain && Avatar3D.isSupported(context) }
    var prepared by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    val page = LocalLifecycleOwner.current.lifecycle
    val body = remember { Avatar3D.training(Kairo.spec) }
    if (supported) LaunchedEffect(Unit) {
        Avatar3D.open(context, page, listOf(body))
        prepared = true
    }
    val guide = remember(set) { set?.let { MoveGuides.of(it.exercise.id) } }
    val performs = set != null && MoveMotion.canShow(set.exercise.id)
    // Everything he does comes from one clock: the body, the number and the breaks.
    val place = remember(set) { mutableIntStateOf(0) }
    var done by remember(set) { mutableIntStateOf(0) }
    var resting by remember(set) { mutableStateOf(false) }
    val ready = visible || !supported
    if (set != null && ready && !still) LaunchedEffect(set, breakMillis) {
        while (true) {
            resting = false; done = 0; place.intValue = 0
            val from = withFrameMillis { it }
            while (true) {
                val m = set.at(withFrameMillis { it } - from)
                place.intValue = m.loop; done = m.done
                if (m.over) break
            }
            delay(1_200)  // the last number stays for a moment
            resting = true
            delay(breakMillis ?: break)
        }
    }
    val works = set != null && !resting
    Box(
        modifier.background(loft(light).wall).clearAndSetSemantics {
            contentDescription = if (set == null) "Kairo in The Loft" else "Kairo shows ${set.exercise.name}, ${set.amount} ${set.exercise.unit.short}"
        },
    ) {
        if (prepared) Avatar3DView(
            body, Modifier.fillMaxSize(), background = loft(light).wall, onVisible = { visible = true },
            move = set?.exercise?.id?.takeIf { performs && works }, clock = { place.intValue }, room = remember(light) { loft(light) },
        )
        // The drawn figure for the few movements his 3D body can't do, and wherever there is no 3D.
        val drawn = guide != null && works && !(visible && performs)
        AnimatedVisibility(drawn, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
            if (guide != null) MoveGuideLoop(guide, set?.exercise?.name.orEmpty(), Modifier.fillMaxSize(), clock = { place.intValue })
        }
        if (!visible && !drawn) Portrait(Modifier.align(Alignment.Center).fillMaxHeight(0.62f))
        if (set != null && works && !still) LineText(
            if (set.timed) "$done s" else "$done",
            Modifier.align(Alignment.BottomStart).padding(12.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 14.dp, vertical = 4.dp),
            color = Color(0xFFC6FF3D), fontSize = cappedSp(34f, 1.2f), fontWeight = FontWeight.Black,
        )
    }
}

/** His face, for cards and wherever his body can't be shown. */
@Composable
fun Portrait(modifier: Modifier = Modifier) {
    val face = kairoPicture("face") ?: return
    Image(face, "Doc Kairo", modifier.clip(CircleShape))
}

@Composable
fun kairoPicture(name: String): ImageBitmap? {
    val context = LocalContext.current
    return remember(name) {
        runCatching { context.assets.open("kairo/$name.webp").use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap() }.getOrNull()
    }
}
