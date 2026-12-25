package com.esf.calisthenics.hub

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.BuildConfig
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.appear
import com.esf.calisthenics.core.designsystem.sink
import com.esf.calisthenics.core.designsystem.EsfThemeState
import com.esf.calisthenics.core.designsystem.ProgressBar
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.StatTile
import com.esf.calisthenics.core.designsystem.avatar.ProfilePicture
import com.esf.calisthenics.core.designsystem.formatClock
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.growth.ChallengeLink
import com.esf.calisthenics.core.domain.growth.CosmeticKind
import com.esf.calisthenics.core.domain.growth.Cosmetics
import com.esf.calisthenics.core.domain.growth.LevelRoad
import com.esf.calisthenics.core.domain.growth.Crews
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Entitlements
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.growth.ProFeature
import com.esf.calisthenics.core.domain.growth.RewardedVideo
import com.esf.calisthenics.core.domain.growth.Season
import com.esf.calisthenics.core.domain.growth.StreakGuard
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.domain.usecase.Verification
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CrewMember
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.WorkoutRecord
import com.esf.calisthenics.money.Products
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** The pages behind the four tabs. [ofToday] and [ofCompete] say which tab they light up; the others belong to Me. */
object HubRoutes {
    const val PRO = "hub_pro"
    const val SHOP = "hub_shop"
    const val SEASON = "hub_season"
    const val CREW = "hub_crew"
    const val WEEKLY = "hub_weekly"
    const val EVENTS = "hub_events"
    const val NEAR = "hub_near"
    const val MAP = "hub_map"
    const val RECORD = "hub_record"
    const val SETTINGS = "hub_settings"
    const val QUEST = "hub_quest"
    const val CASE = "hub_case"
    const val GATES = "hub_gates"
    const val SQUAD = "hub_squad"
    const val MY_CASE = "hub_my_case"
    const val PROFILE = "hub_profile"
    const val LEVELS = "hub_levels"
    const val PASSPORT = "hub_passport"
    const val PHOTO = "hub_photo"
    const val PAUSE = "hub_pause"
    const val ADVENTURE = "hub_adventure"
    const val BATTLES = "hub_battles"
    const val SHARE = "hub_share"
    val ofToday = setOf(ADVENTURE, CASE, GATES, MY_CASE, PAUSE, QUEST, SQUAD)
    val ofCompete = setOf(BATTLES, CREW, EVENTS, MAP, NEAR, WEEKLY)
}

@Composable
internal fun growthOf(c: AppContainer): GrowthState = c.growth.growth.collectAsState(GrowthState()).value

@Composable
internal fun athleteOf(c: AppContainer): Athlete? = c.observeAthlete().collectAsState(null).value

