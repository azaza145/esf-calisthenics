package com.esf.calisthenics.hub

import com.esf.calisthenics.core.domain.OpenEdition
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.AppContainer
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.SectionHeader
import com.esf.calisthenics.core.designsystem.StatTile
import com.esf.calisthenics.core.designsystem.avatar.EliteColors
import com.esf.calisthenics.core.designsystem.avatar.ProfilePicture
import com.esf.calisthenics.core.designsystem.avatar.driveColor
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.growth.Cosmetics
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillPictograms
import com.esf.calisthenics.core.domain.story.EliteProfiles
import com.esf.calisthenics.core.domain.story.ProfileReading
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState

/** The rarest skill the athlete unlocked, for the picture. */
internal fun bestSkill(a: Athlete) = a.unlockedSkills.map { SkillCatalog.byId(it.skillId) }.maxByOrNull { it.rarity }

internal fun auraOf(g: GrowthState): Color? = Cosmetics.byId(g.equippedAura)?.let { Color(it.argb.toInt()) }

@Composable
fun ProfileScreen(c: AppContainer, onBack: () -> Unit, onPhoto: () -> Unit) {
    val athlete = athleteOf(c) ?: return
    ProfileContent(athlete, growthOf(c), c.clock.nowMillis() / DAY_MS, onBack, profilePhoto(c, athlete), onPhoto)
}

@Composable
internal fun ProfileContent(a: Athlete, g: GrowthState, today: Long, onBack: () -> Unit, photo: (@Composable (Modifier) -> Unit)? = null, onPhoto: () -> Unit = {}) {
    val r = remember(a, g, today) { EliteProfiles.of(a, g, today) }
    val spec = remember(a) { AvatarEngine.forAthlete(a) }
    val skill = remember(a) { bestSkill(a) }
    Screen("My progress", if (r.elite) "Elite profile" else a.name, onBack) {
        val back = if (r.elite) EliteColors.card else SolidColor(EsfColors.Surface)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(back).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProfilePicture(spec, r.personality.drive, Modifier.width(220.dp), r.elite, r.inventor, skill?.let { SkillPictograms.forSkill(it.id) }, auraOf(g), photo)
            TextButton(onClick = onPhoto) { Text("Change picture", color = if (r.elite) Color.White else EsfColors.Cyan) }
            ProfileTitles(r)
            Text("${a.tier.displayName} · Elo ${a.rating}", color = if (r.elite) Color.White else EsfColors.OnBackground, fontWeight = FontWeight.Bold)
            skill?.let { Text("Best skill: ${it.name}", color = if (r.elite) Color(0xFFD9B8BC) else EsfColors.TextMuted, fontSize = 13.sp) }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            StatTile("Elo", a.rating.toString(), Modifier.weight(1f), sub = if (a.verified) "Peak ${a.peakRating}" else "provisional", accent = EsfColors.Accent)
            StatTile("Streak", "${a.streakDays}d", Modifier.weight(1f), sub = if (Pauses.current(a) != null) "safe" else "+${a.streakDays.coerceAtMost(10) * 5}% XP")
            StatTile("XP", a.totalXp.toString(), Modifier.weight(1f), sub = "${a.workouts.size} workouts")
        }
        Text("❄ ${g.streakFreezes} streak freeze${if (g.streakFreezes == 1) "" else "s"} left", color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        SectionHeader("Training style")
        PersonalityCard(r.personality)
        SectionHeader("Badges")
        if (a.badges.isEmpty()) Text("None yet. They come with your training.", color = EsfColors.TextMuted)
        else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            a.badges.forEach { Pill("🏆 $it", EsfColors.Gold) }
        }
        SectionHeader("Last workouts")
        if (a.workouts.isEmpty()) Text("None yet.", color = EsfColors.TextMuted)
        a.workouts.take(5).forEach { LastWorkout(it) }
        SectionHeader(if (OpenEdition.on) "How it is earned in the normal version" else if (r.elite) "Elite, and why" else "The way to an elite profile")
        EsfCard(Modifier.fillMaxWidth()) {
            r.conditions.forEach {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(if (it.done) "✓" else "○", Modifier.width(24.dp), color = if (it.done) EsfColors.Win else EsfColors.TextMuted, fontWeight = FontWeight.Black)
                    Column(Modifier.weight(1f)) {
                        Text(it.label, fontWeight = FontWeight.SemiBold)
                        Text(it.now, color = EsfColors.TextMuted, fontSize = 13.sp)
                    }
                }
            }
            Text("Earned by training, never sold. It stays as long as the training does.", color = EsfColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        SectionHeader("Movements you created")
        EsfCard(Modifier.fillMaxWidth()) {
            if (r.inventions.isEmpty()) {
                Text("Create a movement in Train, Moves, Add my own. Describe it and train it on ${EliteProfiles.INVENTION_DAYS} days to become an Inventor.", color = EsfColors.TextMuted)
            }
            r.inventions.forEach { i ->
                Column(Modifier.padding(vertical = 5.dp)) {
                    Text(i.exercise.name, fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            i.proven -> "Inventor · trained on ${i.daysTrained} days"
                            !i.named -> "This name is already in the library. Give your movement its own name."
                            !i.described -> "Describe how to do it, in a sentence."
                            else -> "Trained on ${i.daysTrained} of ${EliteProfiles.INVENTION_DAYS} days"
                        },
                        color = if (i.proven) EsfColors.Win else EsfColors.TextMuted, fontSize = 13.sp,
                    )
                }
            }
            if (r.inventions.any { it.proven }) Text("The app compares names with its own library only. It can't tell if someone did it before you.", color = EsfColors.TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ProfileTitles(r: ProfileReading) {
    val drive = r.personality.drive
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
        if (r.elite) Title("ELITE", Brush.linearGradient(listOf(EliteColors.Ember, EliteColors.Blood)), Color.White)
        if (r.inventor) Title("INVENTOR", SolidColor(Color(0xFF123A55)), Color(0xFFBFE6FF))
        Title(drive.title.uppercase(), SolidColor(driveColor(drive).copy(alpha = 0.18f)), if (r.elite) Color.White else driveColor(drive))
    }
}

@Composable
private fun Title(text: String, back: Brush, color: Color) {
    Text(
        text, color = color, fontWeight = FontWeight.Black, fontSize = 11.sp, maxLines = 1,
        modifier = Modifier.padding(end = 6.dp, bottom = 6.dp).clip(RoundedCornerShape(50)).background(back).padding(horizontal = 9.dp, vertical = 4.dp),
    )
}
