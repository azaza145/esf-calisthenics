package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.avatar.AvatarPose
import com.esf.calisthenics.core.domain.avatar.AvatarRig
import com.esf.calisthenics.core.domain.avatar.Joint
import com.esf.calisthenics.core.model.Athlete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V4AvatarRigTest {
    private val base = AvatarEngine.forAthlete(Athlete("a1", "Test"))

    @Test fun standingBodyIsHumanSized() {
        val (lo, hi) = AvatarRig.bounds(AvatarRig.skeleton(base.copy(pose = AvatarPose.STANDING)))
        val height = hi.y - lo.y
        assertTrue("height $height lo $lo hi $hi", height in 1.5f..2.0f)
        assertTrue("lo $lo", lo.y >= -0.15f) // bounds are padded by the head radius
    }

    @Test fun chestFacesTheRightWayInEveryPose() {
        val expected = mapOf(
            AvatarPose.STANDING to Triple(0f, 0f, 1f),
            AvatarPose.FRONT_LEVER to Triple(0f, 1f, 0f),
            AvatarPose.PLANCHE to Triple(0f, -1f, 0f),
        )
        expected.forEach { (pose, dir) ->
            val f = AvatarRig.frame(AvatarRig.skeleton(base.copy(pose = pose)))
            val dot = f.forward.x * dir.first + f.forward.y * dir.second + f.forward.z * dir.third
            assertTrue("$pose forward=${f.forward}", dot > 0.7f)
        }
    }

    @Test fun everyPoseHasAllJointsAndFrameIsOrthonormal() {
        AvatarPose.entries.forEach { pose ->
            val k = AvatarRig.skeleton(base.copy(pose = pose))
            assertEquals(Joint.entries.size, k.joints.size)
            val f = AvatarRig.frame(k)
            assertEquals(1f, f.forward.length(), 1e-3f)
            assertEquals(0f, AvatarRig.dot(f.up, f.across), 1e-3f)
            assertTrue(AvatarRig.segments(base.copy(pose = pose), k).isNotEmpty())
        }
    }

    @Test fun strongerPushMeansWiderShoulders() {
        val narrow = AvatarRig.shoulderHalf(base.copy(shoulders = 0.85f))
        val wide = AvatarRig.shoulderHalf(base.copy(shoulders = 1.25f))
        assertTrue(wide > narrow)
    }

    @Test fun differentAthletesLookDifferent() {
        val a = AvatarEngine.forAthlete(Athlete("athlete-1", "A"))
        val b = AvatarEngine.forAthlete(Athlete("athlete-2", "B"))
        // Each athlete id seeds its own variation (hair colour, default look), even before any training.
        assertNotEquals(a.seed, b.seed)
        assertTrue(AvatarEngine.describe(a).isNotBlank())
    }
}
