package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Crew
import com.esf.calisthenics.core.model.CrewMember
import com.esf.calisthenics.core.model.FeedItem
import com.esf.calisthenics.core.model.FeedKind
import com.esf.calisthenics.core.model.Friend
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier

/**
 * Following friends without a server or an account. Each athlete sends their news as a link, in any message app; opening it
 * follows them, and each newer link brings the feed up to date. Everything stays on the phones and works offline.
 *
 * A link holds the name, tier, Elo, streak, this week's challenge and the last trainings and skills. Never the age, the
 * weight, a photo, a sore joint or a place. Nobody checks it: a friend's news never touches the athlete's own Elo, XP or ranks.
 */
object Friends {
    const val HOST = "friend"
    const val MAX_FRIENDS = 50
    /** Few enough for the link to stay one message. */
    const val SENT_ITEMS = 8
    private const val KEPT_ITEMS = 40
    private const val MAX_NAME = 24
    private const val MAX_TITLE = 40
    private const val MAX_LINK = 4000
    private const val KEEP_DAYS = 60

    /** Who somebody is, on every link they send. Says nothing about them. */
    fun idOf(a: Athlete): String = Hash.fnv("friend|${a.id}").toUInt().toString(36) + Hash.fnv("${a.id}|friend").toUInt().toString(36)

    internal fun isId(s: String) = s.length in 4..20 && s.all { it in 'a'..'z' || it in '0'..'9' }

    /** What the athlete did, newest first. */
    fun mine(a: Athlete): List<FeedItem> {
        val trainings = a.workouts.filter { !it.suspicious }.map {
            FeedItem(FeedKind.TRAINING, clean(it.circuitName, MAX_TITLE), (it.completion * 100).toInt().coerceIn(0, 200), it.atMillis, it.xpGained.coerceIn(0, MAX_XP))
        }
        val skills = a.unlockedSkills.map { FeedItem(FeedKind.SKILL, clean(SkillCatalog.skills.firstOrNull { s -> s.id == it.skillId }?.name ?: it.skillId, MAX_TITLE), it.value.coerceIn(0, MAX_VALUE), it.atMillis) }
        return (trainings + skills).sortedByDescending { it.atMillis }.take(KEPT_ITEMS)
    }

    /** The athlete as their friends will see them. */
    fun me(a: Athlete, g: GrowthState, now: Long): Friend {
        val week = Weekly.weekIndex(now / DAY_MS)
        return Friend(idOf(a), clean(a.name, MAX_NAME).ifEmpty { "Athlete" }, a.tier, a.rating, a.streakDays, week, g.weekly[week] ?: 0, mine(a).take(SENT_ITEMS), now)
    }

    fun link(me: Friend): String {
        fun time(ms: Long) = (ms / 60_000).toString(36)
        val items = me.items.take(SENT_ITEMS).joinToString("~") { listOf(it.kind.ordinal, time(it.atMillis), it.value, it.xp, ChallengeLink.enc(it.title).replace("~", "%7E")).joinToString("!") }
        return "${ChallengeLink.SCHEME}://$HOST?i=${me.id}&n=${ChallengeLink.enc(me.name)}&t=${me.tier.ordinal}&e=${me.elo}&d=${me.streak}&w=${me.week}.${me.weekScore}&s=${time(me.sentAtMillis)}&a=$items"
    }

    /** The news in [text], which may be a whole message around a link. Null when there is none, or one that makes no sense. */
    fun parse(text: String, now: Long): Friend? = runCatching {
        val start = text.indexOf("${ChallengeLink.SCHEME}://$HOST?")
        if (start < 0) return null
        val link = text.substring(start).takeWhile { !it.isWhitespace() }
        if (link.length > MAX_LINK) return null
        val q = link.substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        // A phone with a wrong clock may be a day ahead, no more: news from next year would never be replaced.
        fun time(s: String): Long? = (s.toLong(36)).takeIf { it in 0..Int.MAX_VALUE.toLong() }?.let { it * 60_000 }?.takeIf { it <= now + DAY_MS }
        val id = q.getValue("i").takeIf { isId(it) } ?: return null
        val name = clean(ChallengeLink.dec(q.getValue("n")), MAX_NAME).ifEmpty { return null }
        val elo = q.getValue("e").toInt().takeIf { it in 100..4000 } ?: return null
        val (week, score) = q.getValue("w").split('.').let { it[0].toLong() to it[1].toInt() }
        val items = q["a"].orEmpty().split('~').filter { it.isNotEmpty() }.take(SENT_ITEMS).mapNotNull { one ->
            runCatching {
                val p = one.split('!')
                FeedItem(FeedKind.entries[p[0].toInt()], clean(ChallengeLink.dec(p[4]), MAX_TITLE).ifEmpty { return@mapNotNull null }, p[2].toInt().coerceIn(0, MAX_VALUE), time(p[1]) ?: return@mapNotNull null, p[3].toInt().coerceIn(0, MAX_XP))
            }.getOrNull()
        }
        Friend(id, name, Tier.entries[q.getValue("t").toInt()], elo, q.getValue("d").toInt().coerceIn(0, 20_000), week, score.coerceIn(0, MAX_VALUE), items, time(q.getValue("s")) ?: return null)
    }.getOrNull()

