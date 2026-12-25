package com.esf.calisthenics

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esf.calisthenics.feature.training.LibraryViewModel
import com.esf.calisthenics.feature.training.TrainingViewModel

enum class CompeteTab(val label: String) { RANKING("Ranking"), FRIENDS("Friends"), RECORDS("Records") }
enum class TrainTab(val label: String) { WORKOUT("Workout"), SKILLS("Skills"), MOVES("Moves") }

/** The page that is shown under the tabs. The others wait to the left and the right of it. */
@Composable
private fun <T : Enum<T>> Side(shown: T, content: @Composable (T) -> Unit) {
    AnimatedContent(shown, Modifier.fillMaxSize(), transitionSpec = { PageMotion.side(if (targetState > initialState) 1 else -1) }, label = "side") { content(it) }
}

/** Everything against others: the Elo ranking and tournaments, friends and events, and the world records. */
@Composable
fun CompeteScreen(
    tab: CompeteTab,
    onTab: (CompeteTab) -> Unit,
    ranking: @Composable () -> Unit,
    friends: @Composable () -> Unit,
    records: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        GlideTabs(CompeteTab.entries.map { it.label }, tab.ordinal) { onTab(CompeteTab.entries[it]) }
        Side(tab) {
            when (it) {
                CompeteTab.RANKING -> ranking()
                CompeteTab.FRIENDS -> friends()
                CompeteTab.RECORDS -> records()
            }
        }
    }
}

/** Everything about training: today's workout, the skills and all the moves. A workout under way has the screen to itself. */
@Composable
fun TrainScreen(
    tab: TrainTab,
    onTab: (TrainTab) -> Unit,
    training: TrainingViewModel,
    library: LibraryViewModel,
    workout: @Composable () -> Unit,
    skills: @Composable () -> Unit,
    moves: @Composable () -> Unit,
) {
    val session by training.state.collectAsStateWithLifecycle()
    val list by library.state.collectAsStateWithLifecycle()
    val shown = if (session.inSession) TrainTab.WORKOUT else tab
    // Not over a page inside the tab, which has its own way back.
    val top = !session.inSession && (list.page == null || shown == TrainTab.SKILLS || (shown == TrainTab.MOVES && list.atList))
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (top) GlideTabs(TrainTab.entries.map { it.label }, shown.ordinal) { library.close(); onTab(TrainTab.entries[it]) }
        Side(shown) {
            when (it) {
                TrainTab.WORKOUT -> workout()
                TrainTab.SKILLS -> skills()
                TrainTab.MOVES -> moves()
            }
        }
    }
}
