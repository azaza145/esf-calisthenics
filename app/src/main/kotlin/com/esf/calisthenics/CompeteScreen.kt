package com.esf.calisthenics

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

enum class CompeteTab(val label: String) { PEOPLE("People"), RANKING("Ranking"), EVENTS("Events"), WORLD("World") }

/** One tab for everything competitive: real people, Elo ladder, weekly events and the world-record ladder. The four pages lie side by side. */
@Composable
fun CompeteScreen(
    tab: CompeteTab,
    onTab: (CompeteTab) -> Unit,
    people: @Composable () -> Unit,
    ranking: @Composable () -> Unit,
    events: @Composable () -> Unit,
    world: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        GlideTabs(CompeteTab.entries.map { it.label }, tab.ordinal) { onTab(CompeteTab.entries[it]) }
        AnimatedContent(tab, Modifier.fillMaxSize(), transitionSpec = { PageMotion.side(if (targetState > initialState) 1 else -1) }, label = "side") {
            when (it) {
                CompeteTab.PEOPLE -> people()
                CompeteTab.RANKING -> ranking()
                CompeteTab.EVENTS -> events()
                CompeteTab.WORLD -> world()
            }
        }
    }
}
