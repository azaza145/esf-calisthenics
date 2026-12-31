package com.esf.calisthenics.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.Backdrop
import com.esf.calisthenics.core.designsystem.ColorSet
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.EsfThemeState
import com.esf.calisthenics.core.designsystem.Palette
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.ThemeMode

/** Day or night, and the colours. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LookSettings() {
    val context = LocalContext.current
    SectionHeader("Theme")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeMode.entries.forEach { m -> FilterChip(EsfThemeState.mode == m, { EsfThemeState.save(context, m) }, label = { Text(m.title) }) }
    }
    SectionHeader("Colours")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ColorSet.entries.forEach { set ->
            FilterChip(
                EsfThemeState.colors == set, { EsfThemeState.save(context, set) }, label = { Text(set.title) },
                leadingIcon = {
                    val shown = if (set == ColorSet.AUTO) listOf(ColorSet.CALM, ColorSet.NEON, ColorSet.SUNSET, ColorSet.MYSTERY).map { Palette.of(it, EsfThemeState.dark).accent }
                    else Palette.of(set, EsfThemeState.dark).let { listOf(it.accent, it.cyan, it.sakura) }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { shown.forEach { Box(Modifier.size(9.dp).clip(CircleShape).background(it)) } }
                },
            )
        }
    }
    Text(EsfThemeState.colors.info, color = EsfColors.TextMuted, fontSize = 13.sp)
    SectionHeader("Behind the pages")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Backdrop.entries.forEach { b -> FilterChip(EsfThemeState.backdrop == b, { EsfThemeState.save(context, b) }, label = { Text(b.title) }) }
    }
    when (EsfThemeState.backdrop) {
        Backdrop.HALL -> "The clock in the window shows the real time."
        Backdrop.YARD -> "A park with bars, in the season and at the hour of your phone."
        Backdrop.PLAIN -> null
    }?.let { Text(it, color = EsfColors.TextMuted, fontSize = 13.sp) }
}