@Composable
internal fun Screen(title: String, kicker: String, onBack: (() -> Unit)?, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        if (onBack != null) TextButton(onClick = onBack, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("← Back", color = EsfColors.Cyan) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(kicker.uppercase(), style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
                Text(title, fontSize = 28.sp, lineHeight = 33.sp, fontWeight = FontWeight.Black, color = EsfColors.OnBackground)
            }
            action()
        }
        Spacer(Modifier.height(12.dp))
        content()
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
internal fun Pill(text: String, color: Color) {
    Text(
        text, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** Me: who the athlete is, and five ways on. What is needed less often stands one tap further, on the page it belongs to. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MeScreen(c: AppContainer, go: (String) -> Unit, onEditLook: () -> Unit, onAthlete: () -> Unit, onVerify: () -> Unit, onRetest: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val g = growthOf(c)
    val now = c.clock.nowMillis()
    val pro = Entitlements.isPro(g, now)
    val spec = remember(athlete) { AvatarEngine.forAthlete(athlete) }

    Screen(
        "Me", if (pro && c.money.selling) "ESF Pro" else "Your athlete", null,
        action = { TextButton(onClick = { go(HubRoutes.SETTINGS) }) { Text("Settings", fontWeight = FontWeight.Bold) } },
    ) {
        val profile = remember(athlete, g) { com.esf.calisthenics.core.domain.story.EliteProfiles.of(athlete, g, now / DAY_MS) }
        EsfCard(brush = Brush.verticalGradient(listOf(EsfColors.SurfaceHigh, EsfColors.Surface))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfilePicture(
                    spec, profile.personality.drive, Modifier.width(if (LocalConfiguration.current.screenWidthDp < 360) 92.dp else 130.dp).clickable(onClickLabel = "See your athlete in 3D", onClick = onAthlete), profile.elite, profile.inventor,
                    bestSkill(athlete)?.let { com.esf.calisthenics.core.domain.skills.SkillPictograms.forSkill(it.id) }, auraOf(g), profilePhoto(c, athlete),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(athlete.name, fontWeight = FontWeight.Black, fontSize = 22.sp, lineHeight = 26.sp)
                    LineText(athlete.tier.displayName, fontSize = 16.sp, color = EsfColors.TextMuted)
                    Text("Level ${LevelRoad.level(athlete)}", color = EsfColors.Accent, fontWeight = FontWeight.Bold)
                    LineText("Elo ${athlete.rating}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onAthlete, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("See in 3D") }
                }
            }
            Spacer(Modifier.height(12.dp))
            // Under each other when the text is very large; a longer word gets a wider button.
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Edit look" to onEditLook, "Passport" to { go(HubRoutes.PASSPORT) }, "Share" to { go(HubRoutes.SHARE) }).forEach { (label, open) ->
                    OutlinedButton(onClick = open, modifier = Modifier.weight(label.length + 4f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)) { LineText(label, fontSize = 14.sp) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        HubTile("My progress", "Training style, badges, last workouts", EsfColors.Cyan, Modifier.appear(0)) { go(HubRoutes.PROFILE) }
        val rewards = LevelRoad.ready(athlete, g).size
        HubTile("Level and rewards", if (rewards > 0) "$rewards reward${if (rewards == 1) "" else "s"} to collect" else "${LevelRoad.stage(athlete).name}. Higher levels ask more and give more", EsfColors.Accent, Modifier.appear(1)) { go(HubRoutes.LEVELS) }
        val sxp = Season.xp(athlete, now)
        HubTile("Season", "Level ${Season.level(sxp)} of ${Season.LEVELS} · ${Season.daysLeft(now)} days left", EsfColors.Sakura, Modifier.appear(2)) { go(HubRoutes.SEASON) }
        HubTile("Shop", "Auras, frames and titles · 💎 ${g.gems} gems", EsfColors.Gold, Modifier.appear(3)) { go(HubRoutes.SHOP) }
        LevelCheckTile(athlete, now, onVerify, onRetest)
        if (!pro && c.money.selling) HubTile("★ ESF Pro: 7 days free", "Unlimited verified tests, AI coach plans, analytics, Pro season, record attempts", EsfColors.Gold) { go(HubRoutes.PRO) }
    }
}

/** Me, Share: the card as a picture or as a short video. */
@Composable
fun ShareScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val g = growthOf(c)
    val now = c.clock.nowMillis()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    val card by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, athlete, g) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ShareCard.render(ShareCard.Info(athlete, g, now), story = false) }
    }
    Screen("Share my card", "Your athlete", onBack) {
        Text("Send your athlete card as a picture or a short video.", color = EsfColors.TextMuted)
        Spacer(Modifier.height(12.dp))
        PreviewBitmap(card)
        Spacer(Modifier.height(12.dp))
        Column {
            Button(onClick = {
                busy = "card"
                scope.launch {
                    val info = ShareCard.Info(athlete, g, now)
                    val uri = ShareCard.save(context, ShareCard.render(info, story = false), "esf_card.png")
                    c.growth.update { it.copy(sentChallenges = it.sentChallenges + 1) }
                    ShareCard.share(context, uri, "image/png", ShareCard.shareText(info))
                    busy = null
                }
            }, enabled = busy == null, modifier = Modifier.fillMaxWidth()) { Text(if (busy == "card") "…" else "Share the picture") }
            OutlinedButton(onClick = {
                busy = "clip"
                scope.launch {
                    val info = ShareCard.Info(athlete, g, now)
                    val png = java.io.File(java.io.File(context.cacheDir, "share").apply { mkdirs() }, "esf_story.png")
                    png.outputStream().use { ShareCard.render(info, story = true).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    @androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
                    val uri = ShareClip.make(context, png)
                    if (uri != null) ShareCard.share(context, uri, "video/mp4", ShareCard.shareText(info))
                    else toast = "This phone couldn't make the video; sharing the image instead."
                    if (uri == null) ShareCard.share(context, ShareCard.save(context, ShareCard.render(info, true), "esf_story_card.png"), "image/png", ShareCard.shareText(info))
                    busy = null
                }
            }, enabled = busy == null, modifier = Modifier.fillMaxWidth()) { Text(if (busy == "clip") "Making video…" else "Share a video") }
        }
        toast?.let { Text(it, color = EsfColors.Sakura, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** Proving the level, testing it again after four weeks, or how long until then. */
@Composable
internal fun LevelCheckTile(a: Athlete, now: Long, onVerify: () -> Unit, onRetest: (() -> Unit)?) {
    val next = Verification.nextAllowedAtMillis(a)
    when {
        !a.verified -> {
            HubTile("Check my level", "7 tests, counted live, about 25 min. They open the ranking and the duels.", EsfColors.Win, onVerify)
            if (onRetest != null) TextButton(onClick = onRetest) { Text("Answer the 7 level questions again") }
        }
        Verification.canVerify(a, now) -> HubTile("Check my level again", "Test yourself and move up", EsfColors.Win, onVerify)
        next != null -> Text(
            "Next level check in ${(next - now + DAY_MS - 1) / DAY_MS} days", color = EsfColors.TextMuted, fontSize = 13.sp,
            modifier = Modifier.padding(vertical = 6.dp),
        )
    }
}

@Composable
internal fun LastWorkout(w: WorkoutRecord) {
    val delta = w.ratingAfter - w.ratingBefore
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(w.circuitName, fontWeight = FontWeight.SemiBold)
            Text(
                "${(w.effective * 100).toInt()}% effective" + (if (w.elapsedSeconds > 0) " · ${formatClock(w.elapsedSeconds.toLong())}" else "") +
                    (if (w.suspicious) " · flagged: too fast" else ""),
                fontSize = 13.sp, color = if (w.suspicious) EsfColors.Loss else EsfColors.TextMuted,
            )
        }
        Text("+${w.xpGained} XP", color = EsfColors.Accent)
        if (delta != 0) Text("  ${if (delta > 0) "+" else ""}$delta Elo", color = if (delta > 0) EsfColors.Win else EsfColors.Loss, fontWeight = FontWeight.Bold)
    }
}

/** Compete, Friends: a challenge that just arrived, this week's challenge, the crew, own events and places nearby. */
@Composable
fun FriendsScreen(c: AppContainer, go: (String) -> Unit) {
    val g = growthOf(c)
    val now = c.clock.nowMillis()
    val me = athleteOf(c) ?: return
    val context = LocalContext.current
    val incoming by c.incomingChallenge.collectAsState()
    Screen("Friends and events", "Together", null) {
        incoming?.let { p ->
            EsfCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), brush = Brush.linearGradient(listOf(EsfColors.Sakura.copy(alpha = 0.35f), EsfColors.Surface))) {
                Text("⚔ ${p.from} challenged you!", fontWeight = FontWeight.Black, fontSize = 18.sp)
                Text("${Weekly.forWeek(Weekly.current(now).week).takeIf { it.id == p.challengeId }?.title ?: p.challengeId}: beat ${p.score}. Their Elo: ${p.elo}.", color = EsfColors.TextMuted)
                Row {
                    Button(onClick = { c.incomingChallenge.value = null; go(HubRoutes.WEEKLY) }) { Text("Accept") }
                    TextButton(onClick = { c.incomingChallenge.value = null }) { Text("Later") }
                }
            }
        }
        val wk = Weekly.current(now)
        HubTile("⚡ ${wk.title}", "${wk.rule}. Ends in ${Weekly.endsInDays(now)} d · your best: ${g.weekly[wk.week]?.let { "$it ${wk.unit}" } ?: "—"}", EsfColors.Cyan) { go(HubRoutes.WEEKLY) }
        val best = g.weekly[wk.week] ?: 0
        HubTile("⚔ Challenge a friend", if (best > 0) "Send your $best ${wk.unit}. They try to beat it" else "Do this week's challenge first, then send your score", EsfColors.Sakura) {
            if (best > 0) sendChallenge(context, me, wk, best) else go(HubRoutes.WEEKLY)
        }
        HubTile("👥 ${g.crew?.name ?: "Start a crew"}", g.crew?.let { "Code ${it.code} · ${it.members.size} members · crew score ${Crews.score(it)}" } ?: "Train with friends, share a code, compare weekly scores", EsfColors.Win) { go(HubRoutes.CREW) }
        HubTile("🏟 Your events", g.ownEvents.firstOrNull()?.let { "${it.name} · ${timeLeft(it, now)}" } ?: "Create an event, invite friends, and keep your own ranking", EsfColors.Cyan) { go(HubRoutes.EVENTS) }
        HubTile("📍 Near you", if (g.spots.isEmpty()) "Find workout parks, groups and competitions" else "${g.spots.size} saved spot${if (g.spots.size == 1) "" else "s"} · parks, groups, competitions", EsfColors.Win) { go(HubRoutes.NEAR) }
        if (g.inbox.isNotEmpty()) {
            SectionHeader("Challenges received")
            g.inbox.take(3).forEach { inv -> HubTile("⚔ ${inv.from} · ${inv.score}", "Elo ${inv.elo} · ${inv.tier.displayName}${if (inv.beaten) " · beaten ✓" else ""}", EsfColors.Sakura) { go(HubRoutes.WEEKLY) } }
        }
    }
}

/** This week's best as a message with a link that opens the app of the friend. */
private fun sendChallenge(context: Context, me: Athlete, wk: Weekly.Challenge, best: Int) {
    val link = ChallengeLink.build(ChallengeLink.Payload(me.name, me.rating, me.tier, wk.id, best))
    val text = "I did $best ${wk.unit} in ${wk.title} on ESF Calisthenics. Can you beat it? $link"
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Challenge a friend"))
}

/** Compete, Ranking: the weekly tournaments and the level check. */
@Composable
fun RankingMore(c: AppContainer, onTournaments: () -> Unit, onVerify: () -> Unit) {
    HubTile("🏆 Tournaments", "Eight athletes of your level, new every week", EsfColors.Gold, onTournaments)
    val a = athleteOf(c) ?: return
    // The seven questions are only for athletes without a checked level, who can't see the ranking.
    LevelCheckTile(a, c.clock.nowMillis(), onVerify, onRetest = null)
}

/** Compete, Records: the way to an official attempt. */
@Composable
fun RecordAttemptTile(c: AppContainer, go: (String) -> Unit) {
    val open = !c.money.selling || Entitlements.isPro(growthOf(c), c.clock.nowMillis())
    HubTile("🏆 Official Record Attempt", "Uncut video, visible timer, witnesses and timekeeper → evidence pack" + if (open) "" else " (Pro)", EsfColors.Accent) { go(if (open) HubRoutes.RECORD else HubRoutes.PRO) }
}

@Composable
internal fun HubTile(title: String, sub: String, accent: Color, onClick: () -> Unit) = HubTile(title, sub, accent, Modifier, onClick)

@Composable
internal fun HubTile(title: String, sub: String, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        modifier.fillMaxWidth().padding(vertical = 4.dp).sink(source).clip(RoundedCornerShape(18.dp)).background(EsfColors.Surface)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp)).clickable(source, androidx.compose.foundation.LocalIndication.current, onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, color = EsfColors.OnBackground)
            Text(sub, color = EsfColors.TextMuted, fontSize = 13.sp)
        }
        Text("›", fontSize = 22.sp, lineHeight = 26.sp, color = accent, modifier = Modifier.padding(start = 10.dp))
    }
}

