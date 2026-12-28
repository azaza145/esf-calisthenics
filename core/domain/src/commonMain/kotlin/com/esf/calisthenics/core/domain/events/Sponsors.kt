package com.esf.calisthenics.core.domain.events

import com.esf.calisthenics.core.domain.growth.ChallengeLink
import com.esf.calisthenics.core.model.MoneyLine
import com.esf.calisthenics.core.model.OwnEvent
import com.esf.calisthenics.core.model.SponsorBook

/**
 * Open accounts of a sponsored event. The sponsor pays the organizer outside the app; the organizer writes down what came in
 * and what went out, and everyone who has the event can read it. A line is never erased, only cancelled with a reason.
 * A sponsor changes nothing in the ranking.
 */
object Sponsors {
    val CURRENCIES = listOf("MAD", "EUR", "USD")
    /** All of them fit in a message, so that nobody ever sees half of the accounts. */
    const val MAX_LINES = 30
    const val MAX_WHO = 30
    const val MAX_WHAT = 40
    const val MAX_REASON = 40
    private const val MAX_CENTS = 100_000_000_000L

    fun names(e: OwnEvent): List<String> = e.book?.lines.orEmpty().filter { it.given && it.cancelled == null }.map { it.who }.distinct()

    /** "Sponsored by A and B", or null. */
    fun label(e: OwnEvent): String? = names(e).takeIf { it.isNotEmpty() }?.let {
        "Sponsored by " + if (it.size <= 2) it.joinToString(" and ") else "${it.take(2).joinToString(", ")} and ${it.size - 2} more"
    }

    fun given(b: SponsorBook): Long = b.lines.filter { it.given && it.cancelled == null }.sumOf { it.cents }
    fun spent(b: SponsorBook): Long = b.lines.filter { !it.given && it.cancelled == null }.sumOf { it.cents }
    fun left(b: SponsorBook): Long = given(b) - spent(b)

    /** Writes a line, or returns the book as it was when something is missing or there is no more room. */
    fun add(b: SponsorBook, given: Boolean, who: String, what: String, cents: Long, now: Long): SponsorBook {
        val w = clean(who, MAX_WHO)
        val t = clean(what, MAX_WHAT)
        if (w.isEmpty() || t.isEmpty() || cents !in 0..MAX_CENTS || b.lines.size >= MAX_LINES) return b
        // Whole seconds, as in the link.
        return b.copy(lines = b.lines + MoneyLine(given, w, t, cents, now / 1000 * 1000))
    }

    fun cancel(b: SponsorBook, index: Int, reason: String): SponsorBook {
        val r = clean(reason, MAX_REASON)
        val line = b.lines.getOrNull(index) ?: return b
        return if (r.isEmpty() || line.cancelled != null) b else b.copy(lines = b.lines.mapIndexed { i, l -> if (i == index) l.copy(cancelled = r) else l })
    }

    /** Only while nothing is written: amounts are never converted. */
    fun currency(b: SponsorBook, code: String): SponsorBook = if (code !in CURRENCIES || b.lines.isNotEmpty()) b else SponsorBook(code)

    /** Changes the accounts of an event. Only its organizer can. */
    fun write(e: OwnEvent, how: (SponsorBook) -> SponsorBook): OwnEvent {
        val old = e.book ?: SponsorBook()
        val new = if (e.mine) how(old) else old
        return if (new == old) e else e.copy(book = new)
    }

    fun add(e: OwnEvent, given: Boolean, who: String, what: String, cents: Long, now: Long): OwnEvent = write(e) { add(it, given, who, what, cents, now) }
    fun cancel(e: OwnEvent, index: Int, reason: String): OwnEvent = write(e) { cancel(it, index, reason) }

    /** "1 500,50" or "1500.5" as hundredths. Null when it isn't an amount. */
    fun cents(text: String): Long? {
        val t = text.filter { it != ' ' && it != '\u00A0' && it != '\u202F' }.replace(',', '.')
        if (!Regex("[0-9]{1,10}(\\.[0-9]{1,2})?").matches(t)) return null
        return (t.substringBefore('.').toLong() * 100 + t.substringAfter('.', "").padEnd(2, '0').toLong()).takeIf { it <= MAX_CENTS }
    }

    fun amount(cents: Long, currency: String): String {
        val a = if (cents < 0) -cents else cents
        val whole = (a / 100).toString().reversed().chunked(3).joinToString(" ").reversed()
        return (if (cents < 0) "-" else "") + whole + (if (a % 100 == 0L) "" else "." + (a % 100).toString().padStart(2, '0')) + " $currency"
    }

    /** The accounts, line by line, for anyone who reads them without the app. */
    fun lines(b: SponsorBook): List<String> {
        fun part(given: Boolean) = b.lines.filter { it.given == given }.map { l ->
            "- ${l.who}: ${l.what}, ${if (l.cents == 0L) "goods" else amount(l.cents, b.currency)}" + l.cancelled?.let { " (cancelled: $it)" }.orEmpty()
        }.ifEmpty { listOf("- nothing") }
        return listOf("Given: ${amount(given(b), b.currency)}") + part(true) + "Spent: ${amount(spent(b), b.currency)}" + part(false) + "Left: ${amount(left(b), b.currency)}"
    }

    /** The accounts of an event as a message. */
    fun report(e: OwnEvent): String = e.book?.let { "Accounts of \"${e.name}\", written by ${e.organizer}\n\n" + lines(it).joinToString("\n") }.orEmpty()

    // --- in the event's link --------------------------------------------------------------------

    internal fun encode(b: SponsorBook): String = (listOf(b.currency) + b.lines.map { l ->
        listOf(if (l.given) "1" else "0", l.cents.toString(36), (l.atMillis / 1000).toString(36), ChallengeLink.enc(l.who), ChallengeLink.enc(l.what), ChallengeLink.enc(l.cancelled.orEmpty())).joinToString("!")
    }).joinToString(";")

    /** Null when a line can't be read: half of the accounts would be wrong accounts. */
    internal fun decode(s: String): SponsorBook? = runCatching {
        val parts = s.split(';')
        if (parts[0] !in CURRENCIES || parts.size > MAX_LINES + 1) return null
        SponsorBook(parts[0], parts.drop(1).map { p ->
            val f = p.split('!')
            val cents = f[1].toLong(36)
            val who = clean(ChallengeLink.dec(f[3]), MAX_WHO)
            require(f.size == 6 && cents in 0..MAX_CENTS && who.isNotEmpty())
            MoneyLine(f[0] == "1", who, clean(ChallengeLink.dec(f[4]), MAX_WHAT), cents, f[2].toLong(36) * 1000, clean(ChallengeLink.dec(f[5]), MAX_REASON).ifEmpty { null })
        })
    }.getOrNull()

    /** No line breaks, no invisible characters that turn text around. */
    internal fun clean(s: String, max: Int) =
        s.filter { it >= ' ' && it !in '\u007F'..'\u009F' && it !in '\u200B'..'\u200F' && it !in '\u202A'..'\u202E' && it !in '\u2066'..'\u2069' }.trim().take(max).trim()
}
