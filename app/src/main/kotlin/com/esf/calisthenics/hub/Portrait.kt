package com.esf.calisthenics.hub

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.avatar.AnimePortrait
import com.esf.calisthenics.core.domain.avatar.AvatarEngine

/** The athlete's own photo or drawn portrait in a circle, at the top of Today: the short way to Me. */
@Composable
fun PortraitButton(c: AppContainer, onOpen: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    val photo = profilePhoto(c, athlete)
    val spec = remember(athlete) { AvatarEngine.forAthlete(athlete) }
    Box(
        Modifier.size(48.dp).clip(CircleShape).border(2.dp, EsfColors.Accent, CircleShape).clickable(onClick = onOpen)
            .clearAndSetSemantics { contentDescription = "Open my page"; onClick { onOpen(); true } },
    ) { if (photo != null) photo(Modifier.fillMaxSize()) else AnimePortrait(spec, Modifier.fillMaxSize()) }
}
