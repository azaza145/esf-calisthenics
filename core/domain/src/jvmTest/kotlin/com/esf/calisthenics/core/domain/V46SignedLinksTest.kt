package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.arena.SealKey
import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.domain.growth.ChallengeLink
import com.esf.calisthenics.core.domain.growth.Clubs
import com.esf.calisthenics.core.domain.growth.Friends
import com.esf.calisthenics.core.domain.growth.LinkSeal
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.OwnEvent
import com.esf.calisthenics.core.model.SponsorBook
import com.esf.calisthenics.core.model.Tier
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Links between phones, and what somebody can do with a link that isn't theirs. */
class V46SignedLinksTest {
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

    private class Phone(id: String, name: String) {
        val me = Athlete(id = id, name = name, tier = Tier.ADVANCED, rating = 1500)
        val seal = LinkSeal(Key())
        var g = GrowthState()
    }

    private val now = 1_798_000_000_000L
    private val minute = 60_000L
    private val sara = Phone("s1", "Sara")
    private val ali = Phone("a2", "Ali")
    private val omar = Phone("o3", "Omar")
    private val thief = Phone("t4", "Thief")

    // --- the signature itself -------------------------------------------------------------------

    @Test fun `a signed link opens, and says which phone wrote it`() {
        val o = ali.seal.open("Hi!\n" + sara.seal.seal(Friends.message(Friends.me(sara.me, sara.g, now))) + "\nbye")
        assertFalse(o.changed)
        assertEquals(sara.seal.mine, o.by)
        assertEquals(86, o.by.length)
        assertEquals("Sara", Friends.parse(o.text, now)!!.name)
    }

    @Test fun `a changed or cut link is seen`() {
        val link = sara.seal.seal(Friends.link(Friends.me(sara.me, sara.g, now)))
        listOf(link.replace("n=Sara", "n=Lina"), link.dropLast(1), link.dropLast(40), link.substringBefore("&z="), "$link&e=4000", link.replace("&y=", "&y=A")).forEach {
            assertTrue(it, ali.seal.open(it).changed)
        }
    }

    @Test fun `an older link without a signature still opens`() {
        val o = ali.seal.open(Friends.message(Friends.me(sara.me, sara.g, now)))
        assertEquals("" to false, o.by to o.changed)
        assertEquals("Sara", Friends.parse(o.text, now)!!.name)
        assertFalse(ali.seal.open("no link here").changed)
    }

    @Test fun `a phone whose key store fails sends an unsigned link`() {
        val broken = object : SealKey {
            override val public: String get() = error("no key store")
            override fun sign(text: String): String = error("no key store")
            override fun verify(public: String, text: String, signature: String) = false
        }
        assertEquals("esf://friend?i=1", LinkSeal(broken).seal("esf://friend?i=1"))
    }

    // --- friends --------------------------------------------------------------------------------

    private fun Phone.news(at: Long) = seal.seal(Friends.link(Friends.me(me, g, at)))
    private fun Phone.reads(link: String, at: Long, sure: Boolean = false): Friends.Outcome {
        val o = seal.open(link)
        val (new, outcome) = Friends.receive(g, Friends.parse(o.text, at)!!.copy(key = o.by), me, sure)
        g = new
        return outcome
    }

    @Test fun `news under a friend's name from another phone changes nothing until the athlete says yes`() {
        assertEquals(Friends.Outcome.NEW, ali.reads(sara.news(now), now))
        val before = ali.g
        val fake = Friends.link(Friends.me(sara.me, sara.g, now + 5 * minute).copy(elo = 3999))
        assertEquals(Friends.Outcome.OTHER_PHONE, ali.reads(thief.seal.seal(fake), now + 5 * minute))
        // Taking the signature off doesn't help either.
        assertEquals(Friends.Outcome.OTHER_PHONE, ali.reads(fake, now + 5 * minute))
        assertEquals(before, ali.g)
        assertEquals(Friends.Outcome.UPDATED, ali.reads(sara.news(now + 6 * minute), now + 6 * minute))
        // A new phone, and a yes.
        val saras2nd = Phone("s1", "Sara")
        assertEquals(Friends.Outcome.OTHER_PHONE, ali.reads(saras2nd.news(now + 9 * minute), now + 9 * minute))
        assertEquals(Friends.Outcome.UPDATED, ali.reads(saras2nd.news(now + 9 * minute), now + 9 * minute, sure = true))
        assertEquals(saras2nd.seal.mine, ali.g.friends.single().key)
    }

