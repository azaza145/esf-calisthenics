package com.esf.calisthenics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.feature.training.LibraryViewModel
import com.esf.calisthenics.feature.training.TrainingViewModel

enum class CompeteTab(val label: String) { RANKING("Ranking"), FRIENDS("Friends"), RECORDS("Records") }
enum class TrainTab(val label: String) { WORKOUT("Workout"), SKILLS("Skills"), MOVES("Moves") }

/** The three pages of a tab, always in the same place at the top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> TopTabs(tabs: List<T>, tab: T, label: (T) -> String, onTab: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 4.dp)) {
        tabs.forEachIndexed { i, t ->
            SegmentedButton(
                selected = t == tab,
                onClick = { onTab(t) },
                shape = SegmentedButtonDefaults.itemShape(i, tabs.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = EsfColors.Accent, activeContentColor = EsfColors.OnAccent,
                    inactiveContainerColor = EsfColors.Surface, inactiveContentColor = EsfColors.OnBackground,
                ),
                label = { Text(label(t), fontSize = cappedSp(14f), maxLines = 1, softWrap = false) },
            )
        }
    }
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
        TopTabs(CompeteTab.entries, tab, { it.label }, onTab)
        when (tab) {
            CompeteTab.RANKING -> ranking()
            CompeteTab.FRIENDS -> friends()
            CompeteTab.RECORDS -> records()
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
        if (top) TopTabs(TrainTab.entries, shown, { it.label }) { library.close(); onTab(it) }
        when (shown) {
            TrainTab.WORKOUT -> workout()
            TrainTab.SKILLS -> skills()
            TrainTab.MOVES -> moves()
        }
    }
}
