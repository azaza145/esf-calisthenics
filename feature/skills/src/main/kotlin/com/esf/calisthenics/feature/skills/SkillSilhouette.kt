package com.esf.calisthenics.feature.skills

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.challenge.SkillSilhouette
import com.esf.calisthenics.core.domain.skills.SkillPictograms
import com.esf.calisthenics.core.domain.skills.SkillStatus

/**
 * The skill's badge: its silhouette in black on the rarity colour.
 * Locked skills are greyed with a lock, unlocked ones get a check, hidden ones stay "?".
 */
@Composable
fun SkillBadge(row: SkillRow, size: Dp) {
    val pic = SkillPictograms.forSkill(row.skill.id)
    val hidden = row.status == SkillStatus.Hidden
    val locked = row.status is SkillStatus.Locked
    val label = when {
        hidden -> "Hidden skill"
        locked -> "${row.skill.name}, locked"
        row.status == SkillStatus.Unlocked -> "${row.skill.name}, unlocked"
        else -> "${row.skill.name}, available"
    }
    Box(Modifier.size(size).semantics { contentDescription = label }) {
        Box(
            Modifier.matchParentSize().alpha(if (locked || hidden) 0.45f else 1f)
                .clip(RoundedCornerShape(size * 0.24f))
                .background(EsfColors.rarityBrush(row.skill.rarity)),
            contentAlignment = Alignment.Center,
        ) {
            if (hidden || pic == null) {
                Icon(Icons.Filled.QuestionMark, null, tint = Color.Black, modifier = Modifier.size(size * 0.5f))
            } else {
                SkillSilhouette(pic, Modifier.matchParentSize().padding(size * 0.06f), color = if (locked) Color(0xFF2B2B33) else Color.Black)
            }
        }
        val corner = when {
            locked -> Icons.Filled.Lock to EsfColors.Surface
            row.status == SkillStatus.Unlocked -> Icons.Filled.Check to Color(0xFF8BC34A)
            else -> null
        }
        corner?.let { (icon, bg) ->
            val d = (size * 0.32f).coerceAtLeast(16.dp)
            Box(
                Modifier.align(Alignment.BottomEnd).size(d).clip(CircleShape).background(bg)
                    .border(1.5.dp, Color.Black.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = if (locked) Color.White else Color.Black, modifier = Modifier.size(d * 0.62f))
            }
        }
    }
}