/** Honest paywall: clear price, trial terms, restore, and what stays free. */
@Composable
fun ProScreen(c: AppContainer, onBack: () -> Unit) {
    val g = growthOf(c)
    val offers by c.money.store.offers.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { c.money.store.connect() }
    val now = c.clock.nowMillis()
    val pro = Entitlements.isPro(g, now)
    val subs = offers.filter { it.productId == Products.PRO }
    var pick by remember(subs) { mutableStateOf(subs.firstOrNull { it.plan == Products.PLAN_YEARLY } ?: subs.firstOrNull()) }

    Screen("ESF Pro", "Train like a legend", onBack) {
        if (pro) {
            EsfCard(brush = Brush.linearGradient(listOf(EsfColors.Gold.copy(alpha = 0.3f), EsfColors.Surface))) {
                Text("You're Pro ★", fontWeight = FontWeight.Black, fontSize = 22.sp, lineHeight = 26.sp)
                Text(g.pro?.let { p -> (if (p.trial) "Free trial" else "Active") + (p.expiresAtMillis?.let { " · renews or ends ${java.text.DateFormat.getDateInstance().format(java.util.Date(it))}" } ?: "") } ?: "", color = EsfColors.TextMuted)
            }
        }
        ProFeature.entries.forEach { f ->
            Row(Modifier.padding(vertical = 6.dp)) {
                Text("✓", color = EsfColors.Accent, fontWeight = FontWeight.Black, modifier = Modifier.width(24.dp))
                Column { Text(f.title, fontWeight = FontWeight.Bold); Text(f.detail, color = EsfColors.TextMuted, fontSize = 13.sp) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Always free: training, the 7-test assessment, Elo ranking, events, skills, weekly challenge, crews and the free season track. Pro never changes your scores.", color = EsfColors.TextMuted, fontSize = 13.sp)
        if (!pro) {
            SectionHeader("Choose a plan")
            subs.forEach { o ->
                val sel = o == pick
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp))
                        .border(if (sel) 2.dp else 1.dp, if (sel) EsfColors.Accent else EsfColors.OnBackground.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
                        .clickable { pick = o }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(if (o.plan == Products.PLAN_YEARLY) "Yearly" else "Monthly", fontWeight = FontWeight.Bold)
                        Text(if (o.trialDays > 0) "${o.trialDays} days free, then ${o.price}" else o.price, color = EsfColors.TextMuted, fontSize = 13.sp)
                    }
                    if (o.plan == Products.PLAN_YEARLY) Pill("Save 50%", EsfColors.Gold)
                }
            }
            if (subs.isEmpty()) Text("Plans are loading from ${c.money.store.name}…", color = EsfColors.TextMuted)
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { val act = context.findActivity() ?: return@Button; val o = pick ?: return@Button; scope.launch { msg = c.money.buy(act, o) } },
                enabled = pick != null, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
            ) { Text(pick?.let { if (it.trialDays > 0) "Start ${it.trialDays}-day free trial" else "Subscribe" } ?: "Subscribe", fontWeight = FontWeight.Bold) }
            Text(
                "Cancel anytime in Google Play → Subscriptions. If you cancel during the trial you won't be charged. " +
                    "Subscriptions renew automatically at the price shown until cancelled.",
                fontSize = 12.sp, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 8.dp),
            )
        }
        TextButton(onClick = { scope.launch { msg = c.money.restore() } }) { Text("Restore purchases", color = EsfColors.Cyan) }
        msg?.let { Text(it, color = EsfColors.Accent, fontWeight = FontWeight.Bold) }
        Text("Store: ${c.money.store.name}", fontSize = 11.sp, color = EsfColors.TextMuted)
    }
}

