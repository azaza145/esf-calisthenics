package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillPictograms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V6SkillPictogramTest {
    @Test fun everySkillHasASilhouette() {
        SkillCatalog.skills.forEach { assertNotNull("no pictogram for ${it.id}", SkillPictograms.forSkill(it.id)) }
    }

    @Test fun silhouettesFitTheirBox() {
        SkillPictograms.ids.forEach { id ->
            val pic = SkillPictograms.forSkill(id)!!
            pic.points.forEach { pt -> assertTrue("$id $pt", pt.x in 0f..100f && pt.y in 0f..100f) }
            assertTrue(id, pic.limbs.size >= 6 && pic.props.isNotEmpty())
        }
    }

    @Test fun silhouettesAreDistinct() {
        val all = SkillPictograms.ids.map { SkillPictograms.forSkill(it)!! }
        assertEquals(all.size, all.toSet().size)
    }
}
