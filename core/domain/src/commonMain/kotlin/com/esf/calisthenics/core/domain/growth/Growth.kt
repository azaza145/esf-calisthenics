package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.domain.OpenEdition
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.ChallengeInvite
import com.esf.calisthenics.core.model.Crew
import com.esf.calisthenics.core.model.CrewMember
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.ProEntitlement
import com.esf.calisthenics.core.model.Tier

/** Pure Kotlin (no java.*), so it can move to Kotlin Multiplatform and run on iOS unchanged. */
internal object Hash {
    /** FNV-1a 32-bit: the same on every platform (String.hashCode is not guaranteed to be). */
    fun fnv(s: String): Int {
        var h = 0x811c9dc5.toInt()
        for (c in s) { h = h xor c.code; h *= 0x01000193 }
        return h
    }
}

const val DAY_MS = 86_400_000L

/** What somebody has. Each one holds everything of the ones before it. */
enum class Plan(val title: String, val productId: String?, val promise: String) {
    FREE("Free", null, "Train, count and compete. No limit in time."),
    PRO("Pro", "esf_pro", "For the athlete: understand your training and never train alone."),
    ULTRA("Ultra", "esf_ultra", "For coaches, organizers and the serious: everything of Pro, reports to hand over and tools to judge others."),
}

/** What the paid plans unlock, and in which one. Everything that affects ranking stays fair: no plan changes a score, a point or Elo. Only what exists is named here. */
enum class ProFeature(val title: String, val detail: String, val plan: Plan = Plan.PRO) {
    NEXT_MOVE("Next Move", "Your training read like chess: your best next moves, your last workouts marked, and all 102 muscles in 3D with how to feel, stretch and train them"),
    COMPANION("Train with Doc Kairo", "A companion who lives in the app: he shows every move at your level, does his set in your break, plans with you and answers from your own log"),
    UNLIMITED_VERIFY("Unlimited camera-verified tests", "Free: one verified test a week"),
    ANALYTICS("History and form", "Free Flow: every exercise over time, how far each rep went, your pace"),
    PRO_SEASON("Pro season track", "Exclusive anime auras and card frames"),
    NO_ADS("No ads", "Rewards without watching videos"),
    BIOMECHANICS("Joints, left and right", "Free Flow: how far your knees, hips and elbows bend, and whether both sides do the same work, as far as one camera can see", Plan.ULTRA),
    REPORT("Athlete report", "Your tests, balances, form, best sets and judged matches in one PDF for a coach, a club or a sponsor", Plan.ULTRA),
    ORGANIZER("Organizer tools", "Your phone judges a whole event, you give other judges their key, and you send full match reports", Plan.ULTRA),
    RECORD_ATTEMPT("Official Record Attempt", "Evidence pack: uncut video, witnesses, timekeeper, PDF", Plan.ULTRA),
}

object Entitlements {
    /** The organizer tools alone, for those who don't train with the app. */
    const val PASS = "esf_organizer_pass"
    /** [ProEntitlement.source] of the first, free version: nothing is sold, everything is open. */
    const val INCLUDED = "included"

    private fun valid(p: ProEntitlement?, now: Long) = p != null && (p.expiresAtMillis.let { it == null || it > now })

    fun plan(g: GrowthState, now: Long): Plan {
        val p = g.pro?.takeIf { valid(it, now) } ?: return Plan.FREE
        return if (p.productId == Plan.ULTRA.productId || p.source == INCLUDED) Plan.ULTRA else Plan.PRO
    }

    /** Pro or more. */
    fun isPro(g: GrowthState, now: Long): Boolean = plan(g, now) >= Plan.PRO

    fun has(g: GrowthState, f: ProFeature, now: Long): Boolean = plan(g, now) >= f.plan || f == ProFeature.ORGANIZER && valid(g.pass, now)

    const val FREE_VERIFIES_PER_WEEK = 1

    fun week(now: Long): Long = Weekly.weekIndex(now / DAY_MS)

