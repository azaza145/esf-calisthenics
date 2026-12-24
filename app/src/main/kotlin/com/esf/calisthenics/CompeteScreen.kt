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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfColors

enum class CompeteTab(val label: String) { RANKING("Ranking"), EVENTS("Events"), WORLD("World") }

/** One tab for everything competitive: Elo ladder, weekly events and the world-record ladder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompeteScreen(
    tab: CompeteTab,
    onTab: (CompeteTab) -> Unit,
    ranking: @Composable () -> Unit,
    events: @Composable () -> Unit,
    world: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 4.dp)) {
            CompeteTab.entries.forEachIndexed { i, t ->
                SegmentedButton(
                    selected = t == tab,
                    onClick = { onTab(t) },
                    shape = SegmentedButtonDefaults.itemShape(i, CompeteTab.entries.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = EsfColors.Accent, activeContentColor = EsfColors.OnAccent,
                        inactiveContainerColor = EsfColors.Surface, inactiveContentColor = EsfColors.OnBackground,
                    ),
                    label = { Text(t.label, fontSize = com.esf.calisthenics.core.designsystem.cappedSp(14f), maxLines = 1, softWrap = false) },
                )
            }
        }
        when (tab) {
            CompeteTab.RANKING -> ranking()
            CompeteTab.EVENTS -> events()
            CompeteTab.WORLD -> world()
        }
    }
}
