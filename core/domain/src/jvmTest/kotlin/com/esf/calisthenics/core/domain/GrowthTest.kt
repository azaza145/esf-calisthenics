package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.avatar.AnimeEngine
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.growth.ChallengeLink
import com.esf.calisthenics.core.domain.growth.Cosmetics
import com.esf.calisthenics.core.domain.growth.Crews
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Entitlements
import com.esf.calisthenics.core.domain.growth.RewardedVideo
import com.esf.calisthenics.core.domain.growth.Season
import com.esf.calisthenics.core.domain.growth.StreakGuard
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.model.Archetype
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.CrewMember
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.ProEntitlement
import com.esf.calisthenics.core.model.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GrowthTest {
    private val now = Season.epochDay(2026, 12, 22) * DAY_MS + 3_600_000
    private val today = now / DAY_MS

    @Test fun calendar_round_trips() {
        assertEquals(Triple(2026, 12, 22), Season.civil(today))
        assertEquals(Triple(1970, 1, 1), Season.civil(0))
        assertEquals(Triple(2024, 2, 29), Season.civil(Season.epochDay(2024, 2, 29)))
        assertEquals("2026-12", Season.id(now))
        assertEquals(10, Season.daysLeft(now))
    }

    @Test fun weekly_challenge_is_the_same_for_everyone_and_changes_weekly() {
        val a = Weekly.current(now)
        assertEquals(a, Weekly.current(now + 3_600_000))
        val weeks = (0 until 12).map { Weekly.forWeek(a.week + it).id }.toSet()
        assertTrue("several challenges rotate", weeks.size >= 3)
        // 2026-12-21 is a Monday: a new week starts there.
        assertEquals(Weekly.weekIndex(Season.epochDay(2026, 12, 21)), Weekly.weekIndex(Season.epochDay(2026, 12, 27)))
        assertNotEquals(Weekly.weekIndex(Season.epochDay(2026, 12, 20)), Weekly.weekIndex(Season.epochDay(2026, 12, 21)))
    }

    @Test fun weekly_percentile_grows_with_score() {
        val c = Weekly.current(now)
        val ps = listOf(1, c.target / 2, c.target, c.target * 2).map { Weekly.percentile(c, it) }
        assertEquals(ps.sorted(), ps)
        assertTrue(ps.last() <= 99 && ps.first() >= 1)
    }

    @Test fun streak_freeze_covers_missed_days_only_when_enough() {
        val a = Athlete("a", "A", streakDays = 9, lastWorkoutEpochDay = today - 2)
        val r = StreakGuard.protect(a, GrowthState(streakFreezes = 1), today)
        assertEquals(1, r.savedDays)
        assertEquals(today - 1, r.athlete.lastWorkoutEpochDay)
        assertEquals(0, r.growth.streakFreezes)
        // Two missed days, one freeze: no protection (streak breaks normally).
        val b = a.copy(lastWorkoutEpochDay = today - 3)
        assertEquals(0, StreakGuard.protect(b, GrowthState(streakFreezes = 1), today).savedDays)
        // Trained yesterday: nothing to do.
        assertEquals(0, StreakGuard.protect(a.copy(lastWorkoutEpochDay = today - 1), GrowthState(), today).savedDays)
    }

    @Test fun rewarded_video_is_capped_and_hidden_for_pro_and_during_sessions() {
        var g = GrowthState()
        repeat(RewardedVideo.DAILY_CAP) {
            assertTrue(RewardedVideo.canOffer(g, today, now, inSession = false))
            g = RewardedVideo.grant(g, today, RewardedVideo.Reward.GEMS)
        }
        assertFalse(RewardedVideo.canOffer(g, today, now, inSession = false))
        assertEquals(RewardedVideo.GEMS * RewardedVideo.DAILY_CAP, g.gems)
        assertTrue("new day resets", RewardedVideo.canOffer(g, today + 1, now + DAY_MS, false))
        assertFalse(RewardedVideo.canOffer(GrowthState(), today, now, inSession = true))
        val pro = GrowthState(pro = ProEntitlement("esf_pro_monthly", now + DAY_MS))
        assertFalse(RewardedVideo.canOffer(pro, today, now, false))
    }

    @Test fun pro_expires_and_free_users_get_one_verified_test_a_week() {
        val pro = GrowthState(pro = ProEntitlement("esf_pro_yearly", now + 1000))
        assertTrue(Entitlements.isPro(pro, now))
        assertFalse(Entitlements.isPro(pro, now + 2000))
        var g = GrowthState()
        assertEquals(1, Entitlements.verifiesLeft(g, now))
        g = Entitlements.useVerify(g, now)
        assertEquals(0, Entitlements.verifiesLeft(g, now))
        assertEquals(1, Entitlements.verifiesLeft(g, now + 7 * DAY_MS))
    }

    @Test fun cosmetics_cost_gems_pro_items_need_pro() {
        val aura = Cosmetics.byId("aura_sakura")!!
        assertNull(Cosmetics.buy(GrowthState(gems = 10), aura, false))
        val bought = Cosmetics.buy(GrowthState(gems = 400), aura, false)!!
        assertEquals(100, bought.gems)
        assertTrue("aura_sakura" in bought.owned)
        val void = Cosmetics.byId("aura_void")!!
        assertNull(Cosmetics.buy(GrowthState(gems = 9999), void, false))
        assertNotNull(Cosmetics.buy(GrowthState(), void, true))
    }

    @Test fun season_rewards_claim_once_and_pro_track_needs_pro() {
        val r = Season.rewards()
        assertEquals(Season.LEVELS * 2, r.size)
        val free1 = r.first { it.level == 1 && !it.pro }
        val g = Season.claim(GrowthState(), free1, level = 1, isPro = false, now = now)!!
        assertNull("claimed twice", Season.claim(g, free1, 1, false, now))
        val pro5 = r.first { it.level == 5 && it.pro }
        assertNull(Season.claim(g, pro5, 5, isPro = false, now = now))
        assertTrue("aura_void" in Season.claim(g, pro5, 5, isPro = true, now = now)!!.owned)
        assertNull("level not reached", Season.claim(g, r.first { it.level == 9 && !it.pro }, 3, false, now))
    }

    @Test fun challenge_links_round_trip_and_reject_edits() {
        val p = ChallengeLink.Payload("Anwar Z", 1309, Tier.INTERMEDIATE, "pushups60", 42)
        val link = ChallengeLink.build(p)
        assertTrue(link.startsWith("esf://challenge?"))
        assertEquals(p, ChallengeLink.parse(link))
        assertNull(ChallengeLink.parse(link.replace("s=42", "s=99")))
        assertNull(ChallengeLink.parse("https://example.com"))
        val g = ChallengeLink.receive(GrowthState(), p, now)
        assertEquals(g, ChallengeLink.receive(g, p, now))
    }

    @Test fun crews_have_stable_codes_and_cap_members() {
        val c = Crews.create("Bar Brothers", CrewMember("Anwar", 1309, Tier.INTERMEDIATE, 40), now)
        assertEquals(6, c.code.length)
        assertEquals(c.code, Crews.code("Bar Brothers", now))
        var x = c
        repeat(20) { x = Crews.add(x, CrewMember("m$it", 1000, Tier.BEGINNER, 10)) }
        assertEquals(12, x.members.size)
        assertEquals(40 + 11 * 10, Crews.score(x))
    }

    @Test fun anime_look_is_deterministic_and_archetypes_differ() {
        val a = Athlete("id-1", "A", tier = Tier.LEGEND, verified = true)
        val s = AvatarEngine.forAthlete(a)
        assertEquals(AnimeEngine.look(s), AnimeEngine.look(s))
        assertEquals(3, AnimeEngine.look(s).aura)
        assertTrue(AnimeEngine.look(s).speedLines)
        val looks = Archetype.entries.map { AnimeEngine.look(s.copy(prefs = AvatarPrefs(archetype = it))) }
        assertEquals(5, looks.map { it.primary }.toSet().size)
        // Different athletes get different faces.
        val faces = (1..30).map { AnimeEngine.look(AvatarEngine.forAthlete(a.copy(id = "id-$it"))).code }.toSet()
        assertTrue(faces.size > 15)
    }
}