    /** [free] a week, more at higher levels (see LevelStage). */
    fun verifiesLeft(g: GrowthState, now: Long, free: Int = FREE_VERIFIES_PER_WEEK): Int =
        if (isPro(g, now)) Int.MAX_VALUE
        else free - (if (g.verifyWeek == week(now)) g.verifiesThisWeek else 0)

    fun useVerify(g: GrowthState, now: Long): GrowthState {
        val w = week(now)
        return g.copy(verifyWeek = w, verifiesThisWeek = (if (g.verifyWeek == w) g.verifiesThisWeek else 0) + 1)
    }
}

/** Streak freeze: a missed day is forgiven if a freeze is available (like a "rest token"). */
object StreakGuard {
    data class Result(val athlete: Athlete, val growth: GrowthState, val savedDays: Int)

    /** Call on app open. Consumes one freeze per missed day (paused days and chosen rest days are not missed); the streak survives only if all are covered. */
    fun protect(a: Athlete, g: GrowthState, today: Long): Result {
        val last = a.lastWorkoutEpochDay ?: return Result(a, g, 0)
        if (Pauses.current(a) != null) return Result(a, g, 0)
        val missed = TrainingDays.missedDays(a, last, today)
        if (missed.isEmpty() || a.streakDays <= 0 || missed.size > g.streakFreezes) return Result(a, g, 0)
        return Result(
            a.copy(lastWorkoutEpochDay = today - 1),
            g.copy(streakFreezes = g.streakFreezes - missed.size, frozenDays = (g.frozenDays + missed).takeLast(30)),
            missed.size,
        )
    }

    const val MAX_FREEZES = 3
    const val FREEZE_PRICE_GEMS = 120
}

/** Optional rewarded video: user-started only, never during a workout or test, capped, hidden for Pro. */
object RewardedVideo {
    const val DAILY_CAP = 3
    const val GEMS = 25

    enum class Reward(val label: String) { GEMS("+25 gems"), FREEZE("+1 streak freeze") }

    fun left(g: GrowthState, today: Long): Int = DAILY_CAP - (if (g.adsDay == today) g.adsToday else 0)

    fun canOffer(g: GrowthState, today: Long, now: Long, inSession: Boolean): Boolean =
        !inSession && !Entitlements.isPro(g, now) && left(g, today) > 0

    fun grant(g: GrowthState, today: Long, reward: Reward): GrowthState {
        val counted = g.copy(adsDay = today, adsToday = (if (g.adsDay == today) g.adsToday else 0) + 1)
        return when (reward) {
            Reward.GEMS -> counted.copy(gems = counted.gems + GEMS)
            Reward.FREEZE -> counted.copy(streakFreezes = (counted.streakFreezes + 1).coerceAtMost(StreakGuard.MAX_FREEZES))
        }
    }
}

/** Cosmetics only: nothing here changes reps, scores, Elo or rankings (no pay-to-win). */
enum class CosmeticKind { AURA, FRAME, TITLE }

data class Cosmetic(val id: String, val name: String, val kind: CosmeticKind, val argb: Long, val gems: Int?, val proOnly: Boolean = false, /** Only given at this level (see LevelRoad), never sold. */ val level: Int? = null)

object Cosmetics {
    val all = listOf(
        Cosmetic("aura_sakura", "Sakura Bloom aura", CosmeticKind.AURA, 0xFFFF6FB5, 300),
        Cosmetic("aura_cyan", "Neon Tide aura", CosmeticKind.AURA, 0xFF2BE4FF, 300),
        Cosmetic("aura_gold", "Solar Crown aura", CosmeticKind.AURA, 0xFFFFC94D, 600),
        Cosmetic("aura_void", "Void Violet aura", CosmeticKind.AURA, 0xFF8B5CFF, null, proOnly = true),
        Cosmetic("aura_storm", "Thunderhead aura", CosmeticKind.AURA, 0xFFFFE14D, null, proOnly = true),
        Cosmetic("frame_holo", "Holo card frame", CosmeticKind.FRAME, 0xFF2BE4FF, 250),
        Cosmetic("frame_blossom", "Blossom card frame", CosmeticKind.FRAME, 0xFFFF6FB5, 250),
        Cosmetic("frame_legend", "Legend gold frame", CosmeticKind.FRAME, 0xFFFFC94D, null, proOnly = true),
        Cosmetic("frame_ember", "Ember card frame", CosmeticKind.FRAME, 0xFFFF4A3D, null, level = 10),
        Cosmetic("aura_blood", "Dark Red aura", CosmeticKind.AURA, 0xFFC21B2E, null, level = 20),
        Cosmetic("frame_titan", "Titan card frame", CosmeticKind.FRAME, 0xFF8E1020, null, level = 30),
        Cosmetic("title_iron", "Title: Iron Will", CosmeticKind.TITLE, 0xFFB8C4D6, 150),
        Cosmetic("title_storm", "Title: Eye of the Storm", CosmeticKind.TITLE, 0xFFFFE14D, 150),
    )

