package com.esf.calisthenics.core.avatar3d

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.esf.calisthenics.core.designsystem.avatar.AvatarDrawing
import com.esf.calisthenics.core.designsystem.challenge.MoveGuideLoop
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.avatar.MoveMotion
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.Exercise

/**
 * The athlete performs [exercise] in 3D, on a loop. Drag to look from another side.
 *
 * The drawn figure stands in where the phone can't show 3D, for the few movements the 3D body can't do yet, and until
 * the first 3D picture is ready. Give this a place that lasts from one exercise to the next: then the athlete stays and
 * only the movement changes. Shows nothing for an exercise without a guide.
 */
@Composable
fun MoveDemo(athlete: AvatarSpec?, exercise: Exercise, modifier: Modifier = Modifier) {
    val guide = remember(exercise.id) { MoveGuides.of(exercise.id) } ?: return
    val context = LocalContext.current
    val supported = remember { !AvatarDrawing.plain && Avatar3D.isSupported(context) }
    val in3D = supported && athlete != null
    val performs = in3D && MoveMotion.canShow(exercise.id)
    var prepared by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    val page = LocalLifecycleOwner.current.lifecycle
    if (in3D) LaunchedEffect(Unit) {
        Avatar3D.open(context, page, listOf(Avatar3D.training(athlete!!)))
        prepared = true
    }
    Box(
        modifier.clip(RoundedCornerShape(20.dp))
            .clearAndSetSemantics { contentDescription = "How to do ${exercise.name}. ${guide.view}." },
    ) {
        // Stays behind the drawn figure while a movement can't be shown in 3D, so that the next one starts at once.
        if (athlete != null && prepared) {
            Avatar3DView(athlete, Modifier.fillMaxSize(), move = exercise.id, onVisible = { visible = true })
        }
        AnimatedVisibility(!performs || !visible, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
            MoveGuideLoop(guide, exercise.name, Modifier.fillMaxSize())
        }
    }
}