    @Test fun `a friend followed before links were signed is known by their phone from the first signed one`() {
        ali.reads(Friends.link(Friends.me(sara.me, sara.g, now)), now)
        assertEquals("", ali.g.friends.single().key)
        assertEquals(Friends.Outcome.UPDATED, ali.reads(sara.news(now + minute), now + minute))
        assertEquals(sara.seal.mine, ali.g.friends.single().key)
    }

    // --- clubs ----------------------------------------------------------------------------------

    private fun Phone.board(at: Long) = seal.seal(Clubs.message(Clubs.fresh(g.crew!!, me, g, at), at, seal, Friends.idOf(me)))
    private fun Phone.crew(message: String, at: Long) = seal.open(message).also { assertFalse(it.changed) }.let { Clubs.parse(it.text, at, seal)!! }

    @Test fun `a member passes on the lines of others, but can't change them`() {
        sara.g = sara.g.copy(crew = Clubs.create("Bar Wolves", sara.me, sara.g, now))
        ali.g = Clubs.join(ali.g, ali.crew(sara.board(now), now), ali.me, now).first
        // Omar gets Sara's line from Ali, with Sara's own signature.
        omar.g = Clubs.join(omar.g, omar.crew(ali.board(now + minute), now + minute), omar.me, now + minute).first
        val line = omar.g.crew!!.members.first { it.name == "Sara" }
        assertEquals(sara.seal.mine, line.key)

        val at = now + 10 * minute
        val better = line.copy(weeklyScore = 9999, sentAtMillis = at)
        fun forged(l: com.esf.calisthenics.core.model.CrewMember) = thief.seal.seal(Clubs.link(omar.g.crew!!.copy(members = listOf(l)), at))
        // Sara's signature under other numbers, no signature, and the thief's own.
        assertNull(thief.seal.open(forged(better)).let { Clubs.parse(it.text, at, omar.seal) })
        val unsigned = omar.crew(forged(better.copy(key = "", seal = "")), at)
        assertEquals(Clubs.Outcome.NOTHING_NEW, Clubs.receive(omar.g, unsigned, omar.me, at).second)
        assertTrue(Clubs.moved(omar.g.crew!!, unsigned, Friends.idOf(omar.me)).isEmpty())
        val asSara = Clubs.parse(Clubs.link(omar.g.crew!!.copy(members = listOf(better)), at, thief.seal, better.id), at, omar.seal)!!
        val after = Clubs.receive(omar.g, asSara, omar.me, at).first
        assertEquals(line, after.crew!!.members.first { it.id == line.id })
        assertEquals(listOf("Sara"), Clubs.moved(after.crew!!, asSara, Friends.idOf(omar.me)).map { it.name })
        assertEquals(9999, Clubs.accept(after.crew!!, asSara.members.single()).members.first { it.id == line.id }.weeklyScore)
        // The real one still gets through.
        assertEquals(Clubs.Outcome.UPDATED, Clubs.receive(omar.g, omar.crew(sara.board(at), at), omar.me, at).second)
    }

    @Test fun `a line can't be carried into another club`() {
        sara.g = sara.g.copy(crew = Clubs.create("Bar Wolves", sara.me, sara.g, now))
        val link = ali.seal.open(sara.board(now)).text
        assertNull(Clubs.parse(link.replace(sara.g.crew!!.code, "ABC234"), now, ali.seal))
    }

    @Test fun `a board of signed lines still fits in one message`() {
        val phones = (1..20).map { Phone("m$it", "Youssef$it") }
        var g = GrowthState().let { it.copy(crew = Clubs.create("Bar Wolves", sara.me, it, now)) }
        phones.forEachIndexed { i, p ->
            p.g = p.g.copy(crew = g.crew)
            g = Clubs.receive(g, sara.crew(p.board(now + i * minute), now + i * minute), sara.me, now + i * minute).first
        }
        sara.g = g
        val message = sara.board(now + 30 * minute)
        assertTrue("${message.length}", message.length < 4096)
        val sent = ali.crew(message, now + 30 * minute).members
        assertTrue("${sent.size}", sent.size >= 10)
        assertEquals("Sara", sent.first().name)
        assertTrue(sent.all { it.key.isNotEmpty() })
    }