    fun byId(id: String?) = all.firstOrNull { it.id == id }

    /** One-time packs sold through Google Play (product ids must match Play Console). */
    data class Pack(val productId: String, val name: String, val gems: Int, val items: List<String>, val fallbackPrice: String)

    val packs = listOf(
        Pack("pack_starter", "Starter pack", 500, listOf("aura_sakura"), "$1.99"),
        Pack("pack_legend_aura", "Legend aura pack", 0, listOf("aura_gold", "frame_holo", "frame_blossom"), "$2.99"),
        Pack("gems_1200", "1,200 gems", 1200, emptyList(), "$4.99"),
    )

    fun price(c: Cosmetic, discountPercent: Int): Int? = c.gems?.let { it - it * discountPercent / 100 }

    fun buy(g: GrowthState, c: Cosmetic, isPro: Boolean, discountPercent: Int = 0): GrowthState? = when {
        c.id in g.owned -> g
        c.proOnly -> if (isPro) g.copy(owned = g.owned + c.id) else null
        else -> price(c, discountPercent)?.takeIf { g.gems >= it }?.let { g.copy(gems = g.gems - it, owned = g.owned + c.id) }
    }

    fun grantPack(g: GrowthState, p: Pack): GrowthState = g.copy(gems = g.gems + p.gems, owned = (g.owned + p.items).distinct())

    fun equip(g: GrowthState, c: Cosmetic): GrowthState = when (c.kind) {
        CosmeticKind.AURA -> g.copy(equippedAura = c.id)
        CosmeticKind.FRAME -> g.copy(equippedFrame = c.id)
        CosmeticKind.TITLE -> g
    }
}

/** Monthly season pass: 20 levels, free track for everyone, Pro track with exclusive cosmetics. */
object Season {
    const val LEVELS = 20
    const val XP_PER_LEVEL = 250

    data class Reward(val level: Int, val pro: Boolean, val label: String, val gems: Int = 0, val cosmetic: String? = null, val freeze: Boolean = false)

    /** Season id is the calendar month in UTC, e.g. "2026-12". */
    fun id(now: Long): String {
        val (y, m, _) = civil(now / DAY_MS)
        return "$y-${m.toString().padStart(2, '0')}"
    }

    fun startMillis(now: Long): Long {
        val (y, m, _) = civil(now / DAY_MS)
        return epochDay(y, m, 1) * DAY_MS
    }

    fun daysLeft(now: Long): Int {
        val (y, m, _) = civil(now / DAY_MS)
        val next = if (m == 12) epochDay(y + 1, 1, 1) else epochDay(y, m + 1, 1)
        return (next - now / DAY_MS).toInt()
    }

    fun xp(a: Athlete, now: Long): Int {
        val start = startMillis(now)
        return a.workouts.filter { it.atMillis >= start }.sumOf { it.xpGained }
    }

    fun level(xp: Int): Int = if (OpenEdition.on) LEVELS else (xp / XP_PER_LEVEL).coerceAtMost(LEVELS)

