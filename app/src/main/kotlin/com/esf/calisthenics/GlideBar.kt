package com.esf.calisthenics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.cappedSp
import com.esf.calisthenics.core.designsystem.glidingPill
import com.esf.calisthenics.core.designsystem.sink

/** The bar at the bottom: the pill glides to the tab that is tapped, its icon jumps and the phone gives a light tick. */
@Composable
internal fun GlideBar(tabs: List<Pair<String, ImageVector>>, selected: Int, onTab: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    fun px(dp: Int) = with(density) { dp.dp.toPx() }
    Row(
        Modifier.fillMaxWidth().background(EsfColors.Surface).navigationBarsPadding().height(80.dp).selectableGroup()
            .glidingPill(selected, tabs.size, EsfColors.Accent, { minOf(px(64), it - px(6)) }, { px(32) }, { px(12) }),
    ) {
        tabs.forEachIndexed { i, (label, icon) ->
            val source = remember { MutableInteractionSource() }
            val on = i == selected
            val tint by animateColorAsState(if (on) EsfColors.OnAccent else EsfColors.TextMuted, label = "icon")
            Column(
                Modifier.weight(1f).fillMaxSize().selectable(on, source, null, role = Role.Tab) {
                    if (!on) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTab(i)
                }.sink(source, 0.9f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.padding(top = 12.dp).height(32.dp), contentAlignment = Alignment.Center) {
                    // The label under it already says the name.
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.jumpWhen(on))
                }
                LineText(
                    label, fontSize = cappedSp(12f), modifier = Modifier.padding(top = 4.dp),
                    color = if (on) EsfColors.OnBackground else EsfColors.TextMuted, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

/** The pages of a tab, always in the same place at the top. */
@Composable
internal fun GlideTabs(labels: List<String>, selected: Int, onTab: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 4.dp).height(48.dp).clip(CircleShape).background(EsfColors.Surface)
            .selectableGroup().glidingPill(selected, labels.size, EsfColors.Accent, { it - 8f }, { it - 8f }, { 4f }),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            val color by animateColorAsState(if (on) EsfColors.OnAccent else EsfColors.OnBackground, label = "tab")
            Box(
                Modifier.weight(1f).fillMaxSize().selectable(on, null, null, role = Role.Tab) {
                    if (!on) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTab(i)
                },
                contentAlignment = Alignment.Center,
            ) { Text(label, color = color, fontSize = cappedSp(14f, 1.1f), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        }
    }
}

@Composable
private fun Modifier.jumpWhen(on: Boolean): Modifier {
    val still = LocalReducedMotion.current
    val was = remember { booleanArrayOf(on) } // no jump when the bar first appears
    val scale = remember { Animatable(1f) }
    LaunchedEffect(on) {
        if (on && !was[0] && !still) { scale.snapTo(0.6f); scale.animateTo(1f, spring(0.35f, 500f)) }
        was[0] = on
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}
