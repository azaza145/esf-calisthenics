package com.esf.calisthenics.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.story.Achievement
import com.esf.calisthenics.core.domain.story.Achievements
import com.esf.calisthenics.core.model.Athlete
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the athlete did that is worth a card. One tap shows the card, one more shares it. */
@Composable
fun AchievementsScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val all = remember(athlete) { Achievements.of(athlete) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = all.firstOrNull { it.id == open }
    BackHandler(enabled = shown != null) { open = null }
    if (shown != null) return Card(athlete, shown) { open = null }
    Screen("Your achievements", "${all.size} to show", onBack) {
        if (all.isEmpty()) Text("Your first workout, skill or personal best will be here, with a card to share.", color = EsfColors.TextMuted)
        else Text("Choose one to see its card. Nothing leaves your phone until you share it.", color = EsfColors.TextMuted)
        Spacer(Modifier.height(8.dp))
        all.forEach { x ->
            HubTile(if (x.kind == Achievement.Kind.TRAININGS) x.title else "${x.title} · ${x.number}", listOfNotNull(x.kind.label, x.atMillis?.takeIf { it > 0 }?.let(PassportCard::day)).joinToString(" · "), EsfColors.Accent) { open = x.id }
        }
    }
}

@Composable
private fun Card(athlete: Athlete, x: Achievement, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val picture by produceState<android.graphics.Bitmap?>(null, athlete, x) { value = withContext(Dispatchers.Default) { AchievementCard.render(athlete, x) } }
    Screen(x.title, x.kind.label, onBack) {
        Box(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().aspectRatio(AchievementCard.WIDTH.toFloat() / AchievementCard.HEIGHT).align(Alignment.CenterHorizontally)
                .semantics { contentDescription = "Card: ${x.kind.label}, ${x.title}, ${x.number}, ${x.detail}. ${x.proof}." },
        ) { picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) } }
        Button(
            onClick = {
                val done = picture ?: return@Button
                busy = true
                scope.launch {
                    val uri = withContext(Dispatchers.Default) { ShareCard.save(context, done, "esf_achievement.png") }
                    ShareCard.share(context, uri, "image/png", AchievementCard.words(x))
                    busy = false
                }
            },
            enabled = picture != null && !busy, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 50.dp),
        ) { Text("Share this card", fontWeight = FontWeight.Bold) }
        Text("It shows your athlete name, level, passport number, the day and how it was counted. Never your photo, age or weight.", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
