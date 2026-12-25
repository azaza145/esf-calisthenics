package com.esf.calisthenics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.ui.platform.LocalConfiguration
import com.esf.calisthenics.hub.CrewScreen
import com.esf.calisthenics.hub.HubRoutes
import com.esf.calisthenics.hub.MeScreen
import com.esf.calisthenics.hub.ProScreen
import com.esf.calisthenics.hub.RecordAttemptScreen
import com.esf.calisthenics.hub.SeasonScreen
import com.esf.calisthenics.hub.SettingsScreen
import com.esf.calisthenics.hub.ShopScreen
import com.esf.calisthenics.hub.WeeklyScreen
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.domain.challenge.CountBy
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.domain.training.recommendedMode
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
import com.esf.calisthenics.feature.training.TrainRequest
import com.esf.calisthenics.feature.training.TrainingScreen
import com.esf.calisthenics.feature.training.TrainingViewModel
import com.esf.calisthenics.feature.training.WorkoutSheet

private enum class Dest(val route: String, val label: String, val icon: ImageVector) {
    TODAY("home", "Today", Icons.Filled.Home),
    TRAIN("train", "Train", Icons.Filled.FitnessCenter),
    COMPETE("compete", "Compete", Icons.Filled.Leaderboard),
    ME("me", "Me", Icons.Filled.Person);