@Composable
fun ShopScreen(c: AppContainer, onBack: () -> Unit) {
    val g = growthOf(c)
    val discount = athleteOf(c)?.let { LevelRoad.stage(it).discountPercent } ?: 0
    val offers by c.money.store.offers.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { c.money.store.connect() }
    val now = c.clock.nowMillis()
    val pro = Entitlements.isPro(g, now)
    Screen("Shop", "💎 ${g.gems} gems", onBack) {
        Text("Cosmetics only: they change how your anime athlete and card look, never your reps, scores or Elo.", color = EsfColors.TextMuted, fontSize = 13.sp)
        if (discount > 0) Text("Your level gives you $discount% off gem prices.", color = EsfColors.Gold, fontSize = 13.sp)
        msg?.let { Text(it, color = EsfColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
        if (c.money.ads.enabled && RewardedVideo.canOffer(g, now / DAY_MS, now, inSession = false)) {
            EsfCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("🎬 Watch a short video (optional)", fontWeight = FontWeight.Bold)
                Text("${RewardedVideo.left(g, now / DAY_MS)} left today. Never during workouts or tests.", color = EsfColors.TextMuted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    RewardedVideo.Reward.entries.forEach { r ->
                        OutlinedButton(onClick = {
                            val act = context.findActivity() ?: return@OutlinedButton
                            scope.launch { msg = c.money.watch(act, r) }
                        }) { Text(r.label) }
                    }
                }
            }
        }
        CosmeticKind.entries.forEach { kind ->
            SectionHeader(when (kind) { CosmeticKind.AURA -> "Auras"; CosmeticKind.FRAME -> "Card frames"; CosmeticKind.TITLE -> "Titles" })
            Cosmetics.all.filter { it.kind == kind }.forEach { item ->
                val owned = item.id in g.owned
                val equipped = item.id == g.equippedAura || item.id == g.equippedFrame
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(item.argb.toInt()), Color(item.argb.toInt()).copy(alpha = 0.2f)))))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, fontWeight = FontWeight.Bold)
                        Text(when { owned -> "Owned"; item.proOnly -> if (c.money.selling) "Pro season reward" else "Season reward"; item.level != null -> "Level ${item.level} reward"; else -> "💎 ${Cosmetics.price(item, discount)}" }, color = EsfColors.TextMuted, fontSize = 13.sp)
                    }
                    when {
                        owned && kind != CosmeticKind.TITLE -> TextButton(onClick = { scope.launch { c.growth.update { Cosmetics.equip(it, item) } } }, enabled = !equipped) { Text(if (equipped) "Equipped" else "Equip") }
                        owned || item.level != null || item.proOnly -> Unit
                        else -> OutlinedButton(onClick = {
                            scope.launch {
                                var ok = false
                                c.growth.update { cur -> Cosmetics.buy(cur, item, pro, discount)?.also { ok = true } ?: cur }
                                msg = if (ok) "${item.name} unlocked!" else "Not enough gems yet."
                            }
                        }) { Text("Get") }
                    }
                }
            }
        }
        if (c.money.selling) SectionHeader("Packs (one-time)")
        if (c.money.selling) Cosmetics.packs.forEach { p ->
            val price = offers.firstOrNull { it.productId == p.productId }?.price ?: p.fallbackPrice
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(p.gems.takeIf { it > 0 }?.let { "$it gems" }, p.items.takeIf { it.isNotEmpty() }?.joinToString { Cosmetics.byId(it)?.name ?: it }).joinToString(" + "), color = EsfColors.TextMuted, fontSize = 13.sp)
                }
                Button(onClick = {
                    val act = context.findActivity() ?: return@Button
                    val offer = offers.firstOrNull { it.productId == p.productId } ?: run { msg = "Not available in this store yet."; return@Button }
                    scope.launch { msg = c.money.buy(act, offer) }
                }) { Text(price) }
            }
        }
        SectionHeader("Streak freezes")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("❄ ${g.streakFreezes}/${StreakGuard.MAX_FREEZES}: a missed day won't break your streak.", Modifier.weight(1f), fontSize = 14.sp)
            OutlinedButton(onClick = {
                scope.launch {
                    var ok = false
                    c.growth.update { cur ->
                        if (cur.gems >= StreakGuard.FREEZE_PRICE_GEMS && cur.streakFreezes < StreakGuard.MAX_FREEZES) { ok = true; cur.copy(gems = cur.gems - StreakGuard.FREEZE_PRICE_GEMS, streakFreezes = cur.streakFreezes + 1) } else cur
                    }
                    msg = if (ok) "Freeze added." else "Need 💎 ${StreakGuard.FREEZE_PRICE_GEMS} and a free slot."
                }
            }) { Text("💎 ${StreakGuard.FREEZE_PRICE_GEMS}") }
        }
    }
}

