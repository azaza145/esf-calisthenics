package com.esf.calisthenics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.map
import com.esf.calisthenics.core.designsystem.EsfColors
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
}

private const val ASSESSMENT = "assessment"
private const val VERIFY = "verify"
private const val AVATAR_NEW_HOME = "avatar_new_home"
private const val AVATAR_NEW_VERIFY = "avatar_new_verify"
private const val AVATAR_EDIT = "avatar_edit"
private const val WELCOME = "welcome"
private const val MY_ATHLETE = "my_athlete"
private val NO_BAR = setOf(ASSESSMENT, VERIFY, AVATAR_NEW_HOME, AVATAR_NEW_VERIFY, AVATAR_EDIT, WELCOME, MY_ATHLETE)

private class Loaded(val athlete: Athlete?)

@Composable
fun EsfApp(c: AppContainer) {
    // null until the athlete file has been read once.
    val load by remember { c.observeAthlete().map { Loaded(it) } }.collectAsState(initial = null)
    val ready = load
    if (ready == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val start = remember {
        when {
            ready.athlete == null -> WELCOME
            ready.athlete.isAssessed != true -> ASSESSMENT
            ready.athlete.prefs == null -> AVATAR_NEW_HOME // existing athletes design their character once
            else -> Dest.HOME.route
        }
    }

    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    var pendingMode by remember { mutableStateOf<CircuitMode?>(null) }
    var competeTab by remember { mutableStateOf(CompeteTab.RANKING) }

    Scaffold(
        containerColor = EsfColors.Background,
        bottomBar = {
            if (route != null && route !in NO_BAR) {
                NavigationBar(containerColor = EsfColors.Surface) {
                    Dest.entries.forEach { d ->
                        NavigationBarItem(
                            selected = route == d.route,
                            onClick = {
                                nav.navigate(d.route) {
                                    popUpTo(Dest.HOME.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(d.icon, contentDescription = d.label) },
                            label = { Text(d.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EsfColors.OnAccent,
                                indicatorColor = EsfColors.Accent,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = start,
            modifier = Modifier.padding(padding),
        ) {
            composable(WELCOME) {
                OnboardingScreen(onStart = { prefs ->
                    c.pendingPrefs = prefs
                    nav.navigate(ASSESSMENT) { popUpTo(0) { inclusive = true } }
                })
            }
            composable(ASSESSMENT) {
                val vm = viewModel { AssessmentViewModel(c.submitAssessment, c.observeAthlete) }
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                // Preferences picked during onboarding are saved as soon as the athlete exists.
                fun next(withPrefs: String, without: String) {
                    val pending = c.pendingPrefs
                    if (pending == null) {
                        nav.navigate(without) { popUpTo(0) { inclusive = true } }
                    } else scope.launch {
                        c.savePrefs(pending)
                        c.pendingPrefs = null
                        nav.navigate(withPrefs) { popUpTo(0) { inclusive = true } }
                    }
                }
                AssessmentScreen(
                    vm,
                    onFinished = { next(Dest.HOME.route, AVATAR_NEW_HOME) },
                    onVerify = { next(VERIFY, AVATAR_NEW_VERIFY) },
                )
            }
            composable(MY_ATHLETE) {
                val vm = viewModel { HomeViewModel(c.observeAthlete, c.acknowledgeLook) }
                MyAthleteScreen(vm, onBack = { nav.popBackStack() }, onEdit = { nav.navigate(AVATAR_EDIT) })
            }
            listOf(AVATAR_NEW_HOME, AVATAR_NEW_VERIFY, AVATAR_EDIT).forEach { r ->
                composable(r) {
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
            composable(VERIFY) {
                val vm = viewModel { VerificationViewModel(c.observeAthlete, c.verifyLevel, c.clock) }
                VerificationScreen(vm, onDone = {
                    nav.navigate(Dest.HOME.route) { popUpTo(0) { inclusive = true } }
                })
            }
            composable(Dest.HOME.route) {
                val vm = viewModel { HomeViewModel(c.observeAthlete, c.acknowledgeLook) }
                HomeScreen(
                    vm,
                    onTrain = { mode ->
                        pendingMode = mode
                        nav.navigate(Dest.TRAIN.route) { launchSingleTop = true }
                    },
                    onRetest = { nav.navigate(ASSESSMENT) },
                    onVerify = { nav.navigate(VERIFY) },
                    now = c.clock::nowMillis,
                    onEditAvatar = { nav.navigate(AVATAR_EDIT) },
                    onMyAthlete = { nav.navigate(MY_ATHLETE) },
                    onWorld = {
                        competeTab = CompeteTab.WORLD
                        nav.navigate(Dest.COMPETE.route) {
                            popUpTo(Dest.HOME.route) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(Dest.TRAIN.route) {
                val vm = viewModel { TrainingViewModel(c.observeAthlete, c.generateCircuit, c.completeWorkout, c.clock) }
                TrainingScreen(vm, pendingMode)
            }
            composable(Dest.COMPETE.route) {
                val ranking = viewModel { RankingViewModel(c.observeLeaderboard, c.observeAthlete, c.challengeRival) }
                val events = viewModel { EventsViewModel(c.observeAthlete, c.weeklyEvents, c.enterEvent, c.playEventMatch, c.clock) }
                val world = viewModel { WorldViewModel(c.observeAthlete, c.recordAttempt, c.clock) }
                CompeteScreen(
                    competeTab, { competeTab = it },
                    ranking = { RankingScreen(ranking, onVerify = { nav.navigate(VERIFY) }) },
                    events = { EventsScreen(events, onVerify = { nav.navigate(VERIFY) }) },
                    world = { WorldScreen(world) },
                )
            }
            composable(Dest.SKILLS.route) {
                val vm = viewModel { SkillsViewModel(c.observeAthlete, c.claimSkill, c.logSkillAttempt, c.clock) }
                SkillsScreen(vm)
            }
        }
    }
}
