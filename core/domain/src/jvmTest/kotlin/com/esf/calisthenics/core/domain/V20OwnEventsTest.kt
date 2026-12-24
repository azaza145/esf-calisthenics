package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V20OwnEventsTest {
    private val now = 1_800_000_000_000L
    private val host = Athlete("1", "Anwar")
    private val sara = Athlete("2", "Sara & Co; été")
    private val ali = Athlete("3", "Ali")
    private val event = OwnEvents.create("Gym night 100%", AssessmentTest.PUSH_UPS, 7, host, now)

    @Test fun `invite, compete, send back, rank`() {
        // Sara pastes the whole message, does 30, sends it back.
        val sarasPhone = OwnEvents.receive(GrowthState(), OwnEvents.parse(OwnEvents.message(event, host, now))!!, sara)
        val joined = sarasPhone.ownEvents.single()
        assertEquals("Gym night 100%", joined.name)
        assertFalse(joined.mine)
        val done = OwnEvents.record(joined, sara, 30, measured = true, now = now + 1000)
        // The organizer already has their own 25 and Ali's 30, done later than Sara's.
        var g = OwnEvents.save(GrowthState(), OwnEvents.record(event, host, 25, false, now))
        val alis = OwnEvents.record(event.copy(mine = false), ali, 30, false, now + 5000)
        g = OwnEvents.receive(g, OwnEvents.parse(OwnEvents.link(alis))!!, host)
        g = OwnEvents.receive(g, OwnEvents.parse(OwnEvents.link(done))!!, host)
        val e = g.ownEvents.single()
        assertTrue(e.mine)
        assertEquals(listOf("Sara & Co; été", "Ali", "Anwar"), OwnEvents.ranking(e).map { it.name })
        assertTrue(OwnEvents.ranking(e).first().measured)
        assertEquals("a tie shares the rank", 1, OwnEvents.rank(e, OwnEvents.who(ali)))
        assertEquals(3, OwnEvents.rank(e, OwnEvents.who(host)))
        // The same link twice changes nothing.
        assertEquals(g, OwnEvents.receive(g, OwnEvents.parse(OwnEvents.link(done))!!, host))
    }

    @Test fun `edited links are refused`() {
        val link = OwnEvents.link(OwnEvents.record(event, host, 25, false, now))
        assertEquals(25, OwnEvents.parse(link)!!.results.single().value)
        assertNull(OwnEvents.parse(link.replace(".25.", ".99.")))
        assertNull(OwnEvents.parse("hello"))
        assertNull(OwnEvents.parse("esf://event?i=1&k=2"))
    }

    @Test fun `only the best result counts, and nothing after the end`() {
        var e = OwnEvents.record(event, host, 20, false, now)
        e = OwnEvents.record(e, host, 15, true, now + 1)
        assertEquals(20, e.results.single().value)
        e = OwnEvents.record(e, host, 40, true, now + 8 * DAY_MS)
        assertEquals(20, e.results.single().value)
        val late = event.copy(results = listOf(com.esf.calisthenics.core.model.OwnEventResult("x", "Late", 99, now + 9 * DAY_MS)))
        assertTrue(OwnEvents.receive(OwnEvents.save(GrowthState(), event), late, host).ownEvents.single().results.isEmpty())
    }

    @Test fun `a banned athlete stays out, on every phone`() {
        val withAli = OwnEvents.record(event, ali, 30, false, now)
        val sarasPhone = OwnEvents.receive(GrowthState(), OwnEvents.parse(OwnEvents.link(withAli))!!, sara)
        assertEquals(1, sarasPhone.ownEvents.single().results.size)
        val banned = OwnEvents.ban(withAli, OwnEvents.who(ali))
        assertTrue(banned.results.isEmpty())
        // Ali sends the result again: refused.
        val again = OwnEvents.parse(OwnEvents.link(OwnEvents.record(event.copy(mine = false), ali, 35, false, now + 5)))!!
        val host1 = OwnEvents.receive(OwnEvents.save(GrowthState(), banned), again, host)
        assertTrue(host1.ownEvents.single().results.isEmpty())
        // The organizer's next ranking takes Ali out on Sara's phone too.
        assertTrue(OwnEvents.receive(sarasPhone, OwnEvents.parse(OwnEvents.link(banned))!!, sara).ownEvents.single().results.isEmpty())
        // Back in after an unban.
        val back = OwnEvents.save(GrowthState(), OwnEvents.unban(banned, OwnEvents.who(ali)))
        assertEquals(35, OwnEvents.receive(back, again, host).ownEvents.single().results.single().value)
        // An athlete can't pass on a ban.
        assertFalse("&b=" in OwnEvents.link(banned.copy(mine = false)))
    }

    @Test fun `the chat button only opens known chat apps`() {
        assertEquals("https://chat.whatsapp.com/AbC123", OwnEvents.chatLink(" https://chat.whatsapp.com/AbC123 "))
        assertEquals("https://t.me/+abc", OwnEvents.chatLink("t.me/+abc"))
        listOf("", "https://evil.example/chat.whatsapp.com/x", "https://chat.whatsapp.com.evil.example/x", "http://t.me/a", "javascript:alert(1)", "https://t.me/")
            .forEach { assertNull(it, OwnEvents.chatLink(it)) }
        val e = OwnEvents.create("Talk", AssessmentTest.DIPS, 1, host, now, "https://discord.gg/xyz", " Aïn Diab, Casablanca ")
        assertEquals("https://discord.gg/xyz", OwnEvents.parse(OwnEvents.link(e))!!.chat)
        assertEquals("Aïn Diab, Casablanca", OwnEvents.parse(OwnEvents.message(e, host, now))!!.place)
    }

    @Test fun `a link can't change my own result or the event itself`() {
        val g = OwnEvents.save(GrowthState(), OwnEvents.record(event, host, 25, false, now))
        val fake = OwnEvents.record(event.copy(name = "Other", mine = false), host, 90, true, now + 1)
        val e = OwnEvents.receive(g, OwnEvents.parse(OwnEvents.link(fake))!!, host).ownEvents.single()
        assertEquals("Gym night 100%", e.name)
        assertEquals(25, e.results.single().value)
    }
}
