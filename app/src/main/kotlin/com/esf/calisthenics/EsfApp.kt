package com.esf.calisthenics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.ui.platform.LocalConfiguration
import com.esf.calisthenics.hub.ClubScreen
import com.esf.calisthenics.hub.HubRoutes
import com.esf.calisthenics.hub.HubScreen
import com.esf.calisthenics.hub.ProScreen
import com.esf.calisthenics.hub.RecordAttemptScreen
import com.esf.calisthenics.hub.SeasonScreen
import com.esf.calisthenics.hub.SettingsScreen
import com.esf.calisthenics.hub.ShopScreen
import com.esf.calisthenics.hub.WeeklyScreen
import com.esf.calisthenics.hub.moveTrainingDay
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.esf.calisthenics.core.domain.companion.KairoPlace
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.training.recommendedMode
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.feature.assessment.AssessmentScreen
import com.esf.calisthenics.feature.assessment.AssessmentViewModel
import com.esf.calisthenics.feature.assessment.VerificationScreen
import com.esf.calisthenics.feature.assessment.VerificationViewModel
import com.esf.calisthenics.feature.events.EventsScreen
import com.esf.calisthenics.feature.events.EventsViewModel
import com.esf.calisthenics.feature.home.HomeScreen
import com.esf.calisthenics.feature.home.HomeViewModel
import com.esf.calisthenics.feature.home.AvatarScreen
import com.esf.calisthenics.feature.home.AvatarViewModel
import com.esf.calisthenics.feature.home.MyAthleteScreen
import com.esf.calisthenics.feature.home.OnboardingScreen
import kotlinx.coroutines.launch
import com.esf.calisthenics.feature.records.WorldScreen
import com.esf.calisthenics.feature.records.WorldViewModel
import com.esf.calisthenics.feature.ranking.RankingScreen
import com.esf.calisthenics.feature.ranking.RankingViewModel
import com.esf.calisthenics.feature.skills.SkillsScreen
import com.esf.calisthenics.feature.skills.SkillsViewModel
import com.esf.calisthenics.feature.training.TrainingScreen
import com.esf.calisthenics.feature.training.TrainingViewModel

private enum class Dest(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", Icons.Filled.Home),
    TRAIN("train", "Train", Icons.Filled.FitnessCenter),
    COMPETE("compete", "Compete", Icons.Filled.Leaderboard),
    SKILLS("skills", "Skills", Icons.Filled.EmojiEvents),
    HUB("hub", "Hub", Icons.Filled.Bolt);

    companion object {
        /** The tab that is lit for a page; -1 for a page that belongs to none. */
        fun indexOf(route: String?) = if (route in HubRoutes.all) HUB.ordinal else entries.indexOfFirst { it.route == route }
    }
}

private const val ASSESSMENT = "assessment"
private const val VERIFY = "verify"
private const val AVATAR_NEW_HOME = "avatar_new_home"
private const val AVATAR_NEW_VERIFY = "avatar_new_verify"
private const val AVATAR_EDIT = "avatar_edit"
private const val WELCOME = "welcome"
private const val MY_ATHLETE = "my_athlete"
private const val PASSPORT_HOME = "passport_new_home"
private const val PASSPORT_VERIFY = "passport_new_verify"
/** The backup page before there is an athlete: without the tabs. */
private const val BACKUP_NEW = "backup_new"
private val NO_BAR = setOf(ASSESSMENT, VERIFY, AVATAR_NEW_HOME, AVATAR_NEW_VERIFY, AVATAR_EDIT, WELCOME, MY_ATHLETE, HubRoutes.RECORD, HubRoutes.PHOTO, PASSPORT_HOME, PASSPORT_VERIFY, BACKUP_NEW)

private val TABS = Dest.entries.map { it.route }
private fun androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.step(): Int? =
    PageMotion.step(TABS, initialState.destination.route, targetState.destination.route)

private class Loaded(val athlete: Athlete?, val draft: com.esf.calisthenics.core.model.Draft)

