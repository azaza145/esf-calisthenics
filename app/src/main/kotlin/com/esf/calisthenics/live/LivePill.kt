package com.esf.calisthenics.live

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.designsystem.rememberTicker
import com.esf.calisthenics.core.domain.training.SessionSteps
import com.esf.calisthenics.core.model.OpenSession
import kotlinx.coroutines.launch

/**
 * The workout under way, at the top of every other page: the time and the exercise. A tap opens it, with the button for the
 * next step and the way back to the workout.
 */
@Composable
fun LivePill(c: AppContainer, open: OpenSession, onOpen: () -> Unit) {
    val line = remember(open) { SessionSteps.line(open.circuit, open.run) }
    var big by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val t = rememberTicker(c.clock::nowMillis)
    val rest = line.restUntil
    val time = if (rest != null) formatClock((rest - t + 999) / 1000) else formatClock(((open.run.endedAt ?: t) - open.run.startedAt) / 1000)
    Box(Modifier.fillMaxWidth().background(EsfColors.Background).padding(horizontal = 16.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(EsfColors.SurfaceHigh)
                .then(if (LocalReducedMotion.current) Modifier else Modifier.animateContentSize()),
        ) {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = if (big) "Make it small" else "Show your workout") { big = !big }.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.FitnessCenter, contentDescription = "Workout under way", tint = EsfColors.Accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(line.title, Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = if (big) 2 else 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(10.dp))
                Text(time, color = EsfColors.Accent, fontWeight = FontWeight.Black, fontSize = if (big) 22.sp else 16.sp, lineHeight = 26.sp, maxLines = 1, softWrap = false)
            }
            if (big) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                Text(line.detail, color = EsfColors.TextMuted, fontSize = 14.sp)
                ProgressBar(line.progress, Modifier.padding(vertical = 10.dp), brush = SolidColor(EsfColors.Accent), height = 6.dp)
                line.step?.let { step ->
                    Button(onClick = { scope.launch { c.sessions.step(step, SessionSteps.stamp(open.run)) } }, modifier = Modifier.fillMaxWidth()) {
                        Text(line.button, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                OutlinedButton(onClick = { big = false; onOpen() }, modifier = Modifier.fillMaxWidth()) { Text("Open the workout") }
                LockScreenOffer(c)
            } else ProgressBar(line.progress, Modifier.padding(horizontal = 16.dp), brush = SolidColor(EsfColors.Accent), height = 3.dp)
            if (!big) Spacer(Modifier.height(5.dp))
        }
    }
}

/** Android 13 and later ask before the first notification. Asked here once, where its use can be seen. */
@Composable
private fun LockScreenOffer(c: AppContainer) {
    var hidden by remember { mutableStateOf(Build.VERSION.SDK_INT < 33 || c.outside.asked || c.outside.allowed || !c.outside.onLockScreen) }
    val ask = rememberLockScreenQuestion(c) { hidden = true }
    if (!hidden) TextButton(onClick = { c.outside.asked = true; ask() }, modifier = Modifier.fillMaxWidth()) { Text("Show it on the lock screen too") }
}

/** Asks for the notifications where Android wants it, then shows the workout on the lock screen. */
@Composable
internal fun rememberLockScreenQuestion(c: AppContainer, onAnswer: (Boolean) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        scope.launch { c.outside.refresh() }
        onAnswer(yes)
    }
    return { if (Build.VERSION.SDK_INT >= 33 && !c.outside.allowed) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else onAnswer(c.outside.allowed) }
}