    companion object {
        /** The tab a page belongs to, so that the bar always says where the athlete is. */
        fun of(route: String?): Dest = entries.firstOrNull { it.route == route }
            ?: if (route in HubRoutes.ofToday) TODAY else if (route in HubRoutes.ofCompete) COMPETE else ME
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
private val NO_BAR = setOf(ASSESSMENT, VERIFY, AVATAR_NEW_HOME, AVATAR_NEW_VERIFY, AVATAR_EDIT, WELCOME, MY_ATHLETE, HubRoutes.RECORD, HubRoutes.PHOTO, PASSPORT_HOME, PASSPORT_VERIFY)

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
            else -> Dest.TODAY.route
        }
    }

    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    var trainRequest by remember { mutableStateOf<TrainRequest?>(null) }
    // Chosen under "Change workout" on Today, for as long as the app is open.
    var goal by rememberSaveable { mutableStateOf<CircuitMode?>(null) }
    var countBy by rememberSaveable { mutableStateOf<CountBy?>(null) }
    var skillToOpen by remember { mutableStateOf<String?>(null) }
    var trainTab by rememberSaveable { mutableStateOf(TrainTab.WORKOUT) }
    var competeTab by rememberSaveable { mutableStateOf(CompeteTab.RANKING) }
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
    val showNav = route != null && route !in NO_BAR
    /** A tab always opens on its first page, never on a page someone left open in it days ago. */
    fun navTo(d: Dest) {
        nav.navigate(d.route) {
            popUpTo(Dest.TODAY.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        nav.popBackStack(d.route, inclusive = false)
    }
    /** A gate, a skill or today's workout: opens it on Train. */
    fun train(request: TrainRequest) {
        trainRequest = request
        trainTab = TrainTab.WORKOUT
        navTo(Dest.TRAIN)
    }
    Row(Modifier.fillMaxSize().imePadding()) {
    if (wide && showNav) {
        NavigationRail(containerColor = EsfColors.Surface, modifier = Modifier.fillMaxHeight()) {
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            Dest.entries.forEach { d ->
                NavigationRailItem(
                    selected = d == Dest.of(route),
                    onClick = { navTo(d) },
                    icon = { Icon(d.icon, contentDescription = d.label) },
                    label = { Text(d.label, fontSize = com.esf.calisthenics.core.designsystem.cappedSp(12f), maxLines = 1, softWrap = false) },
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
                GlideBar(Dest.entries.map { it.label to it.icon }, Dest.of(route).ordinal) { navTo(Dest.entries[it]) }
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
                )
            }
            // The level test ends with the athlete's passport.
            listOf(PASSPORT_HOME to Dest.TODAY.route, PASSPORT_VERIFY to VERIFY).forEach { (r, then) ->
                page(r) { com.esf.calisthenics.hub.PassportIssuedScreen(c, onEnter = { nav.navigate(then) { popUpTo(0) { inclusive = true } } }, onPhoto = { nav.navigate(HubRoutes.PHOTO) }) }
            }
            page(HubRoutes.PASSPORT) { com.esf.calisthenics.hub.PassportScreen(c, onBack = { nav.popBackStack() }, onPhoto = { nav.navigate(HubRoutes.PHOTO) }) }
            page(HubRoutes.PHOTO) { com.esf.calisthenics.hub.PhotoScreen(c, onBack = { nav.popBackStack() }) }
            page(MY_ATHLETE) {
                val vm = viewModel { HomeViewModel(c.observeAthlete, c.acknowledgeLook) }
                MyAthleteScreen(vm, onBack = { nav.popBackStack() }, onEdit = { nav.navigate(AVATAR_EDIT) })
            }
            listOf(AVATAR_NEW_HOME, AVATAR_NEW_VERIFY, AVATAR_EDIT).forEach { r ->
                page(r, full = true) {
                    val vm = viewModel { AvatarViewModel(c.observeAthlete, c.savePrefs, c.acknowledgeLook) }
                    AvatarScreen(vm, onboarding = r != AVATAR_EDIT, onPhoto = { nav.navigate(HubRoutes.PHOTO) }, onDone = {
                        when (r) {
                            AVATAR_EDIT -> nav.popBackStack()
                            AVATAR_NEW_VERIFY -> nav.navigate(VERIFY) { popUpTo(0) { inclusive = true } }
                            else -> nav.navigate(Dest.TODAY.route) { popUpTo(0) { inclusive = true } }
                        }
                    })
                }
            }
            page(VERIFY) {
                val vm = viewModel { VerificationViewModel(c.observeAthlete, c.verifyLevel, c.clock, c.drafts) }
                VerificationScreen(vm, onDone = {
                    nav.navigate(Dest.TODAY.route) { popUpTo(0) { inclusive = true } }
                })
            }
            page(Dest.TODAY.route) {
                val vm = viewModel { HomeViewModel(c.observeAthlete, c.acknowledgeLook) }
                val now = c.clock.nowMillis()
                HomeScreen(
                    vm,
                    workoutOf = { a, mode -> c.generateCircuit(a, a.tier, mode) },
                    workoutOpen = workout != null,
                    onStart = { mode -> train(TrainRequest(mode, start = true, countBy = countBy)) },
                    picked = goal,
                    portrait = { com.esf.calisthenics.hub.PortraitButton(c) { navTo(Dest.ME) } },
                    changeWorkout = { a, mode, close ->
                        val context = androidx.compose.ui.platform.LocalContext.current
                        val camera = remember { com.esf.calisthenics.feature.assessment.PoseModel.installed(context) }
                        androidx.compose.runtime.LaunchedEffect(Unit) { if (countBy == null) countBy = c.drafts.current().countBy?.let(CountBy::of) }
                        WorkoutSheet(
                            a, mode, { x, m -> c.generateCircuit(x, x.tier, m) }, countBy ?: CountBy.AUTO, camera,
                            // Train shows the same choice when it is opened from the bar.
                            onMode = { goal = it; trainRequest = TrainRequest(it, countBy = countBy) },
                            onGear = { gear -> vscope.launch { com.esf.calisthenics.core.domain.usecase.LibraryUseCases(c.athleteRepo).saveGear(gear) } },
                            onCountBy = { by -> countBy = by; trainRequest = TrainRequest(mode, countBy = by); vscope.launch { c.drafts.update { it.copy(countBy = by.name) } } },
                            onMore = { close(); train(TrainRequest(mode, options = true, countBy = countBy)) },
                            onDone = close,
                        )
                    },
                    onVerify = { verify() },
                    now = c.clock::nowMillis,
                    onEditAvatar = { nav.navigate(AVATAR_EDIT) },
                    onPause = { nav.navigate(HubRoutes.PAUSE) },
                    showAthlete = debugRoute != "home_no_athlete",
                    goOn = {
                        com.esf.calisthenics.hub.GoOnTiles(c, go = { nav.navigate(it) }, onSkill = {
                            skillToOpen = it
                            trainTab = TrainTab.SKILLS
                            navTo(Dest.TRAIN)
                        })
                    },
                )
            }
            page(Dest.TRAIN.route) {
                val vm = viewModel { TrainingViewModel(c.observeAthlete, c.generateCircuit, c.completeWorkout, c.clock, c.sessions, c.drafts) }
                val lib = viewModel {
                    com.esf.calisthenics.feature.training.LibraryViewModel(
                        c.observeAthlete, com.esf.calisthenics.core.domain.usecase.LibraryUseCases(c.athleteRepo), c.clock,
                    )
                }
                // Debug builds only (see MainActivity): opens a running session or a finished one for the CI screenshots.
                if (debugRoute == "train_session" || debugRoute == "train_result") androidx.compose.runtime.LaunchedEffect(Unit) {
                    vm.state.first { it.circuit != null }
                    vm.selectMode(CircuitMode.STRENGTH); vm.start(); vm.startBlock()
                    if (debugRoute == "train_result") { vm.logRound(); vm.finishEarly(); vm.submit() }
                }
                // The whole session, done as planned. Run it at timescale 60 (the maximum), or the pace check flags it as rushed.
                if (debugRoute == "train_win") androidx.compose.runtime.LaunchedEffect(Unit) {
                    vm.state.first { it.circuit != null }
                    vm.selectMode(CircuitMode.STRENGTH); vm.start()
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
                    com.esf.calisthenics.feature.training.CameraCounter(com.esf.calisthenics.feature.assessment.PoseModel.installed(context)) { key, pose, cap, onDone, onCancel ->
                        com.esf.calisthenics.feature.assessment.CameraVerifiedPanel(key, pose, cap, null, onDone, onCancel)
                    }
                }
                val skills = viewModel { SkillsViewModel(c.observeAthlete, c.claimSkill, c.logSkillAttempt, c.clock) }
                androidx.compose.runtime.LaunchedEffect(skillToOpen) {
                    val id = skillToOpen ?: return@LaunchedEffect
                    skills.select(skills.state.first { it.rows.isNotEmpty() }.rows.firstOrNull { it.skill.id == id })
                    skillToOpen = null
                }
                TrainScreen(
                    trainTab, { trainTab = it }, vm, lib,
                    workout = {
                        TrainingScreen(
                            vm, lib, camera, trainRequest, onLoaded = { trainRequest = null },
                            adventure = { com.esf.calisthenics.hub.AdventureTile(c, go = { nav.navigate(it) }) },
                            onToday = { navTo(Dest.TODAY) }, onShare = { nav.navigate(HubRoutes.SHARE) },
                        )
                    },
                    skills = { SkillsScreen(skills, onTrain = { train(TrainRequest(circuit = it)) }) },
                    moves = { com.esf.calisthenics.feature.training.MovesScreen(lib, onStart = { train(TrainRequest(circuit = it)) }) },
                )
            }
            page(Dest.COMPETE.route) {
                val ranking = viewModel { RankingViewModel(c.observeLeaderboard, c.observeAthlete, c.challengeRival) }
                val world = viewModel { WorldViewModel(c.observeAthlete, c.recordAttempt, c.clock) }
                CompeteScreen(
                    competeTab, { competeTab = it },
                    ranking = { RankingScreen(ranking, onVerify = { verify() }, more = { com.esf.calisthenics.hub.RankingMore(c, onTournaments = { nav.navigate(HubRoutes.BATTLES) }, onVerify = { verify() }) }) },
                    friends = { com.esf.calisthenics.hub.FriendsScreen(c, go = { nav.navigate(it) }) },
                    records = { WorldScreen(world, official = { com.esf.calisthenics.hub.RecordAttemptTile(c, go = { nav.navigate(it) }) }) },
                )
            }
            page(HubRoutes.BATTLES) {
                val events = viewModel { EventsViewModel(c.observeAthlete, c.weeklyEvents, c.enterEvent, c.playEventMatch, c.clock) }
                EventsScreen(events, onVerify = { verify() }, onLeave = { nav.popBackStack() })
            }
            page(Dest.ME.route) {
                MeScreen(
                    c, go = { nav.navigate(it) }, onEditLook = { nav.navigate(AVATAR_EDIT) }, onAthlete = { nav.navigate(MY_ATHLETE) },
                    onVerify = { verify() }, onRetest = { nav.navigate(ASSESSMENT) },
                )
            }
            page(HubRoutes.ADVENTURE) { com.esf.calisthenics.hub.AdventureScreen(c, onBack = { nav.popBackStack() }, go = { nav.navigate(it) }) }
            page(HubRoutes.PRO) { ProScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.SHARE) { com.esf.calisthenics.hub.ShareScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.SHOP) { ShopScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.SEASON) { SeasonScreen(c, onBack = { nav.popBackStack() }, onPro = { nav.navigate(HubRoutes.PRO) }) }
            page(HubRoutes.CREW) { CrewScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.EVENTS) { com.esf.calisthenics.hub.OwnEventsScreen(c, onBack = { nav.popBackStack() }) }
            fun eventAt(place: String) { c.newEventPlace.value = place; nav.navigate(HubRoutes.EVENTS) }
            page(HubRoutes.NEAR) {
                com.esf.calisthenics.hub.NearYouScreen(c, onBack = { nav.popBackStack() }, onEvent = ::eventAt, onMap = { nav.navigate(HubRoutes.MAP) })
            }
            page(HubRoutes.MAP, full = true) { com.esf.calisthenics.hub.WorldMapScreen(c, onBack = { nav.popBackStack() }, onEvent = ::eventAt) }
            page(HubRoutes.WEEKLY) { WeeklyScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.PROFILE) { com.esf.calisthenics.hub.ProfileScreen(c, onBack = { nav.popBackStack() }, onPhoto = { nav.navigate(HubRoutes.PHOTO) }) }
            page(HubRoutes.LEVELS) { com.esf.calisthenics.hub.LevelScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.QUEST) { com.esf.calisthenics.hub.DailyQuestScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.PAUSE) { com.esf.calisthenics.hub.PauseScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.CASE) { com.esf.calisthenics.hub.CaseScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.GATES) {
                com.esf.calisthenics.hub.GatesScreen(c, onBack = { nav.popBackStack() }, onEnter = { train(TrainRequest(circuit = it)) })
            }
            page(HubRoutes.SQUAD) { com.esf.calisthenics.hub.SquadScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.MY_CASE) { com.esf.calisthenics.hub.MyCaseScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.RECORD, full = true) { RecordAttemptScreen(c, onBack = { nav.popBackStack() }) }
            page(HubRoutes.SETTINGS) {
                SettingsScreen(c, onBack = { nav.popBackStack() }, onBody = { nav.navigate(AVATAR_EDIT) }, onPause = { nav.navigate(HubRoutes.PAUSE) }, onDeleted = { nav.navigate(WELCOME) { popUpTo(0) { inclusive = true } } })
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
        if (start == Dest.TODAY.route) train(TrainRequest(goal ?: athlete.recommendedMode(), start = true, countBy = countBy))
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (debugRoute != null && ready.athlete != null && !debugRoute.startsWith(start)) {
            // Pages inside a tab have no route of their own.
            when (debugRoute) {
                "skills_path" -> { trainTab = TrainTab.SKILLS; skillToOpen = "muscle_up" }
                "skills_all" -> trainTab = TrainTab.SKILLS
                "train_moves" -> trainTab = TrainTab.MOVES
                "compete_friends" -> competeTab = CompeteTab.FRIENDS
                "compete_records" -> competeTab = CompeteTab.RECORDS
            }
            nav.navigate(
                when {
                    debugRoute.startsWith("train_") || debugRoute.startsWith("skills_") -> Dest.TRAIN.route
                    debugRoute.startsWith("compete_") -> Dest.COMPETE.route
                    else -> debugRoute
                },
            )
        }
    }
    // The app was closed in the middle of a workout: go straight back to it. Once, or turning the phone would do it again.
    var sessionChecked by rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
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
        if (debugRoute != null || athlete == null || start != Dest.TODAY.route || c.incomingChallenge.value != null || c.incomingEvent.value != null) return@LaunchedEffect
        val now = java.time.LocalDateTime.now()
        val open = c.sessions.load()?.resumable(c.clock.nowMillis(), athlete.workouts.maxOfOrNull { it.atMillis }) == true
        if (!open && c.voice.due(System.currentTimeMillis())) {
            checking = true
            c.voice.welcome(com.esf.calisthenics.core.domain.story.WelcomeLines.pick(athlete, c.clock.nowMillis() / com.esf.calisthenics.core.domain.growth.DAY_MS, now.hour), athlete.name, athlete.tier)
        }
    }
    if (checking) com.esf.calisthenics.hub.PassportCheck(c, onDone = { checking = false })
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { c.voice.stop() }
    // A challenge link opened the app: it waits under Compete, Friends.
    val incoming by c.incomingChallenge.collectAsState()
    androidx.compose.runtime.LaunchedEffect(incoming) {
        if (incoming != null && ready.athlete != null) {
            competeTab = CompeteTab.FRIENDS
            navTo(Dest.COMPETE)
        }
    }
    val event by c.incomingEvent.collectAsState()
    androidx.compose.runtime.LaunchedEffect(event) {
        if (event != null && ready.athlete != null) nav.navigate(HubRoutes.EVENTS) { launchSingleTop = true }
    }
}
