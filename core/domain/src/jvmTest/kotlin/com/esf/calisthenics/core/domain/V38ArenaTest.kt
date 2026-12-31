package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.arena.Arena
import com.esf.calisthenics.core.domain.arena.ArenaPoints
import com.esf.calisthenics.core.domain.arena.Scanned
import com.esf.calisthenics.core.domain.arena.SealKey
import com.esf.calisthenics.core.domain.arena.Seals
import com.esf.calisthenics.core.domain.arena.Sha256
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Match
import com.esf.calisthenics.core.model.SetVerdict
import com.esf.calisthenics.core.model.Tier
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V38ArenaTest {
    /** The same as in the app (PhoneKey), without a phone. */
    private class Key : SealKey {
        private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        private val enc = Base64.getUrlEncoder().withoutPadding()
        override val public: String = enc.encodeToString(pair.public.encoded)
        override fun sign(text: String): String = enc.encodeToString(Signature.getInstance("SHA256withECDSA").run { initSign(pair.private); update(text.toByteArray()); sign() })
        override fun verify(public: String, text: String, signature: String): Boolean = runCatching {
            val k = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getUrlDecoder().decode(public)))
            Signature.getInstance("SHA256withECDSA").run { initVerify(k); update(text.toByteArray()); verify(Base64.getUrlDecoder().decode(signature)) }
        }.getOrDefault(false)
    }

    private val t0 = 1_798_000_000_000L
    private fun athlete(id: String, name: String) = Athlete(id = id, name = name, tier = Tier.ADVANCED, rating = 1500)
    private val lina = athlete("a1", "Lina")
    private val sam = athlete("b2", "Sam/!")
    private val orga = Key()

    private fun match(same: Boolean = true) = Arena.create("Park cup", "Noor", orga.public, same, listOf("pullup", "bar_dip"), 2, 60, t0)
    private fun Match.with(name: String) = Arena.join(this, name, now = t0)
    /** [start], [end]: seconds after the beginning. */
    private fun Match.did(player: String, x: String, n: Int, start: Int, end: Int) = Arena.count(this, player, x, n, t0 + start * 1000L, t0 + end * 1000L, "Camera")
    private fun Match.ok(id: Int, technique: Int = 100, range: Int = 100, adjust: Int = 0, why: String = "") = Arena.decide(this, id, SetVerdict.APPROVED, technique, range, adjust, why, t0 + 900_000)
    private fun worth(id: String) = ArenaPoints.worth(ExerciseCatalog.find(id)!!)

    @Test fun `the hash is the one everybody uses`() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Sha256.hex("abc"))
        listOf(0, 1, 55, 56, 63, 64, 65, 119, 1000).forEach { n ->
            val s = "é".repeat(n / 2) + "x".repeat(n % 2)
            assertEquals(MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }, Sha256.hex(s))
        }
    }

    @Test fun `every exercise is worth something, and harder ones more`() {
        ExerciseCatalog.builtIn.forEach { assertTrue(it.id, ArenaPoints.worth(it) >= 1.0) }
        assertTrue(worth("pullup") > worth("australian_row"))
        assertTrue(worth("full_planche") > worth("plank"))
        assertEquals(2 * worth("pullup"), ArenaPoints.worth(ExerciseCatalog.find("pullup")!!.copy(loadKg = 60.0)), 1e-9)
    }

    @Test fun `points come from difficulty, marks, chaining and rest, and each line says why`() {
        val m = match().with("Lina"); val p = m.players[0].id
        val one = m.did(p, "pullup", 10, 0, 30).ok(1)
        assertEquals((10 * worth("pullup")).toInt(), Arena.total(one, p))
        val dips = 10 * worth("bar_dip")
        fun second(start: Int) = Arena.total(one.did(p, "bar_dip", 10, start, start + 30).ok(2), p) - Arena.total(one, p)
        assertEquals("chained", (dips * 1.1).toInt(), second(38))
        assertEquals("allowed rest", dips.toInt(), second(90))
        assertEquals("30 s too long", (dips * 0.9).toInt(), second(120))
        assertEquals("never less than half", (dips * 0.5).toInt(), second(1000))
        val chained = one.did(p, "bar_dip", 10, 38, 68).ok(2)
        val rejected = Arena.decide(chained, 1, SetVerdict.REJECTED, reason = "no lockout", now = t0)
        assertEquals("a rejected set carries nothing", dips.toInt(), Arena.total(rejected, p))
        val marked = m.did(p, "pullup", 10, 0, 30).ok(1, technique = 70, range = 80)
        assertEquals(listOf("Big faults", "Short range"), Arena.breakdown(marked, marked.done[0]).lines.drop(1).map { it.label })
        assertEquals(Math.round(10 * worth("pullup") * 0.56).toInt(), Arena.total(marked, p))
        val same = Arena.create("x", "o", "k", true, listOf("pullup", "pullup"), 2, 60, t0).with("A")
        val twice = same.did(same.players[0].id, "pullup", 5, 0, 10).ok(1).did(same.players[0].id, "pullup", 5, 12, 20).ok(2)
        assertEquals("the same exercise is no chain", Arena.points(twice, twice.done[0]), Arena.points(twice, twice.done[1]))
    }

    @Test fun `added weight counts, only where there is some`() {
        val m = Arena.create("x", "o", "k", false, emptyList(), 3, 60, t0).with("A"); val p = m.players[0].id
        fun points(x: String, kg: Double) = Arena.count(m, p, x, 6, t0, t0 + 9_000, "Taps", kg).ok(1).let { Arena.total(it, p) }
        assertEquals(points("weighted_pullup", 0.0) * 1.5, points("weighted_pullup", 30.0).toDouble(), 1.0)
        assertEquals(points("pullup", 0.0), points("pullup", 30.0))
    }

    @Test fun `the judge must say why`() {
        val m = match().with("Lina").let { it.did(it.players[0].id, "pullup", 10, 0, 30) }
        fun problem(v: SetVerdict, adjust: Int = 0, why: String = "") = Arena.problem(m, m.done[0], v, 100, 100, adjust, why)
        assertNull(problem(SetVerdict.APPROVED))
        assertEquals("Say why it is rejected.", problem(SetVerdict.REJECTED))
        assertEquals("Say why it is rejected.", problem(SetVerdict.REJECTED, why = " . . . "))
        assertNull(problem(SetVerdict.REJECTED, why = "no lockout"))
        assertEquals("Say why the points change.", problem(SetVerdict.APPROVED, 3))
        assertNull(problem(SetVerdict.APPROVED, 3, "clean pause on top"))
        assertTrue(problem(SetVerdict.APPROVED, 1000, "my friend")!!.startsWith("At most"))
        assertEquals("nothing changes without a reason", m, m.ok(1, adjust = 3))
        val yes = m.ok(1)
        assertEquals("nor afterwards", yes, Arena.decide(yes, 1, SetVerdict.REJECTED, now = t0))
        val no = Arena.decide(yes, 1, SetVerdict.REJECTED, reason = "chin under the bar", now = t0 + 1)
        assertEquals(0, Arena.total(no, no.players[0].id))
        assertTrue(no.log.last().text, no.log.last().text.contains("(was ${Arena.total(yes, yes.players[0].id)}). Reason: chin under the bar"))
    }

    @Test fun `a wrong count is put right or done again, never in silence`() {
        val m = match().with("Lina").let { it.did(it.players[0].id, "pullup", 6, 0, 30) }
        assertEquals(m, Arena.recount(m, 1, 9, "", t0))
        val nine = Arena.recount(m.ok(1), 1, 9, "chin over the bar 9 times", t0)
        assertEquals(9, nine.done[0].amount); assertEquals(SetVerdict.WAITING, nine.done[0].verdict)
        assertTrue(nine.log.last().text.contains("from 6 to 9"))
        assertEquals(m, Arena.again(m, 1, "", t0))
        val again = Arena.again(m, 1, "the phone fell", t0)
        assertTrue(again.done.isEmpty() && Arena.intact(again) && again.log.size == m.log.size + 1)
        val two = m.did(m.players[0].id, "bar_dip", 5, 40, 60)
        assertEquals("only the last one", two, Arena.again(two, 1, "the phone fell", t0))
    }

    @Test fun `the log can't be changed without a trace`() {
        val m = match().with("Lina").with("Sam").let { it.did(it.players[0].id, "pullup", 10, 0, 30).ok(1) }
        assertEquals(5, m.log.size)
        assertTrue(Arena.intact(m))
        assertFalse(Arena.intact(m.copy(log = m.log.map { it.copy(text = it.text.replace("10", "20")) })))
        assertFalse(Arena.intact(m.copy(log = m.log - m.log[2])))
        assertTrue(Arena.report(m) { "now" }.contains("Log intact"))
    }

    @Test fun `athletes, turns, ranking and the end`() {
        var m = match(same = false).with("Lina").with("Sam").with("  lina ")
        assertEquals("the same name is the same person", 2, m.players.size)
        val (a, b) = m.players.map { it.id }
        assertNull("they choose", Arena.nextMove(m, a))
        assertEquals("pullup", match().with("X").let { Arena.nextMove(it, it.players[0].id) })
        m = m.did(a, "pistol_squat", 5, 0, 20).did(a, "plank", 60, 25, 85).did(a, "pullup", 5, 90, 99)
        assertEquals("two sets each", 2, Arena.of(m, a).size)
        assertEquals("Decide every set first.", Arena.open(m))
        assertEquals("unknown exercise", m, m.did(b, "nothing", 5, 0, 1))
        m = m.ok(1).ok(2)
        assertEquals(m, Arena.leave(m, a, t0))
        assertFalse(Arena.finished(m))
        m = Arena.close(m, t0 + 950_000)
        assertEquals(listOf(1, 2), Arena.ranking(m).map { it.rank })
        assertEquals("closed is closed", m, m.did(b, "pullup", 5, 0, 1).with("Z").ok(1, why = "again"))
    }

    private fun closed(key: Key, start: Match, number: String): Match {
        val m = Arena.join(start, "Lina", number, "k", Tier.ADVANCED, t0).with("Sam")
        return Arena.close(m.did(number, "pullup", 8, 0, 30).ok(1), t0 + 900_000)
    }

    @Test fun `a passport is read back, and a changed one is refused`() {
        val phone = Seals(Key()); val other = Seals(Key())
        val code = phone.passport(Passports.of(sam, GrowthState()), GrowthState(), t0)
        assertTrue("${code.length}", code.length < 420)
        val p = other.read("My passport: $code\nsee you", t0) as Scanned.PassportOf
        assertEquals("Sam/!", p.name); assertEquals(Passports.number("b2"), p.number); assertEquals(1500, p.elo)
        assertTrue(other.read(code.replace("ADVANCED", "LEGEND"), t0) is Scanned.Refused)
        assertTrue(other.read("https://example.com", t0) is Scanned.Refused)
        assertTrue("from the future", other.read(code, t0 - 90_000_000) is Scanned.Refused)
        // The first key seen for a number is the one that counts.
        val g = Seals.remember(GrowthState(), p)
        assertTrue(Seals.knownAs(g, p))
        assertFalse(Seals.knownAs(g, (other.read(other.passport(Passports.of(sam, GrowthState()), GrowthState(), t0), t0) as Scanned.PassportOf)))
    }

    @Test fun `a result goes into the right passport, once`() {
        val mine = Passports.number(lina.id)
        val code = Seals(orga).result(closed(orga, match(), mine), mine)!!
        val r = Seals(Key()).read(code, t0 + 1_000_000) as Scanned.ResultOf
        assertEquals(1, r.result.rank); assertEquals(2, r.result.of); assertEquals("Park cup", r.result.match)
        val g = Seals.keep(Seals.keep(GrowthState(), lina, r, "me")!!, lina, r, "me")!!
        assertEquals(1, g.matchResults.size)
        assertNull("somebody else's", Seals.keep(GrowthState(), sam, r, "me"))
        val alone = Seals.keep(GrowthState(), lina, r, orga.public)!!
        assertTrue("judged on my own phone: kept, but no stamp", alone.matchResults.single().own && Passports.stamps(lina, alone).none { it.title.startsWith("Match") })
        assertTrue(Passports.stamps(lina, g).any { it.title == "Match won" })
        assertNull("not closed", Seals(orga).result(match().with("Lina"), mine))
    }

    @Test fun `a judge needs a key of the organizer, for this match and this phone`() {
        val judge = Key(); val thief = Key(); val mine = Passports.number(lina.id)
        val access = Seals(orga).access(match(), judge.public, t0)
        assertTrue(Seals(thief).read(access, t0) is Scanned.Refused)
        assertTrue("too old", Seals(judge).read(access, t0 + 8 * 86_400_000L) is Scanned.Refused)
        val a = Seals(judge).read(access, t0) as Scanned.JudgeAccess
        val m = Seals.accept(GrowthState(), a, sam).matches.single()
        assertEquals(match().id, m.id); assertEquals(match().moves, m.moves); assertEquals("Sam/!", m.judge)
        val code = Seals(judge).result(closed(judge, m, mine), mine)!!
        assertTrue("${code.length}", code.length < 1200)
        assertTrue(Seals(Key()).read(code, t0 + 1_000_000) is Scanned.ResultOf)
        val fake = Seals(thief).result(closed(thief, m, mine), mine)!!
        assertEquals(Scanned.Refused("The judge of this result had no key for the match."), Seals(Key()).read(fake, t0 + 1_000_000))
        assertTrue(Seals(Key()).read(Seals(thief).result(closed(thief, match(), mine), mine)!!, t0 + 1_000_000) is Scanned.Refused)
        assertNotEquals(access, code)
    }

    @Test fun `a phone signs for one account of the worldwide board, and nobody can use it as a passport`() {
        val phone = Key()
        val code = Seals(phone).account("0b9e-1", Passports.number(lina.id), t0)
        val parts = code.split('/')
        assertEquals(listOf("ESF1", "A", "0b9e-1!${Passports.number(lina.id)}!${(t0 / 1000).toString(36)}", phone.public), parts.take(4))
        assertTrue(phone.verify(phone.public, parts.take(4).joinToString("/"), parts[4]))
        assertTrue(Seals(Key()).read(code, t0) is Scanned.Refused)
    }
}