    enum class Outcome { NEW, UPDATED, ALREADY_SEEN, YOURSELF, FULL, OTHER_PHONE }

    /**
     * Follows [f], or brings them up to date. An older link never replaces newer news, and what they did before stays.
     * News that comes from another phone than before changes nothing until the athlete says that it is them ([sure]).
     */
    fun receive(g: GrowthState, f: Friend, me: Athlete?, sure: Boolean = false): Pair<GrowthState, Outcome> {
        if (me != null && f.id == idOf(me)) return g to Outcome.YOURSELF
        val known = g.friends.firstOrNull { it.id == f.id }
        if (known == null) return if (g.friends.size >= MAX_FRIENDS) g to Outcome.FULL else crew(g.copy(friends = g.friends + f), f) to Outcome.NEW
        if (f.sentAtMillis <= known.sentAtMillis) return g to Outcome.ALREADY_SEEN
        if (known.key.isNotEmpty() && f.key != known.key && !sure) return g to Outcome.OTHER_PHONE
        val oldest = f.sentAtMillis - KEEP_DAYS * DAY_MS
        val items = (f.items + known.items).distinctBy { Triple(it.kind, it.title, it.atMillis) }.filter { it.atMillis >= oldest }.sortedByDescending { it.atMillis }.take(KEPT_ITEMS)
        val fresh = f.copy(items = items)
        return crew(g.copy(friends = g.friends.map { if (it.id == f.id) fresh else it }), fresh, known.name, sure) to Outcome.UPDATED
    }

    fun unfollow(g: GrowthState, id: String): GrowthState = g.copy(friends = g.friends.filterNot { it.id == id })

    /** News of somebody in the athlete's club also brings their line on its board up to date. */
    private fun crew(g: GrowthState, f: Friend, before: String = f.name, sure: Boolean = false): GrowthState {
        val c: Crew = g.crew ?: return g
        val old = c.members.firstOrNull { it.id == f.id } ?: c.members.firstOrNull { it.id.isEmpty() && it.name == before } ?: return g
        if (old.sentAtMillis >= f.sentAtMillis) return g
        if (old.key.isNotEmpty() && old.key != f.key && !sure) return g
        // News holds the last few trainings only, so it may know of fewer than the board.
        val done = f.items.count { it.kind == FeedKind.TRAINING && Weekly.weekIndex(it.atMillis / DAY_MS) == f.week }
        val new = CrewMember(f.name, f.elo, f.tier, f.weekScore, f.id, f.week, if (old.week == f.week) maxOf(old.trainings, done) else done, f.sentAtMillis, f.key)
        return g.copy(crew = c.copy(members = c.members.map { if (it == old) new else it }))
    }

    /** One line of the feed. [friend] is null for the athlete's own. */
    data class Line(val friend: Friend?, val item: FeedItem)

    /** The athlete and everyone they follow, newest first. */
    fun feed(a: Athlete, g: GrowthState, limit: Int = 60): List<Line> =
        (mine(a).map { Line(null, it) } + g.friends.flatMap { f -> f.items.map { Line(f, it) } }).sortedByDescending { it.item.atMillis }.take(limit)

    data class Standing(val name: String, val score: Int, val me: Boolean)

    /** This week's challenge between friends. Only those who have a result this week: news from last week doesn't count as a zero. */
    fun week(a: Athlete, g: GrowthState, now: Long): List<Standing> {
        val week = Weekly.weekIndex(now / DAY_MS)
        val mine = g.weekly[week]?.takeIf { it > 0 }?.let { Standing(a.name, it, true) }
        return (listOfNotNull(mine) + g.friends.filter { it.week == week && it.weekScore > 0 }.map { Standing(it.name, it.weekScore, false) }).sortedByDescending { it.score }
    }

    /** Whole message for the share sheet. */
    fun message(me: Friend): String {
        val last = me.items.firstOrNull()?.let { if (it.kind == FeedKind.SKILL) "I unlocked ${it.title}. " else "I just did ${it.title}. " }.orEmpty()
        return "${last}Follow me on ESF Calisthenics. Copy this message and paste it in the app under Hub, Friends: ${link(me)}"
    }

    private const val MAX_VALUE = 100_000
    private const val MAX_XP = 100_000

    /** No line breaks, no invisible characters that turn text around. */
    internal fun clean(s: String, max: Int) = s.filter { it >= ' ' && it !in '\u007F'..'\u009F' && it !in '\u200B'..'\u200F' && it !in '\u202A'..'\u202E' && it !in '\u2066'..'\u2069' }.trim().take(max)
}