    fun rewards(): List<Reward> = (1..LEVELS).flatMap { l ->
        listOf(
            when {
                l % 5 == 0 -> Reward(l, false, "+1 streak freeze", freeze = true)
                l == 8 -> Reward(l, false, "Title: Iron Will", cosmetic = "title_iron")
                else -> Reward(l, false, "+${20 + l * 2} gems", gems = 20 + l * 2)
            },
            when (l) {
                5 -> Reward(l, true, "Void Violet aura", cosmetic = "aura_void")
                10 -> Reward(l, true, "Legend gold frame", cosmetic = "frame_legend")
                15 -> Reward(l, true, "Title: Eye of the Storm", cosmetic = "title_storm")
                20 -> Reward(l, true, "Thunderhead aura", cosmetic = "aura_storm")
                else -> Reward(l, true, "+${40 + l * 4} gems", gems = 40 + l * 4)
            },
        )
    }

    fun key(now: Long, r: Reward) = "${id(now)}:${if (r.pro) "pro" else "free"}:${r.level}"

    fun claim(g: GrowthState, r: Reward, level: Int, isPro: Boolean, now: Long): GrowthState? {
        val k = key(now, r)
        if (k in g.claimed || r.level > level || (r.pro && !isPro)) return null
        var n = g.copy(claimed = g.claimed + k, gems = g.gems + r.gems)
        if (r.cosmetic != null) n = n.copy(owned = (n.owned + r.cosmetic).distinct())
        if (r.freeze) n = n.copy(streakFreezes = (n.streakFreezes + 1).coerceAtMost(StreakGuard.MAX_FREEZES))
        return n
    }

    /** Days since 1970-01-01 → (year, month, day), proleptic Gregorian (Howard Hinnant's algorithm). */
    fun civil(epochDay: Long): Triple<Int, Int, Int> {
        val z = epochDay + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
        return Triple((if (m <= 2) y + 1 else y).toInt(), m, d)
    }

    fun epochDay(y: Int, m: Int, d: Int): Long {
        val yy = if (m <= 2) y - 1 else y
        val era = (if (yy >= 0) yy else yy - 399) / 400
        val yoe = yy - era * 400
        val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468
    }
}

/** One global challenge per week, the same for everyone (seeded by the week number). */
object Weekly {
    data class Challenge(val id: String, val week: Long, val title: String, val rule: String, val unit: String, val seconds: Int, val target: Int)

    private val pool = listOf(
        Triple("pushups60", "Push-up blitz", "Max push-ups in 60 seconds, chest to fist height"),
        Triple("squats120", "Squat storm", "Max full squats in 2 minutes, hips below knees"),
        Triple("burpees180", "Burpee inferno", "Max burpees in 3 minutes, chest to floor, jump at the top"),
        Triple("plank", "Iron plank", "Longest straight-body plank on forearms"),
        Triple("pullups", "Bar titan", "Max strict pull-ups in one set, chin over bar"),
        Triple("dips60", "Dip rush", "Max parallel-bar or bench dips in 60 seconds"),
    )

    /** Weeks start on Monday (1970-01-01 was a Thursday, so shift by 3 days). */
    fun weekIndex(epochDay: Long): Long = (epochDay + 3).floorDiv(7L)

    fun current(now: Long): Challenge = forWeek(weekIndex(now / DAY_MS))

    fun forWeek(week: Long): Challenge {
        val p = pool[Hash.fnv("week-$week").mod(pool.size)]
        val (unit, secs, target) = when (p.first) {
            "pushups60" -> Triple("reps", 60, 45)
            "squats120" -> Triple("reps", 120, 70)
            "burpees180" -> Triple("reps", 180, 55)
            "plank" -> Triple("seconds", 0, 150)
            "pullups" -> Triple("reps", 0, 15)
            else -> Triple("reps", 60, 35)
        }
        return Challenge(p.first, week, p.second, p.third, unit, secs, target)
    }

    fun endsInDays(now: Long): Int {
        val day = now / DAY_MS
        return (7 - (day + 3).mod(7L)).toInt()
    }

    /**
     * Estimated global percentile for a score: a log-normal-ish curve around the week's target
     * (until the online leaderboard exists this is an estimate, and the app says so).
     */
    fun percentile(c: Challenge, score: Int): Int {
        if (score <= 0) return 0
        val z = (score.toDouble() / c.target - 0.62) / 0.28
        val p = 1.0 / (1.0 + kotlin.math.exp(-1.7 * z))
        return (p * 100).toInt().coerceIn(1, 99)
    }

