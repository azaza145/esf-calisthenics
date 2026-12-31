package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.AthleteReport
import com.esf.calisthenics.core.domain.growth.Entitlements
import com.esf.calisthenics.core.domain.growth.Plan
import com.esf.calisthenics.core.domain.growth.ProFeature
import com.esf.calisthenics.core.domain.growth.UnlockCode
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MatchResult
import com.esf.calisthenics.core.model.ProEntitlement
import com.esf.calisthenics.core.model.Tier
import java.io.File
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V39PlansTest {
    private val now = 1_798_500_000_000L
    private val kai = Passports.number("ci")
    /** Made by tools/unlock/unlock.py with the key of the tests. */
    private val key = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEGsAGrjLfTVYEpmoO05XjwCQKdniy6LBEuLcQwQeAIpWSF9jtErgVInsjg1lMEZJl1INC660ji5PKZzTaTZbYlg"
    private val pro = "ESF1/U/esf_pro!4070908800!ESF-ATRS-NB7T!TEST%201!1798400000/MEYCIQCruiYxwL_LHIy8C24EK3p5otrj193gbqwjqgJJJs1wkQIhANaFw_LRiqsliWBPQyniiMc6HhB0RZQU1DrFKzdfpehu"
    private val ultra = "ESF1/U/esf_ultra!4070908800!ESF-ATRS-NB7T!TEST%201!1798400000/MEQCIELWND2-sBaOurGzt6urG2XYjFbKEh9HMBibwFxUqrHIAiAzXF3F0PlxYYH9Eh_pStL_NyH3aXu9rsdsKskOXIRQfw"
    private val pass = "ESF1/U/esf_organizer_pass!4070908800!ESF-ATRS-NB7T!TEST%201!1798400000/MEYCIQDhIW2mmuwqRqGD_VdUUnQeJK4I62bteJmiWgl_LvCaGQIhAPxutagPEGif3j3ee4GW3WnLle14Vjx4V9FU9V5LwTA3"
    private val codes = UnlockCode(key, ::signed)
    private fun signed(public: String, text: String, signature: String): Boolean =
        runCatching {
            val k = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getUrlDecoder().decode(public)))
            Signature.getInstance("SHA256withECDSA").run { initVerify(k); update(text.toByteArray()); verify(Base64.getUrlDecoder().decode(signature)) }
        }.getOrDefault(false)
    private fun GrowthState.use(code: String) = codes.use(this, codes.read(code, kai, now).unlock!!, now)

    @Test fun `each plan holds the ones before it`() {
        fun has(g: GrowthState) = ProFeature.entries.filter { Entitlements.has(g, it, now) }.toSet()
        val free = GrowthState(); val p = free.use(pro); val u = free.use(ultra)
        assertEquals(Plan.FREE, Entitlements.plan(free, now)); assertTrue(has(free).isEmpty())
        assertEquals(Plan.PRO, Entitlements.plan(p, now)); assertEquals(ProFeature.entries.filter { it.plan == Plan.PRO }.toSet(), has(p))
        assertEquals(Plan.ULTRA, Entitlements.plan(u, now)); assertEquals(ProFeature.entries.toSet(), has(u))
        assertEquals("the pass opens the organizer tools, nothing else", setOf(ProFeature.ORGANIZER), has(free.use(pass)))
        assertEquals("the free first version has everything", Plan.ULTRA, Entitlements.plan(GrowthState(pro = ProEntitlement("esf_pro", null, source = Entitlements.INCLUDED)), now))
        assertEquals("bought before Ultra existed", Plan.PRO, Entitlements.plan(GrowthState(pro = ProEntitlement("esf_pro", null)), now))
    }

    @Test fun `a code opens its plan on its passport until its day`() {
        val a = codes.read("Thank you! Your code:\n$ultra\nESF", kai, now)
        assertEquals("esf_ultra", a.unlock!!.productId); assertEquals("TEST 1", a.unlock!!.order)
        assertEquals("This code is for passport $kai. Yours is ESF-2222-2222.", codes.read(ultra, "ESF-2222-2222", now).problem)
        assertEquals("This code has run out.", codes.read(ultra, kai, 4_070_908_800_000L).problem)
        assertTrue(codes.read(ultra, kai, now - 40 * 86_400_000L).problem!!.startsWith("The date of this phone"))
        listOf(ultra.replace("ultra", "pro"), pro.replace("4070908800", "4070908801"), ultra.dropLast(4), "hello", "").forEach { assertNull(it, codes.read(it, kai, now).unlock) }
        assertNull("no seller in this build", UnlockCode("") { _, _, _ -> true }.read(ultra, kai, now).unlock)
    }

    @Test fun `a code never takes anything away, and a false one doesn't last`() {
        val u = GrowthState().use(ultra)
        assertEquals("Pro after Ultra", u, u.use(pro))
        assertEquals("twice", u, u.use(ultra))
        assertEquals(Plan.ULTRA, Entitlements.plan(GrowthState().use(pro).use(ultra), now))
        assertEquals(u, codes.check(u, kai, now))
        assertNull("written into the file by hand", codes.check(GrowthState(pro = ProEntitlement("esf_ultra", null, source = "code")), kai, now).pro)
        assertNull("copied from another athlete", codes.check(u, "ESF-2222-2222", now).pro)
        val play = GrowthState(pro = ProEntitlement("esf_pro", now + 1))
        assertEquals("another source is left alone", play, codes.check(play, kai, now))
    }

    @Test fun `the server's code is read like the seller's, and a run out plan can renew itself`() {
        // Written by server/supabase/functions/code (node test.ts print), with its throwaway key.
        val server = "ESF1/U/esf_pro!4070908800!ESF-ATRS-NB7T!txn_01k9ppwf885xk7azx0xgnp6kp1!1798400000/MEUCIQCMnhElEUOPTKToh_tInpbN07Yeb4N5dNBtA_IEDyko9QIgdxIFX4aCpMfqxILOTTuIW97rRTF22cBxJ0rpxaeWBjU"
        val its = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1UZo50VjhXgTEG_zvcqGvlZ0Uir-RPc4xgx107eOQ8ZRpFIyNns34ZmUk1SXFJaRsG8GTlIfNYJ8go9ZPgoEYw"
        val shop = UnlockCode(its, ::signed)
        val order = "txn_01k9ppwf885xk7azx0xgnp6kp1"; val end = 4_070_908_800_000L; val day = 86_400_000L
        val g = shop.use(GrowthState(), shop.read(server, kai, now).unlock!!, now)
        assertEquals(order, g.pro!!.orderId)
        assertTrue("months to go", shop.due(g, now).isEmpty())
        assertEquals(listOf(order), shop.due(g, end - day))
        // Opened without internet after its day: closed, but still there to be renewed.
        val late = shop.check(g, kai, end + 5 * day)
        assertEquals(g, late); assertEquals(Plan.FREE, Entitlements.plan(late, end + 5 * day)); assertEquals(listOf(order), shop.due(late, end + 5 * day))
        assertTrue("long over", shop.due(late, end + 61 * day).isEmpty())
        assertNull("an end written by hand", shop.check(g.copy(pro = g.pro!!.copy(expiresAtMillis = end + 90 * day)), kai, end + day).pro)
        assertTrue("a code made by hand has no order at Paddle", codes.due(GrowthState().use(ultra), end - day).isEmpty())
    }

    @Test fun `the report says what is known, and nothing private`() {
        val file = listOf("../../.github/fixtures/athlete.json", ".github/fixtures/athlete.json").map(::File).first { it.exists() }
        val a = Json { ignoreUnknownKeys = true }.decodeFromString(Athlete.serializer(), file.readText())
        val g = GrowthState(matchResults = listOf(MatchResult("m", "Park cup", 42, 1, 3, "Noor", now), MatchResult("n", "Alone", 9, 1, 1, "Kai", now, own = true)))
        val r = AthleteReport.of(a, g, now)
        val text = r.joinToString("\n") { s -> s.title + "\n" + s.lines.joinToString("\n") { it.text } + "\n" + s.source }
        assertTrue(text, "Pull-ups: 11 reps" in text || "11 reps" in text)
        assertTrue("Park cup: #1 of 3, 42 points, judge Noor" in text); assertFalse("judged by oneself", "Alone" in text)
        assertTrue(r.all { it.lines.isNotEmpty() && it.source.isNotBlank() })
        listOf("kg body", "height", "weight:", "years old").forEach { assertFalse(it, it in text) }
        val new = AthleteReport.of(Athlete(id = "x", name = "New", tier = Tier.BEGINNER), GrowthState(), now)
        assertEquals("nothing done, nothing claimed", listOf("The athlete"), new.map { it.title })
    }
}