    @Test fun `news from a friend's other phone doesn't touch their line in the club`() {
        sara.g = sara.g.copy(crew = Clubs.create("Bar Wolves", sara.me, sara.g, now))
        ali.g = Clubs.join(ali.g, ali.crew(sara.board(now), now), ali.me, now).first
        val crew = ali.g.crew
        ali.reads(thief.seal.seal(Friends.link(Friends.me(sara.me, sara.g, now + 5 * minute).copy(elo = 3999))), now + 5 * minute)
        assertEquals(crew, ali.g.crew)
    }

    // --- events ---------------------------------------------------------------------------------

    private fun Phone.makes(chat: String = "") = OwnEvents.create("Beach  battle", AssessmentTest.PUSH_UPS, 7, me, now, chat, "Ain Diab", seal.mine).also { g = OwnEvents.save(g, it) }
    private fun Phone.sends(at: Long) = seal.seal(OwnEvents.message(g.ownEvents.first(), me, at, seal.mine))
    private fun Phone.gets(message: String, sure: Boolean = false): OwnEvents.Outcome {
        val o = seal.open(message)
        assertFalse(o.changed)
        val (new, outcome) = OwnEvents.take(g, OwnEvents.parse(o.text)!!, me, o.by, sure)
        g = new
        return outcome
    }
    private fun Phone.does(reps: Int, at: Long) { g = OwnEvents.save(g, OwnEvents.record(g.ownEvents.first(), me, reps, true, at)) }
    private val Phone.event: OwnEvent get() = g.ownEvents.first()
    private fun Phone.ranking() = OwnEvents.ranking(event).map { it.name to it.value }

    @Test fun `invitation, results and ranking, all signed`() {
        sara.makes("https://t.me/bar")
        assertEquals(OwnEvents.Outcome.TAKEN, ali.gets(sara.sends(now)))
        assertEquals("https://t.me/bar" to "Ain Diab", ali.event.chat to ali.event.place)
        assertFalse(ali.event.mine)
        // Ali invites Omar: the event is proven, although Ali didn't make it.
        assertEquals(OwnEvents.Outcome.TAKEN, omar.gets(ali.sends(now + minute)))
        ali.does(30, now + 2 * minute)
        omar.does(40, now + 3 * minute)
        assertEquals(OwnEvents.Outcome.TAKEN, sara.gets(ali.sends(now + 4 * minute)))
        assertEquals(OwnEvents.Outcome.TAKEN, sara.gets(omar.sends(now + 4 * minute)))
        assertEquals(OwnEvents.Outcome.TAKEN, ali.gets(sara.sends(now + 5 * minute)))
        assertEquals(listOf("Omar" to 40, "Ali" to 30), ali.ranking())
        // A better result from the same phone counts, and an older ranking doesn't come back over a newer one.
        val old = sara.sends(now + 6 * minute)
        omar.does(45, now + 7 * minute)
        sara.gets(omar.sends(now + 7 * minute))
        ali.gets(sara.sends(now + 8 * minute))
        assertEquals(OwnEvents.Outcome.OLDER, ali.gets(old))
        assertEquals(45, ali.ranking().first().second)
    }

    @Test fun `nobody else speaks for the organizer`() {
        sara.makes()
        ali.gets(sara.sends(now))
        val before = ali.g
        val fake = sara.event.copy(live = "https://twitch.tv/other", book = SponsorBook())
        val query = OwnEvents.link(fake, sara.me, sara.seal.mine, now + minute)
        assertEquals(OwnEvents.Outcome.NOT_THE_ORGANIZER, ali.gets(thief.seal.seal(query)))
        assertEquals(OwnEvents.Outcome.NOT_SIGNED, ali.gets(query))
        assertEquals(before, ali.g)
        // The thief's own key in the place of the organizer's, or other rules: that is another event.
        assertNull(OwnEvents.parse(OwnEvents.link(fake.copy(key = thief.seal.mine), thief.me, thief.seal.mine, now)))
        assertNull(OwnEvents.parse(OwnEvents.link(sara.event.copy(place = "Somewhere else"), sara.me, sara.seal.mine, now)))
        assertNull(OwnEvents.parse(OwnEvents.link(sara.event.copy(chat = "https://t.me/other"), sara.me, sara.seal.mine, now)))
    }