@Composable
fun EsfApp(c: AppContainer, debugRoute: String? = null) {
    // null until the athlete file has been read once.
    val load by remember { c.observeAthlete().map { Loaded(it, c.drafts.current()) } }.collectAsState(initial = null)
    val ready = load
    if (ready == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val start = remember {
        when {
            ready.athlete == null -> if (ready.draft.signup?.testing == true) ASSESSMENT else WELCOME
            ready.athlete.isAssessed != true -> ASSESSMENT
            ready.athlete.prefs == null -> AVATAR_NEW_HOME // existing athletes design their character once
            // Closed in the middle of the live tests: go on with the next one.
            ready.draft.verification?.resumable(c.clock.nowMillis()) == true -> VERIFY
            else -> Dest.HOME.route
        }
    }

    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    // The navigation says where it is only after the first picture. Until then it is the first page, or the one Android closed the
    // app on, so that the bar is there from the first picture on: a tap on a tab would otherwise land on the card behind it.
    var lastRoute by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(start) }
    val route = backStack?.destination?.route ?: lastRoute
    androidx.compose.runtime.SideEffect { lastRoute = route }
    var pendingMode by remember { mutableStateOf<CircuitMode?>(null) }
    var pendingCircuit by remember { mutableStateOf<com.esf.calisthenics.core.model.Circuit?>(null) }
    var startNow by remember { mutableStateOf(false) }
    var competeTab by remember { mutableStateOf(CompeteTab.RANKING) }
    // Somebody who knows real people sees them first. Read once, or the tab would change under the finger.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val known = c.growth.current()
        if (debugRoute == null && competeTab == CompeteTab.RANKING && (known.friends.isNotEmpty() || known.matchResults.any { it.proves })) competeTab = CompeteTab.PEOPLE
    }
    val vscope = androidx.compose.runtime.rememberCoroutineScope()
    /** Free: one camera-verified test a week; Pro: unlimited. Out of free tests → the paywall. */
    fun verify() {
        vscope.launch {
            val now = c.clock.nowMillis()
            val g = c.growth.current()
            val free = com.esf.calisthenics.core.domain.growth.LevelRoad.stage(c.athleteRepo.current()?.let { com.esf.calisthenics.core.domain.growth.LevelRoad.level(it) } ?: 1).freeTests
            if (com.esf.calisthenics.core.domain.growth.Entitlements.verifiesLeft(g, now, free) > 0) {
                c.growth.update { com.esf.calisthenics.core.domain.growth.Entitlements.useVerify(it, now) }
                nav.navigate(VERIFY)
            } else nav.navigate(HubRoutes.PRO)
        }
    }

    // v8: streak freeze on open, store re-check, challenge links.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val today = c.clock.nowMillis() / com.esf.calisthenics.core.domain.growth.DAY_MS
        c.athleteRepo.current()?.let { a ->
            val g = c.growth.current()
            val r = com.esf.calisthenics.core.domain.growth.StreakGuard.protect(a, g, today)
            if (r.savedDays > 0) { c.athleteRepo.save(r.athlete); c.growth.update { r.growth } }
        }
        c.growth.update { com.esf.calisthenics.core.domain.story.Personalities.opened(it, today) }
        c.money.refresh()
    }
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    // Edge to edge, the app itself has to stay clear of the keyboard. The bottom bar gives its place to the text being typed.
    val ime = WindowInsets.ime
    val density = androidx.compose.ui.platform.LocalDensity.current
    val typing by remember(ime, density) { androidx.compose.runtime.derivedStateOf { ime.getBottom(density) > 0 } }
    val session by c.sessions.open.collectAsState()
    // The workout under way, unless it is too old or already saved.
    val workout = session?.takeIf { it.resumable(c.clock.nowMillis(), ready.athlete?.workouts?.maxOfOrNull { w -> w.atMillis }) }
    val showNav = route !in NO_BAR
    val navTo: (Dest) -> Unit = { d ->
        // Home is always under the other pages. Restored like another tab, it would show the last page that was opened from it.
        if (d == Dest.HOME) nav.popBackStack(d.route, inclusive = false, saveState = true)
        else nav.navigate(d.route) {
            popUpTo(Dest.HOME.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    Row(Modifier.fillMaxSize().imePadding()) {
    if (wide && showNav) {
        NavigationRail(containerColor = EsfColors.Surface, modifier = Modifier.fillMaxHeight()) {
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            Dest.entries.forEach { d ->
                NavigationRailItem(
                    selected = d.ordinal == Dest.indexOf(route),
                    onClick = { navTo(d) },
                    icon = { Icon(d.icon, contentDescription = d.label) },
                    label = if (LocalConfiguration.current.screenHeightDp < 380) null else ({ Text(d.label, fontSize = com.esf.calisthenics.core.designsystem.cappedSp(12f), maxLines = 1, softWrap = false) }),
                    colors = NavigationRailItemDefaults.colors(selectedIconColor = EsfColors.OnAccent, indicatorColor = EsfColors.Accent),
                )
            }
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        }
    }
    Scaffold(
        containerColor = EsfColors.Background,
        modifier = Modifier.weight(1f),
        bottomBar = {
            if (showNav && !wide && !typing) {
                GlideBar(Dest.entries.map { it.label to it.icon }, Dest.indexOf(route)) { navTo(Dest.entries[it]) }
            }
        },
    ) { padding ->
        // Consumed, so that screens with their own statusBarsPadding don't leave the gap twice.
        androidx.compose.foundation.layout.Column(Modifier.padding(padding).consumeWindowInsets(padding)) {
        if (showNav && route != Dest.TRAIN.route && workout != null) com.esf.calisthenics.live.LivePill(c, workout) { navTo(Dest.TRAIN) }
        NavHost(
            navController = nav,
            startDestination = start,
            modifier = Modifier.weight(1f),
            enterTransition = { step()?.let { PageMotion.sideIn(it) } ?: PageMotion.overIn },
            exitTransition = { step()?.let { PageMotion.sideOut(it) } ?: PageMotion.underOut },
            popEnterTransition = { step()?.let { PageMotion.sideIn(it) } ?: PageMotion.underIn },
            popExitTransition = { step()?.let { PageMotion.sideOut(it) } ?: PageMotion.overOut },
        ) {
            page(WELCOME, full = true) {
                suspend fun keep(prefs: com.esf.calisthenics.core.model.AvatarPrefs, name: String, body: com.esf.calisthenics.core.model.BodyProfile?, testing: Boolean) = c.drafts.update {
                    it.copy(signup = (it.signup ?: com.esf.calisthenics.core.model.SignupDraft()).copy(name = name, prefs = prefs, body = body, testing = testing))
                }
                OnboardingScreen(
                    initialName = ready.draft.signup?.name.orEmpty(),
                    initialPrefs = ready.draft.signup?.prefs,
                    initialBody = ready.draft.signup?.body,
                    onChange = { prefs, name, body -> keep(prefs, name, body, testing = false) },
                    onStart = { prefs, name, body ->
                        vscope.launch {
                            keep(prefs, name, body, testing = true)
                            nav.navigate(ASSESSMENT) { popUpTo(0) { inclusive = true } }
                        }
                    },
                    onBackup = { nav.navigate(BACKUP_NEW) { launchSingleTop = true } },
                )
            }
            page(ASSESSMENT) {
                val vm = viewModel { AssessmentViewModel(c.submitAssessment, c.observeAthlete, c.savePrefs, c.drafts) }
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                // The look picked during onboarding is already saved with the athlete; without one, design it now.
                fun next(withPrefs: String, without: String) {
                    scope.launch {
                        val route = if (c.athleteRepo.current()?.prefs != null) withPrefs else without
                        nav.navigate(route) { popUpTo(0) { inclusive = true } }
                    }
                }
                AssessmentScreen(
                    vm,
                    onFinished = { next(PASSPORT_HOME, AVATAR_NEW_HOME) },
                    onVerify = { next(PASSPORT_VERIFY, AVATAR_NEW_VERIFY) },
                    // Straight into the first workout, with Home behind it.
                    onQuick = { circuit ->
                        startNow = true
                        pendingMode = null
                        pendingCircuit = circuit
                        nav.navigate(Dest.HOME.route) { popUpTo(0) { inclusive = true } }
                        navTo(Dest.TRAIN)
                        // Without the level test there is no passport page yet, but a welcome all the same.
                        vscope.launch {
                            val a = c.athleteRepo.current() ?: return@launch
                            if (a.workouts.isEmpty() && c.voice.due(System.currentTimeMillis())) {
                                val day = c.clock.nowMillis() / com.esf.calisthenics.core.domain.growth.DAY_MS
                                c.voice.welcomeWords(com.esf.calisthenics.core.domain.story.WelcomeLines.pick(a, day, java.time.LocalDateTime.now().hour), a.name, a.tier)
                            }
                        }
                    },
                )
            }
            // The level test ends with the athlete's passport.
            listOf(PASSPORT_HOME to Dest.HOME.route, PASSPORT_VERIFY to VERIFY).forEach { (r, then) ->
                page(r) { com.esf.calisthenics.hub.PassportIssuedScreen(c, onEnter = { nav.navigate(then) { popUpTo(0) { inclusive = true } } }, onPhoto = { nav.navigate(HubRoutes.PHOTO) }) }
            }
            page(HubRoutes.PASSPORT) { com.esf.calisthenics.hub.PassportScreen(c, onBack = { nav.popBackStack() }, onPhoto = { nav.navigate(HubRoutes.PHOTO) }, onAchievements = { nav.navigate(HubRoutes.ACHIEVEMENTS) }) }
            page(HubRoutes.ACHIEVEMENTS) { com.esf.calisthenics.hub.AchievementsScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.PHOTO) { com.esf.calisthenics.hub.PhotoScreen(c, onBack = { nav.popBackStack() }, onAthlete = { nav.navigate(AVATAR_EDIT) }) }
            page(MY_ATHLETE) {
                val vm = viewModel { HomeViewModel(c.observeAthlete, c.acknowledgeLook) }
                MyAthleteScreen(vm, onBack = { nav.popBackStack() }, onEdit = { nav.navigate(AVATAR_EDIT) })
            }
            listOf(AVATAR_NEW_HOME, AVATAR_NEW_VERIFY, AVATAR_EDIT).forEach { r ->
                page(r, full = true) {
                    val vm = viewModel { AvatarViewModel(c.observeAthlete, c.savePrefs, c.acknowledgeLook) }
                    AvatarScreen(vm, onboarding = r != AVATAR_EDIT, onDone = {
                        when (r) {
                            AVATAR_EDIT -> nav.popBackStack()
                            AVATAR_NEW_VERIFY -> nav.navigate(VERIFY) { popUpTo(0) { inclusive = true } }
                            else -> nav.navigate(Dest.HOME.route) { popUpTo(0) { inclusive = true } }
                        }
                    })
                }
            }
            page(VERIFY) {
                val vm = viewModel { VerificationViewModel(c.observeAthlete, c.verifyLevel, c.clock, c.drafts) }
                VerificationScreen(vm, onDone = {
                    nav.navigate(Dest.HOME.route) { popUpTo(0) { inclusive = true } }
                })
            }
            page(Dest.HOME.route) {
                val vm = viewModel { HomeViewModel(c.observeAthlete, c.acknowledgeLook) }
                HomeScreen(
                    vm,
                    onTrain = { mode ->
                        pendingMode = mode
                        navTo(Dest.TRAIN)
                    },
                    onRetest = { nav.navigate(ASSESSMENT) },
                    onVerify = { verify() },
                    now = c.clock::nowMillis,
                    onEditAvatar = { nav.navigate(AVATAR_EDIT) },
                    onPause = { nav.navigate(HubRoutes.PAUSE) },
                    onDays = { nav.navigate(HubRoutes.DAYS) },
                    onMoveDay = { day -> vscope.launch { c.moveTrainingDay(day) } },
                    onMyAthlete = { nav.navigate(MY_ATHLETE) },
                    analysis = {
                        com.esf.calisthenics.hub.KairoCard(c) { nav.navigate(HubRoutes.KAIRO) }
                        com.esf.calisthenics.hub.NextMoveCard(c) { nav.navigate(HubRoutes.NEXT_MOVE) }
                    },
                    showAthlete = debugRoute != "home_no_athlete",
                    story = {
                        com.esf.calisthenics.hub.SagaHomeCard(c) { nav.navigate(it) }
                        com.esf.calisthenics.hub.StoryHomeCard(c, onQuest = { nav.navigate(HubRoutes.QUEST) }, onCase = { nav.navigate(HubRoutes.CASE) })
                    },
                    onWorld = {
                        competeTab = CompeteTab.WORLD
                        nav.navigate(Dest.COMPETE.route) {
                            popUpTo(Dest.HOME.route) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                )
            }
            page(Dest.TRAIN.route) {
                val vm = viewModel { TrainingViewModel(c.observeAthlete, c.generateCircuit, c.completeWorkout, c.clock, c.sessions, c.drafts,
                    book = { c.growth.growth.first().counts },
                    onCounted = { new -> if (new.isNotEmpty()) c.growth.update { it.copy(counts = com.esf.calisthenics.core.domain.challenge.CountBook.add(it.counts, new)) } }) }
                val lib = viewModel {
                    com.esf.calisthenics.feature.training.LibraryViewModel(
                        c.observeAthlete, com.esf.calisthenics.core.domain.usecase.LibraryUseCases(c.athleteRepo), c.clock,
                    )
                }
                // Debug builds only (see MainActivity): opens a running session or a finished one for the CI screenshots.
                if (debugRoute == "train_session" || debugRoute == "train_result") androidx.compose.runtime.LaunchedEffect(Unit) {
                    vm.state.first { it.circuit != null }
                    vm.start(); vm.startBlock()
                    if (debugRoute == "train_result") { vm.logRound(); vm.finishEarly(); vm.submit() }
                }
                // The whole session, done as planned. Run it at timescale 60 (the maximum), or the pace check flags it as rushed.
                if (debugRoute == "train_win") androidx.compose.runtime.LaunchedEffect(Unit) {
                    vm.state.first { it.circuit != null }
                    vm.start()
                    while (true) {
                        val run = vm.state.value.run?.takeIf { it.endedAt == null } ?: break
                        if (!run.blockStarted(run.block)) vm.startBlock()
                        kotlinx.coroutines.delay(4_600) // 7 rounds at 60x: about 32 of the 34 planned minutes
                        vm.logRound()
                    }
                    vm.submit()
                }
                val context = androidx.compose.ui.platform.LocalContext.current
                val camera = remember {
                    com.esf.calisthenics.feature.training.CameraCounter(com.esf.calisthenics.feature.assessment.PoseModel.installed(context)) { key, pose, perCycle, cap, exercise, onDone, onCancel ->
                        com.esf.calisthenics.feature.assessment.CameraVerifiedPanel(key, pose, cap, null, onDone, onCancel, perCycle, watch = exercise)
                    }
                }
                val growth by c.growth.growth.collectAsState(com.esf.calisthenics.core.model.GrowthState())
                val hisToo = com.esf.calisthenics.hub.unlocked(c, growth, com.esf.calisthenics.core.domain.growth.ProFeature.COMPANION)
                TrainingScreen(vm, pendingMode, lib, pendingCircuit, onLoaded = { pendingCircuit = null; pendingMode = null; startNow = false }, camera = camera, startNow = startNow, onFreeFlow = { nav.navigate(HubRoutes.FLOW) }, onAnalyse = { nav.navigate(HubRoutes.NEXT_MOVE) },
                    kairo = { hisToo && (growth.kairo.partner || com.esf.calisthenics.core.domain.companion.Kairo.planned(it)) },
                    joints = com.esf.calisthenics.hub.unlocked(c, growth, com.esf.calisthenics.core.domain.growth.ProFeature.BIOMECHANICS))
            }
            page(Dest.COMPETE.route) {
                val ranking = viewModel { RankingViewModel(c.observeLeaderboard, c.observeAthlete, c.challengeRival) }
                val events = viewModel { EventsViewModel(c.observeAthlete, c.weeklyEvents, c.enterEvent, c.playEventMatch, c.clock) }
                val world = viewModel { WorldViewModel(c.observeAthlete, c.recordAttempt, c.clock) }
                CompeteScreen(
                    competeTab, { competeTab = it },
                    people = { com.esf.calisthenics.hub.RealPeopleScreen(c) { nav.navigate(it) } },
                    ranking = { RankingScreen(ranking, onVerify = { verify() }) },
                    events = { EventsScreen(events, onVerify = { verify() }) },
                    world = { WorldScreen(world) },
                )
            }
            page(Dest.SKILLS.route) {
                val vm = viewModel { SkillsViewModel(c.observeAthlete, c.claimSkill, c.logSkillAttempt, c.clock) }
                // Debug builds only: opens one skill for the CI screenshots.
                if (debugRoute == "skills_path") androidx.compose.runtime.LaunchedEffect(Unit) {
                    vm.select(vm.state.first { it.rows.isNotEmpty() }.rows.first { it.skill.id == "muscle_up" })
                }
                SkillsScreen(vm, onTrain = { circuit ->
                    pendingMode = null
                    pendingCircuit = circuit
                    navTo(Dest.TRAIN)
                })
            }
            page(Dest.HUB.route) { HubScreen(c, go = { nav.navigate(it) }) }
            page(HubRoutes.PRO) { ProScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.SHOP) { ShopScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.SEASON) { SeasonScreen(c, onBack = { nav.popBackStack() }, onPro = { nav.navigate(HubRoutes.PRO) }) }
            page(HubRoutes.CREW) { ClubScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.FRIENDS) { com.esf.calisthenics.hub.FriendsScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.PROJECT) { com.esf.calisthenics.hub.ProjectScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.ULTRA) { ProScreen(c, first = com.esf.calisthenics.core.domain.growth.Plan.ULTRA) { nav.popBackStack() } }
            page(HubRoutes.REPORT) { com.esf.calisthenics.hub.ReportScreen(c, onPro = { nav.navigate(HubRoutes.ULTRA) }, onBack = { nav.popBackStack() }) }
            page(HubRoutes.ARENA) { com.esf.calisthenics.hub.ArenaScreen(c, onPro = { nav.navigate(HubRoutes.ULTRA) }, onPassport = { nav.navigate(HubRoutes.PASSPORT) }, onBack = { nav.popBackStack() }) }
            page(HubRoutes.EVENTS) { com.esf.calisthenics.hub.OwnEventsScreen(c, onPro = { nav.navigate(HubRoutes.ULTRA) }, onBack = { nav.popBackStack() }) }
            fun eventAt(place: String) { c.newEventPlace.value = place; nav.navigate(HubRoutes.EVENTS) }
            page(HubRoutes.NEAR) {
                com.esf.calisthenics.hub.NearYouScreen(c, onBack = { nav.popBackStack() }, onEvent = ::eventAt, onMap = { nav.navigate(HubRoutes.MAP) })
            }
            page(HubRoutes.MAP, full = true) { com.esf.calisthenics.hub.WorldMapScreen(c, onBack = { nav.popBackStack() }, onEvent = ::eventAt) }
            page(HubRoutes.FLOW) { com.esf.calisthenics.hub.FreeFlowScreen(c, onHistory = { nav.navigate(HubRoutes.FLOW_HISTORY) }, onBack = { nav.popBackStack() }) }
            page(HubRoutes.FEEDBACK) { com.esf.calisthenics.hub.FeedbackScreen { nav.popBackStack() } }
            page(HubRoutes.ACCURACY) { com.esf.calisthenics.hub.AccuracyScreen(c) { nav.popBackStack() } }
            page(HubRoutes.FLOW_HISTORY) { com.esf.calisthenics.hub.FlowHistoryScreen(c, onPro = { nav.navigate(HubRoutes.PRO) }, onBack = { nav.popBackStack() }) }
            val play: (com.esf.calisthenics.core.model.Circuit) -> Unit = { circuit ->
                pendingMode = null
                pendingCircuit = circuit
                navTo(Dest.TRAIN)
            }
            page(HubRoutes.NEXT_MOVE) {
                com.esf.calisthenics.hub.NextMoveScreen(
                    c, onBody = { muscle -> c.atlasMuscle.value = muscle; nav.navigate(HubRoutes.MUSCLES) }, onPlay = play,
                    onPro = { nav.navigate(HubRoutes.PRO) }, onBack = { nav.popBackStack() },
                )
            }
            page(HubRoutes.MUSCLES, full = true) { com.esf.calisthenics.hub.MuscleAtlasScreen(c, onPlay = play, onPro = { nav.navigate(HubRoutes.PRO) }, onBack = { nav.popBackStack() }) }
            page(HubRoutes.KAIRO, full = true) {
                com.esf.calisthenics.hub.KairoScreen(
                    c, onPlay = play, onPro = { nav.navigate(HubRoutes.PRO) }, onBack = { nav.popBackStack() },
                    go = { place ->
                        when (place) {
                            KairoPlace.NEXT_MOVE -> nav.navigate(HubRoutes.NEXT_MOVE)
                            KairoPlace.MUSCLES -> nav.navigate(HubRoutes.MUSCLES)
                            KairoPlace.SORE, KairoPlace.PAUSE -> nav.navigate(HubRoutes.PAUSE)
                            KairoPlace.DAYS -> nav.navigate(HubRoutes.DAYS)
                            KairoPlace.TRAIN, KairoPlace.LIBRARY -> navTo(Dest.TRAIN)
                            KairoPlace.SKILLS -> navTo(Dest.SKILLS)
                            KairoPlace.FREE_FLOW -> nav.navigate(HubRoutes.FLOW)
                            KairoPlace.LEVEL_TEST -> nav.navigate(ASSESSMENT)
                        }
                    },
                )
            }
            page(HubRoutes.ARC) { com.esf.calisthenics.hub.ArcScreen(c, onPlay = play, onBack = { nav.popBackStack() }) }
            page(HubRoutes.TEN) { com.esf.calisthenics.hub.YearHoldScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.CHAPTER) { com.esf.calisthenics.hub.ChapterScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.COMEBACKS) { com.esf.calisthenics.hub.ComebackScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.INSIDE) { com.esf.calisthenics.hub.InsideScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.YARD) { com.esf.calisthenics.hub.YardPage(onBack = { nav.popBackStack() }) }
            page(HubRoutes.WEEKLY) { WeeklyScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.PROFILE) { com.esf.calisthenics.hub.ProfileScreen(c, onBack = { nav.popBackStack() }, onPhoto = { nav.navigate(HubRoutes.PHOTO) }) }
            page(HubRoutes.LEVELS) { com.esf.calisthenics.hub.LevelScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.QUEST) { com.esf.calisthenics.hub.DailyQuestScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.PAUSE) { com.esf.calisthenics.hub.PauseScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.DAYS) { com.esf.calisthenics.hub.TrainingDaysScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.CASE) { com.esf.calisthenics.hub.CaseScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.GATES) {
                com.esf.calisthenics.hub.GatesScreen(c, onBack = { nav.popBackStack() }, onEnter = { circuit ->
                    pendingMode = null
                    pendingCircuit = circuit
                    navTo(Dest.TRAIN)
                })
            }
            page(HubRoutes.SQUAD) { com.esf.calisthenics.hub.SquadScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.MY_CASE) { com.esf.calisthenics.hub.MyCaseScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.RECORD, full = true) { RecordAttemptScreen(c, onBack = { nav.popBackStack() }) }
            listOf(HubRoutes.BACKUP, BACKUP_NEW).forEach { r ->
                page(r) {
                    com.esf.calisthenics.hub.BackupScreen(
                        c, onBack = { nav.popBackStack() },
                        onRestored = { nav.navigate(Dest.HOME.route) { popUpTo(0) { inclusive = true } } },
                    )
                }
            }
            page(HubRoutes.SETTINGS) {
                SettingsScreen(c, onBack = { nav.popBackStack() }, onBody = { nav.navigate(AVATAR_EDIT) }, onPause = { nav.navigate(HubRoutes.PAUSE) }, onDays = { nav.navigate(HubRoutes.DAYS) }, onAccuracy = { nav.navigate(HubRoutes.ACCURACY) }, onBackup = { nav.navigate(HubRoutes.BACKUP) }, onDeleted = { nav.navigate(WELCOME) { popUpTo(0) { inclusive = true } } })
            }
        }
        }
    }
    }
    // "Start" on the home screen widget. A workout under way goes on instead of a second one.
    val startToday by c.startToday.collectAsState()
    androidx.compose.runtime.LaunchedEffect(startToday, ready.athlete != null) {
        val athlete = ready.athlete ?: return@LaunchedEffect
        if (!startToday) return@LaunchedEffect
        c.startToday.value = false
        if (start == Dest.HOME.route) {
            startNow = true
            pendingCircuit = null
            pendingMode = athlete.recommendedMode()
            navTo(Dest.TRAIN)
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (debugRoute != null && ready.athlete != null && !debugRoute.startsWith(start)) nav.navigate(
            when {
                debugRoute.startsWith("train_") -> Dest.TRAIN.route
                debugRoute.startsWith("skills_") -> Dest.SKILLS.route
                debugRoute.startsWith("compete_") -> {
                    competeTab = when (debugRoute) { "compete_world" -> CompeteTab.WORLD; "compete_people" -> CompeteTab.PEOPLE; else -> CompeteTab.EVENTS }
                    Dest.COMPETE.route
                }
                else -> debugRoute
            },
        )
    }
    // The app was closed in the middle of a workout: go straight back to it. Once, or turning the phone would do it again.
    var sessionChecked by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val athlete = ready.athlete
        if (sessionChecked || debugRoute != null || athlete == null || start == VERIFY) return@LaunchedEffect
        sessionChecked = true
        val open = c.sessions.load() ?: return@LaunchedEffect
        if (open.resumable(c.clock.nowMillis(), athlete.workouts.maxOfOrNull { it.atMillis })) navTo(Dest.TRAIN)
    }
    // The welcome: passport, music and voice. At most every few hours, and not into registration, a test, an open workout or a link from a friend.
    var checking by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val athlete = ready.athlete
        if (debugRoute != null || athlete == null || start != Dest.HOME.route || c.readingLink || c.incomingChallenge.value != null || c.incomingEvent.value != null || c.incomingFriend.value != null || c.incomingClub.value != null || c.linkNote.value != null || c.askedEvent.value != null) return@LaunchedEffect
        val now = java.time.LocalDateTime.now()
        val open = c.sessions.load()?.resumable(c.clock.nowMillis(), athlete.workouts.maxOfOrNull { it.atMillis }) == true
        if (!open && c.voice.due(System.currentTimeMillis())) {
            checking = true
            c.voice.welcome(com.esf.calisthenics.core.domain.story.WelcomeLines.pick(athlete, c.clock.nowMillis() / com.esf.calisthenics.core.domain.growth.DAY_MS, now.hour), athlete.name, athlete.tier)
        }
    }
    if (checking) com.esf.calisthenics.hub.PassportCheck(c, onDone = { checking = false })
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { c.voice.stop() }
    if (ready.athlete != null) com.esf.calisthenics.hub.LinkNotes(c)
    // A challenge link opened the app: show it on the Hub.
    val incoming by c.incomingChallenge.collectAsState()
    androidx.compose.runtime.LaunchedEffect(incoming) {
        if (incoming != null && ready.athlete != null) navTo(Dest.HUB)
    }
    val friend by c.incomingFriend.collectAsState()
    androidx.compose.runtime.LaunchedEffect(friend) {
        // Already on the page: it takes the link itself. Opened again, it would start from nothing.
        if (friend != null && ready.athlete != null && nav.currentDestination?.route != HubRoutes.FRIENDS) nav.navigate(HubRoutes.FRIENDS) { launchSingleTop = true }
    }
    val club by c.incomingClub.collectAsState()
    androidx.compose.runtime.LaunchedEffect(club) {
        if (club != null && ready.athlete != null && nav.currentDestination?.route != HubRoutes.CREW) nav.navigate(HubRoutes.CREW) { launchSingleTop = true }
    }
    val event by c.incomingEvent.collectAsState()
    androidx.compose.runtime.LaunchedEffect(event) {
        if (event != null && ready.athlete != null && nav.currentDestination?.route != HubRoutes.EVENTS) nav.navigate(HubRoutes.EVENTS) { launchSingleTop = true }
    }
}
