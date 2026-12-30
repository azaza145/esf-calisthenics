package com.esf.calisthenics.hub

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.Backdrop
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.EsfThemeState
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.Yard
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.growth.YearSeason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val STEP = 15

private fun clock(minutes: Int) = "${(minutes / 60).toString().padStart(2, '0')}:${(minutes % 60).toString().padStart(2, '0')}"

/** The light at this hour, in two words. */
private fun hourWord(s: YearSeason, minutes: Int): String {
    val height = s.sunHeight(minutes)
    val morning = s.dayShare(minutes) < 0.5f
    return when {
        height < -9 -> "Night"
        height < -2 -> if (morning) "First light" else "Blue hour"
        height < 4 -> if (morning) "Sunrise" else "Sunset"
        height < 16 -> if (morning) "Early light" else "Golden hour"
        else -> "Daylight"
    }
}

/** The yard as it is now, and a look at its other seasons and hours. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YardPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val today = Yard.season()
    // Null: as it is now.
    var season by rememberSaveable { mutableStateOf<YearSeason?>(null) }
    var hour by rememberSaveable { mutableStateOf<Int?>(null) }
    val s = season ?: today
    val minutes = hour ?: (Yard.minutes() / 5 * 5)
    var size by remember { mutableStateOf(IntSize.Zero) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(size, s, minutes) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        // While the finger moves, only the places where it rests are painted.
        if (picture != null) delay(90)
        picture = withContext(Dispatchers.Default) { Yard.picture(size.width, size.height, s, minutes).asImageBitmap() }
    }
    Screen("The Yard", "One place, every season", onBack) {
        Box(
            Modifier.fillMaxWidth().height(shareOfHeight(0.56f, 230.dp, 720.dp)).clip(RoundedCornerShape(24.dp)).background(EsfColors.Surface).onSizeChanged { size = it }
                .semantics { contentDescription = "A park with pull-up bars, parallel bars and a bench under a tree. ${s.title}, ${clock(minutes)}, ${hourWord(s, minutes).lowercase()}." },
        ) {
            Crossfade(picture, animationSpec = if (LocalReducedMotion.current) snap() else tween(450), label = "yard") { p ->
                if (p != null) Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Painting the yard", color = EsfColors.TextMuted) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
            YearSeason.entries.forEach { x -> FilterChip(x == s, { season = x }, label = { Text(if (x == today) "${x.title}, now" else x.title) }) }
        }
        Text("${clock(minutes)} · ${hourWord(s, minutes)}", fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 23.sp, color = EsfColors.OnBackground, modifier = Modifier.padding(top = 8.dp))
        Slider(
            minutes / STEP.toFloat(), { hour = it.roundToInt() * STEP }, valueRange = 0f..(24 * 60 / STEP - 1).toFloat(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = "Hour of the day"; stateDescription = clock(minutes) },
        )
        if (season != null || hour != null) OutlinedButton({ season = null; hour = null }, Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 50.dp)) { Text("Back to now") }
        if (EsfThemeState.backdrop == Backdrop.YARD) {
            Text("The yard is behind your pages.", color = EsfColors.Accent, fontWeight = FontWeight.Bold)
            OutlinedButton({ EsfThemeState.save(context, Backdrop.HALL) }, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 50.dp)) { Text("Go back to the great hall") }
        } else Button({ EsfThemeState.save(context, Backdrop.YARD) }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Use it behind my pages", fontWeight = FontWeight.Bold) }
        Text(
            "Same bars, same trees, all year. Behind your pages it follows the clock and the time zone of your phone, never your position. It is a painting: it doesn't know your real weather.",
            color = EsfColors.TextMuted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 12.dp),
        )
    }
}