@Composable
fun SeasonScreen(c: AppContainer, onBack: () -> Unit, onPro: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val g = growthOf(c)
    val now = c.clock.nowMillis()
    val pro = Entitlements.isPro(g, now)
    val xp = Season.xp(athlete, now)
    val level = Season.level(xp)
    val scope = rememberCoroutineScope()
    Screen("Season ${Season.id(now)}", "${Season.daysLeft(now)} days left", onBack) {
        Text("Level $level / ${Season.LEVELS}", fontWeight = FontWeight.Black, fontSize = 20.sp)
        ProgressBar(((xp % Season.XP_PER_LEVEL) / Season.XP_PER_LEVEL.toFloat()).let { if (level >= Season.LEVELS) 1f else it }, Modifier.fillMaxWidth().padding(vertical = 8.dp), brush = EsfColors.energyBrush)
        Text("Season XP comes from your workouts this month ($xp XP). ${Season.XP_PER_LEVEL} XP per level.", color = EsfColors.TextMuted, fontSize = 13.sp)
        if (!pro && c.money.selling) TextButton(onClick = onPro) { Text("Unlock the Pro track (exclusive auras & frames) →", color = EsfColors.Gold) }
        Spacer(Modifier.height(8.dp))
        Row { Text("LVL", Modifier.width(44.dp), color = EsfColors.TextMuted, fontSize = 12.sp); Text(if (c.money.selling) "FREE" else "MAIN", Modifier.weight(1f), color = EsfColors.TextMuted, fontSize = 12.sp); Text(if (c.money.selling) "PRO ★" else "BONUS ★", Modifier.weight(1f), color = EsfColors.Gold, fontSize = 12.sp) }
        Season.rewards().groupBy { it.level }.forEach { (l, pair) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$l", Modifier.width(44.dp), fontWeight = FontWeight.Black, color = if (l <= level) EsfColors.Accent else EsfColors.TextMuted)
                pair.sortedBy { it.pro }.forEach { r ->
                    val claimed = Season.key(now, r) in g.claimed
                    val can = !claimed && l <= level && (!r.pro || pro)
                    Box(
                        Modifier.weight(1f).padding(horizontal = 3.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (r.pro) EsfColors.Gold.copy(alpha = 0.10f) else EsfColors.Surface)
                            .border(1.dp, if (can) EsfColors.Accent else Color.Transparent, RoundedCornerShape(12.dp))
                            .clickable(enabled = can) { scope.launch { c.growth.update { cur -> Season.claim(cur, r, level, pro, now) ?: cur } } }
                            .padding(8.dp),
                    ) {
                        Text((if (claimed) "✓ " else if (can) "🎁 " else if (r.pro && !pro) "🔒 " else "") + r.label, fontSize = 12.sp, color = if (claimed) EsfColors.TextMuted else EsfColors.OnBackground)
                    }
                }
            }
        }
    }
}