    fun record(g: GrowthState, week: Long, score: Int): GrowthState =
        g.copy(weekly = g.weekly + (week to maxOf(score, g.weekly[week] ?: 0)))
}

/**
 * "Challenge a friend" links: esf://challenge?... carries who challenged, their Elo and score,
 * with a short checksum so edited links are refused.
 */
object ChallengeLink {
    const val SCHEME = "esf"
    const val HOST = "challenge"

    /** [key]: the phone that signed the link, from [LinkSeal]. */
    data class Payload(val from: String, val elo: Int, val tier: Tier, val challengeId: String, val score: Int, val key: String = "")

    enum class Sender { FRIEND, NOT_THAT_FRIEND, UNKNOWN }

    /** Whether a challenge from [name] comes from somebody the athlete follows, or only uses their name. */
    fun sender(g: GrowthState, name: String, key: String): Sender = when {
        key.isNotEmpty() && g.friends.any { it.key == key } -> Sender.FRIEND
        g.friends.any { it.key.isNotEmpty() && it.name.equals(name.trim(), ignoreCase = true) } -> Sender.NOT_THAT_FRIEND
        else -> Sender.UNKNOWN
    }

    private fun sig(p: Payload) = (Hash.fnv("esf|${p.from}|${p.elo}|${p.tier}|${p.challengeId}|${p.score}") ushr 8).toString(36)

    internal fun enc(s: String) = buildString {
        for (b in s.encodeToByteArray()) {
            val c = b.toInt().toChar()
            if (c.isLetterOrDigit() && b >= 0 || c in "-_.~") append(c) else append('%').append(((b.toInt() and 0xff) + 0x100).toString(16).substring(1).uppercase())
        }
    }

    internal fun dec(s: String): String {
        val out = ArrayList<Byte>()
        var i = 0
        while (i < s.length) {
            if (s[i] == '%' && i + 2 < s.length) { out += s.substring(i + 1, i + 3).toInt(16).toByte(); i += 3 }
            else { out += (if (s[i] == '+') ' ' else s[i]).code.toByte(); i++ }
        }
        return out.toByteArray().decodeToString()
    }

    fun build(p: Payload): String =
        "$SCHEME://$HOST?from=${enc(p.from.take(24))}&elo=${p.elo}&tier=${p.tier.name}&c=${p.challengeId}&s=${p.score}&k=${sig(p.copy(from = p.from.take(24)))}"

    fun parse(uri: String): Payload? = runCatching {
        if (!uri.startsWith("$SCHEME://$HOST?")) return null
        val q = uri.substringAfter('?').split('&').associate { it.substringBefore('=') to dec(it.substringAfter('=', "")) }
        val p = Payload(q.getValue("from"), q.getValue("elo").toInt(), Tier.valueOf(q.getValue("tier")), q.getValue("c"), q.getValue("s").toInt())
        if (q["k"] != sig(p) || p.elo !in 100..4000 || p.score !in 0..100_000) null else p
    }.getOrNull()

    fun receive(g: GrowthState, p: Payload, now: Long): GrowthState {
        if (g.inbox.any { it.from == p.from && it.challengeId == p.challengeId && it.score == p.score && it.key == p.key }) return g
        return g.copy(inbox = (listOf(ChallengeInvite(p.from, p.elo, p.tier, p.challengeId, p.score, now, key = p.key)) + g.inbox).take(20))
    }
}

/** The name and code of a club. What it does together is in [Clubs]. */
object Crews {
    fun code(name: String, createdAt: Long): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        var h = Hash.fnv("$name|$createdAt").toLong() and 0xffffffffL
        return buildString { repeat(6) { append(alphabet[(h % alphabet.length).toInt()]); h /= alphabet.length } }
    }

    fun create(name: String, me: CrewMember, now: Long) = Crew(name.trim().take(24), code(name, now), listOf(me), now)
}
