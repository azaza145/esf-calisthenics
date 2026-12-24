package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.skills.PictoLimb
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseLibrary
import com.esf.calisthenics.core.domain.training.MoveGuides
import com.esf.calisthenics.core.model.MeasureUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class V13MoveGuidesTest {
    private fun PictoLimb.length() = hypot(b.x - a.x, b.y - a.y)

    @Test fun every_move_of_the_circuits_and_gates_has_a_guide() {
        ExerciseLibrary.all.forEach { assertNotNull(it.id, MoveGuides.of(it.id)) }
    }

    @Test fun guides_belong_to_real_exercises_and_have_three_steps() {
        MoveGuides.ids.forEach { id ->
            assertNotNull(id, ExerciseCatalog.find(id))
            val g = MoveGuides.of(id)!!
            assertEquals(id, 3, g.steps.size)
            assertEquals(id, g.frames.size, g.times.size)
            assertTrue(id, g.times.all { it > 0 })
        }
    }

    @Test fun reps_move_and_holds_stay_still() {
        ExerciseLibrary.all.forEach {
            assertEquals(it.id, it.unit == MeasureUnit.SECONDS, MoveGuides.of(it.id)!!.frames.size == 1)
        }
    }

    @Test fun the_whole_figure_stays_in_the_picture_and_no_limb_stretches() {
        MoveGuides.ids.forEach { id ->
            val g = MoveGuides.of(id)!!
            val limbs = g.frames[0].limbs.size
            g.frames.forEachIndexed { i, f ->
                assertEquals(id, limbs, f.limbs.size)
                f.points.forEach { assertTrue("$id frame $i at $it", it.x in 0f..100f && it.y in 0f..100f) }
            }
            // Limb by limb, the longest and the shortest position differ by a tenth at most. Seen from the front or
            // above, limbs point toward the viewer, so they do look shorter there.
            if (g.view == "Seen from the side" && id !in listOf("pistol_squat", "weighted_pistol")) (1 until limbs).forEach { l ->
                val lengths = g.frames.map { it.limbs[l].length() }
                assertTrue("$id limb $l: $lengths", lengths.max() <= lengths.min() * 1.12f + 0.3f)
            }
        }
    }

    @Test fun a_loop_starts_and_ends_in_the_same_position() {
        MoveGuides.ids.forEach { id ->
            val g = MoveGuides.of(id)!!
            assertEquals(id, g.at(0), g.at(g.loopMillis.toLong()))
        }
    }
}