/** Weekly global challenge: timer + tap counter (or stopwatch for holds), self-reported, plus the friend inbox. */
@Composable
fun WeeklyScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val g = growthOf(c)
    val now = c.clock.nowMillis()
    val wk = Weekly.current(now)
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var count by remember { mutableIntStateOf(0) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var saved by remember { mutableStateOf<String?>(null) }
    val hold = wk.unit == "seconds"
    if (running) com.esf.calisthenics.core.designsystem.KeepScreenOn()
    LaunchedEffect(running) {
        while (running) {
            elapsed = c.clock.nowMillis() - startedAt
            if (wk.seconds > 0 && elapsed >= wk.seconds * 1000L) running = false
            delay(50)
        }
    }
    fun finish() {
        val score = if (hold) (elapsed / 1000).toInt() else count
        scope.launch {
            c.growth.update { cur ->
                var n = Weekly.record(cur, wk.week, score)
                n = n.copy(inbox = n.inbox.map { if (it.challengeId == wk.id && score > it.score) it.copy(beaten = true) else it })
                // First result of the week: a small gem reward.
                if (cur.weekly[wk.week] == null && score > 0) n = n.copy(gems = n.gems + 30)
                n.crew?.let { crew -> n = n.copy(crew = crew.copy(members = crew.members.map { m -> if (m.name == athlete.name) m.copy(weeklyScore = maxOf(m.weeklyScore, score)) else m })) }
                n
            }
            saved = "Saved: $score ${wk.unit} · top ${100 - Weekly.percentile(wk, score)}% (estimate)"
        }
    }
    Screen(wk.title, "Weekly challenge · ends in ${Weekly.endsInDays(now)} d", onBack) {
        Text(wk.rule, color = EsfColors.TextMuted)
        Spacer(Modifier.height(16.dp))
        val left = if (wk.seconds > 0) (wk.seconds - elapsed / 1000).coerceAtLeast(0) else elapsed / 1000
        Text(if (wk.seconds > 0) "%d:%02d".format(left / 60, left % 60) else "%d:%02d".format(left / 60, left % 60), fontSize = 64.sp, fontWeight = FontWeight.Black, color = EsfColors.Cyan, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        if (!hold) Text("$count reps", fontSize = 28.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        when {
            !running && elapsed == 0L -> Button(onClick = { count = 0; startedAt = c.clock.nowMillis(); running = true; saved = null }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Start") }
            running && !hold -> Button(
                onClick = { count++ }, Modifier.fillMaxWidth().height(140.dp), shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EsfColors.Accent),
            ) { Text("TAP EACH REP", fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Black, color = EsfColors.OnAccent) }
            running -> Button(onClick = { running = false; finish() }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Stop hold") }
            else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!hold && saved == null) Button(onClick = { finish() }, Modifier.weight(1f)) { Text("Save $count") }
                OutlinedButton(onClick = { elapsed = 0; count = 0; saved = null }, Modifier.weight(1f)) { Text("Again") }
            }
        }
        if (running && !hold && wk.seconds == 0) OutlinedButton(onClick = { running = false }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Done (set over)") }
        saved?.let { Text(it, color = EsfColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp)) }
        Text("Self-reported. Percentiles are estimates until the online leaderboard launches.", fontSize = 12.sp, color = EsfColors.TextMuted, modifier = Modifier.padding(top = 8.dp))
        SectionHeader("Your best this week")
        Text(g.weekly[wk.week]?.let { "$it ${wk.unit} · top ${100 - Weekly.percentile(wk, it)}% (estimate)" } ?: "No result yet", fontWeight = FontWeight.Bold)
        if (g.inbox.isNotEmpty()) {
            SectionHeader("Friends who challenged you")
            g.inbox.forEach { inv -> Text("${if (inv.beaten) "✓" else "⚔"} ${inv.from}: ${inv.score} (${inv.challengeId}) · Elo ${inv.elo}", modifier = Modifier.padding(vertical = 3.dp)) }
        }
    }
}

@Composable
fun CrewScreen(c: AppContainer, onBack: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val g = growthOf(c)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var friend by remember { mutableStateOf("") }
    val now = c.clock.nowMillis()
    val wk = Weekly.current(now)
    Screen(g.crew?.name ?: "Crews", "Train together", onBack) {
        val crew = g.crew
        if (crew == null) {
            Text("Make a crew with your training partners. Share the code; add friends from their challenge links or by name. Crew score = everyone's best on this week's challenge.", color = EsfColors.TextMuted)
            OutlinedTextField(name, { name = it.take(24) }, label = { Text("Crew name") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            Button(onClick = {
                scope.launch { c.growth.update { it.copy(crew = Crews.create(name, CrewMember(athlete.name, athlete.rating, athlete.tier, it.weekly[wk.week] ?: 0), now)) } }
            }, enabled = name.isNotBlank()) { Text("Create crew") }
        } else {
            Text("Code ${crew.code} · crew score ${Crews.score(crew)}", fontWeight = FontWeight.Black, fontSize = 18.sp, color = EsfColors.Cyan)
            SectionHeader("Members · ${wk.title}")
            crew.members.sortedByDescending { it.weeklyScore }.forEachIndexed { i, m ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("${i + 1}", Modifier.width(28.dp), fontWeight = FontWeight.Black, color = EsfColors.Accent)
                    Text(m.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    Text("${m.weeklyScore} · Elo ${m.elo}", color = EsfColors.TextMuted)
                }
            }
            g.inbox.filter { inv -> crew.members.none { it.name == inv.from } }.forEach { inv ->
                TextButton(onClick = { scope.launch { c.growth.update { cur -> cur.copy(crew = cur.crew?.let { Crews.add(it, CrewMember(inv.from, inv.elo, inv.tier, if (inv.challengeId == wk.id) inv.score else 0)) }) } } }) {
                    Text("+ Add ${inv.from} (from their challenge)", color = EsfColors.Cyan)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(friend, { friend = it.take(24) }, label = { Text("Friend's name") }, singleLine = true, modifier = Modifier.weight(1f))
                TextButton(onClick = { scope.launch { c.growth.update { cur -> cur.copy(crew = cur.crew?.let { Crews.add(it, CrewMember(friend.trim(), 1000, com.esf.calisthenics.core.model.Tier.BEGINNER)) }) }; friend = "" } }, enabled = friend.isNotBlank()) { Text("Add") }
            }
            Button(onClick = {
                val text = "Join my ESF Calisthenics crew \"${crew.name}\" (code ${crew.code}) and beat my ${wk.title}: " +
                    ChallengeLink.build(ChallengeLink.Payload(athlete.name, athlete.rating, athlete.tier, wk.id, g.weekly[wk.week] ?: 0))
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Invite to crew"))
            }, modifier = Modifier.padding(top = 8.dp)) { Text("Invite friends") }
            TextButton(onClick = { scope.launch { c.growth.update { it.copy(crew = null) } } }) { Text("Leave crew", color = EsfColors.Loss) }
            Text("Crews are kept on this phone for now; live online crews come later.", fontSize = 12.sp, color = EsfColors.TextMuted)
        }
    }
}

/** One line per subject. What fits on the page opens under its line, one at a time. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(c: AppContainer, onBack: () -> Unit, onBody: () -> Unit, onPause: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val athlete = athleteOf(c)
    var confirm by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    @Composable
    fun Fold(title: String, sub: String, content: @Composable ColumnScope.() -> Unit) {
        SettingsRow(title, sub, open = open == title) { open = if (open == title) null else title }
        androidx.compose.animation.AnimatedVisibility(open == title) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 14.dp), content = content)
        }
    }
    Screen("Settings", "ESF Calisthenics ${com.esf.calisthenics.BuildConfig.VERSION_NAME}", onBack) {
        Fold("Camera and privacy", "What the camera sees and what stays on this phone") {
            Text("The camera is only used to count your reps and check your form. The counting happens on this phone, and the video is never saved or sent.", modifier = Modifier.padding(bottom = 8.dp))
            Text(
                "We have no servers: your profile, photo, age, height, weight, videos and camera tracking stay on this phone. If Android backup is on, your own Google account keeps a copy of your profile and history, without the videos and your photo. In camera mode, Google's camera library sends Google numbers about its own speed and use, never pictures." +
                    (if (c.money.ads.enabled) " Optional video ads are shown by Google." else "") + (if (c.money.selling) " Google Play handles purchases." else ""),
                color = EsfColors.TextMuted, fontSize = 13.sp,
            )
            if (BuildConfig.PRIVACY_URL.isNotEmpty()) TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_URL))) }) { Text("Privacy policy", color = EsfColors.Cyan) }
            if (c.money.ads.enabled) TextButton(onClick = { context.findActivity()?.let { c.money.ads.showPrivacyOptions(it) } }) { Text("Ad privacy choices", color = EsfColors.Cyan) }
        }
        SettingsRow("Injured or ill", "Pause and keep your streak", onClick = onPause)
        Fold("Equipment", com.esf.calisthenics.core.domain.training.GearFit.summary(athlete?.gear).replaceFirstChar(Char::uppercase)) {
            if (athlete != null) com.esf.calisthenics.feature.training.GearCard(athlete) { gear ->
                scope.launch { com.esf.calisthenics.core.domain.usecase.LibraryUseCases(c.athleteRepo).saveGear(gear) }
            }
        }
        Fold("Voice and music", "When you open the app") {
            var voice by remember { mutableStateOf(c.voice.on) }
            var music by remember { mutableStateOf(c.voice.music) }
            Text("Music and a few words when you open the app. Every level has its own. Silent when your phone is, or while other music plays.", color = EsfColors.TextMuted, fontSize = 13.sp)
            Text("Voice", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(voice, { voice = true; c.voice.on = true }, label = { Text("On") })
                FilterChip(!voice, { voice = false; c.voice.on = false }, label = { Text("Off") })
            }
            Text("Music", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(music, { music = true; c.voice.music = true }, label = { Text("On") })
                FilterChip(!music, { music = false; c.voice.music = false }, label = { Text("Off") })
            }
            Text("Listen to a level", fontWeight = FontWeight.Bold)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.esf.calisthenics.core.model.Tier.entries.forEach { t ->
                    OutlinedButton(onClick = {
                        scope.launch {
                            val a = c.athleteRepo.current() ?: return@launch
                            c.voice.sample(com.esf.calisthenics.core.domain.story.WelcomeLines.forLevel(t).random(), a.name, t)
                        }
                    }) { Text("▶ ${t.displayName}") }
                }
            }
        }
        Fold("Lock screen and widget", "Your workout without opening the app") { com.esf.calisthenics.live.OutsideSettings(c) }
        Fold("Colours", "Day or night, and the colours you like") { LookSettings() }
        SettingsRow("Age, height and weight", "They shape your athlete and your workouts", onClick = onBody)
        if (c.money.selling) Fold("Purchases", "Restore or manage them") {
            TextButton(onClick = { scope.launch { msg = c.money.restore() } }) { Text("Restore purchases", color = EsfColors.Cyan) }
            TextButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions?sku=${Products.PRO}&package=${context.packageName}")))
            }) { Text("Manage subscription in Google Play", color = EsfColors.Cyan) }
        }
        Fold("Delete my data", "Everything on this phone") {
            OutlinedButton(onClick = { confirm = true }, colors = ButtonDefaults.outlinedButtonColors(contentColor = EsfColors.Loss)) { Text("Delete my data") }
            Text("Deletes your athlete, photo, history, videos, evidence packs, sensor logs, gems and crews from this phone." + if (c.money.selling) " Subscriptions are managed (and cancelled) in Google Play." else "", fontSize = 12.sp, color = EsfColors.TextMuted)
        }
        msg?.let { Text(it, color = EsfColors.Accent) }
        Spacer(Modifier.height(16.dp))
        Text("ESF is a training app, not medical advice. Warm up, learn hard skills step by step, and stop if you feel pain. If you have an injury or a health condition, ask a doctor before you train.", color = EsfColors.TextMuted, fontSize = 13.sp)
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete everything?") },
        text = { Text("This removes all your ESF data from this phone and can't be undone.") },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                scope.launch {
                    c.athleteRepo.delete(); c.rivalRepo.delete(); c.growth.clear(); c.sessions.clear()
                    c.drafts.update { com.esf.calisthenics.core.model.Draft() }
                    c.photos.keepOnly(null)
                    listOf("proof_clips", "evidence").forEach { java.io.File(context.filesDir, it).deleteRecursively() }
                    java.io.File(context.cacheDir, "share").deleteRecursively()
                    listOfNotNull(context.filesDir, context.getExternalFilesDir(null)).forEach { java.io.File(it, "sensor_logs").deleteRecursively() }
                    c.money.refresh()
                    onDeleted()
                }
            }) { Text("Delete", color = EsfColors.Loss) }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

/** A line of the settings: an arrow to another page, or a sign that says whether its part is [open]. */
@Composable
private fun SettingsRow(title: String, sub: String, open: Boolean? = null, onClick: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).sink(source).clip(RoundedCornerShape(18.dp)).background(EsfColors.Surface)
            .clickable(source, androidx.compose.foundation.LocalIndication.current, onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, color = EsfColors.OnBackground)
            Text(sub, color = EsfColors.TextMuted, fontSize = 13.sp)
        }
        Text(when (open) { null -> "›"; true -> "−"; false -> "+" }, fontSize = 22.sp, lineHeight = 26.sp, color = EsfColors.Accent, modifier = Modifier.padding(start = 10.dp))
    }
}

@Composable
internal fun PreviewBitmap(bmp: android.graphics.Bitmap?) {
    if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth())
}