    @Test fun `an athlete only brings their own result`() {
        sara.makes()
        listOf(ali, omar, thief).forEach { it.gets(sara.sends(now)) }
        ali.does(30, now + minute)
        sara.gets(ali.sends(now + minute))
        // A link with somebody else's result in it.
        val both = OwnEvents.record(OwnEvents.record(thief.event, ali.me, 5000, true, now), thief.me, 20, true, now)
        sara.gets(thief.seal.seal(OwnEvents.link(both, thief.me, thief.seal.mine, now)))
        assertEquals(listOf("Ali" to 30, "Thief" to 20), sara.ranking())
        // The thief says that they are Ali.
        val asAli = thief.seal.seal(OwnEvents.link(both, ali.me, thief.seal.mine, now))
        assertEquals(OwnEvents.Outcome.OTHER_PHONE, sara.gets(asAli))
        assertEquals(30, sara.event.results.first { it.name == "Ali" }.value)
        // Somebody who only takes part leaves it to the organizer.
        omar.gets(sara.sends(now + 2 * minute))
        assertEquals(OwnEvents.Outcome.ASK_THE_ORGANIZER, omar.gets(asAli))
        // Ali does have a new phone: the organizer says so.
        assertEquals(OwnEvents.Outcome.TAKEN, sara.gets(asAli, sure = true))
        assertEquals("Ali" to 5000, sara.ranking().first())
    }

    @Test fun `a ban holds, and nobody can lift it with a link`() {
        sara.makes()
        ali.gets(sara.sends(now)); omar.gets(sara.sends(now))
        ali.does(30, now + minute)
        sara.gets(ali.sends(now + minute))
        sara.g = OwnEvents.save(sara.g, OwnEvents.ban(sara.event, OwnEvents.who(ali.me)))
        omar.gets(sara.sends(now + 2 * minute))
        listOf(sara, omar).forEach { it.gets(ali.sends(now + 3 * minute)); assertTrue(it.event.results.isEmpty()) }
    }

    @Test fun `after a move to a new phone the organizer takes part, and no longer signs the ranking`() {
        sara.makes()
        assertTrue(OwnEvents.organizes(sara.event, sara.seal.mine))
        assertFalse(OwnEvents.organizes(sara.event, thief.seal.mine))
        assertFalse("&m=1" in OwnEvents.link(sara.event, sara.me, thief.seal.mine, now))
    }

    @Test fun `long names and half letters keep the event readable`() {
        listOf("x".repeat(39) + " y", "x".repeat(39) + "\uD83D\uDCAA", "  é\n ").forEach { name ->
            val e = OwnEvents.create(name, AssessmentTest.DIPS, 1, sara.me, now + 999, "", "z".repeat(79) + "\uD83D\uDCAA", sara.seal.mine)
            assertEquals(e.id, OwnEvents.parse(OwnEvents.link(e, sara.me, sara.seal.mine, now))?.id)
        }
    }

    @Test fun `an event from before signatures works as it did`() {
        val old = OwnEvents.create("Old", AssessmentTest.PUSH_UPS, 7, sara.me, now)
        assertEquals(OwnEvents.Outcome.TAKEN, ali.gets(OwnEvents.link(OwnEvents.record(old, sara.me, 12, false, now))))
        assertEquals(OwnEvents.Outcome.TAKEN, ali.gets(sara.seal.seal(OwnEvents.link(OwnEvents.record(old, sara.me, 15, false, now)))))
        assertEquals(listOf("Sara" to 15), ali.ranking())
    }

    // --- challenges -----------------------------------------------------------------------------

    @Test fun `a challenge says whether it comes from the friend it names`() {
        ali.reads(sara.news(now), now)
        fun challenge(p: Phone, name: String) = ali.seal.open(p.seal.seal("Beat me! " + ChallengeLink.build(ChallengeLink.Payload(name, 1500, Tier.ADVANCED, "bar", 42)))).let { ChallengeLink.parse(it.text)!!.copy(key = it.by) }
        fun sender(p: ChallengeLink.Payload) = ChallengeLink.sender(ali.g, p.from, p.key)
        assertEquals(ChallengeLink.Sender.FRIEND, sender(challenge(sara, "Sara")))
        assertEquals(ChallengeLink.Sender.NOT_THAT_FRIEND, sender(challenge(thief, "sara ")))
        assertEquals(ChallengeLink.Sender.NOT_THAT_FRIEND, sender(challenge(thief, "Sara").copy(key = "")))
        assertEquals(ChallengeLink.Sender.UNKNOWN, sender(challenge(omar, "Omar")))
        assertEquals(sara.seal.mine, ChallengeLink.receive(ali.g, challenge(sara, "Sara"), now).inbox.single().key)
    }
}
