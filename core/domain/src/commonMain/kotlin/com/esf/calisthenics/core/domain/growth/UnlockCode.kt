package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.ProEntitlement

/**
 * A plan bought outside the app: `ESF1/U/<fields>/<signature>`, made by `tools/unlock/unlock.py` with a key only the seller has.
 * The app holds the public half, so it can check a code without a server but nobody can make one from the app.
 * Each code is for one passport number and says until when it runs. It can't be taken back before that day.
 */
class UnlockCode(private val sellerKey: String, private val verify: (public: String, text: String, signature: String) -> Boolean) {
    data class Unlock(val productId: String, val untilMillis: Long, val order: String, val code: String)

    /** Null with the reason in words when the code can't be used. */
    data class Answer(val unlock: Unlock? = null, val problem: String? = null)

    fun read(text: String, passport: String, now: Long): Answer {
        val code = Regex("ESF1/U/[^\\s]+").find(text)?.value ?: return Answer(problem = "This is not an unlock code. Copy the whole message.")
        val parts = code.split('/')
        if (parts.size != 4 || sellerKey.isEmpty() || !verify(sellerKey, parts.take(3).joinToString("/"), parts[3])) return Answer(problem = "This code is damaged or not from ESF. Copy the whole message again.")
        val f = parts[2].split('!').map { ChallengeLink.dec(it) }
        val until = f.getOrNull(1)?.toLongOrNull()?.times(1000)
        val made = f.getOrNull(4)?.toLongOrNull()?.times(1000)
        return when {
            until == null || made == null || f[0] !in PRODUCTS -> Answer(problem = "This code needs a newer version of the app.")
            f[2] != passport -> Answer(problem = "This code is for passport ${f[2]}. Yours is $passport.")
            now < made - DAY_MS -> Answer(problem = "The date of this phone is wrong. Set it, then try again.")
            until <= now -> Answer(problem = "This code has run out.")
            else -> Answer(Unlock(f[0], until, f[3], code))
        }
    }

    /** Adds what the code gives. It never makes a better plan worse, nor a longer time shorter. */
    fun use(g: GrowthState, u: Unlock, now: Long): GrowthState {
        val new = ProEntitlement(u.productId, u.untilMillis, source = SOURCE, orderId = u.order, code = u.code)
        fun longer(old: ProEntitlement?) = old == null || old.expiresAtMillis?.let { it < u.untilMillis } ?: false
        if (u.productId == Entitlements.PASS) return if (longer(g.pass)) g.copy(pass = new) else g
        val mine = Entitlements.plan(g, now); val given = Plan.entries.first { it.productId == u.productId }
        return if (given > mine || given == mine && longer(g.pro)) g.copy(pro = new) else g
    }

    /**
     * At every start: what came from a code stays only while that code is good. Another source is left alone.
     * A code that has only run out stays too: it opens nothing any more, but its order is needed to renew it once there is internet.
     */
    fun check(g: GrowthState, passport: String, now: Long): GrowthState {
        fun bad(p: ProEntitlement?): Boolean {
            if (p?.source != SOURCE) return false
            val then = p.expiresAtMillis?.let { minOf(now, it - 1) } ?: now
            return p.code.let { it == null || read(it, passport, then).unlock?.productId != p.productId }
        }
        return g.copy(pro = g.pro.takeUnless(::bad), pass = g.pass.takeUnless(::bad))
    }

    /** The orders whose next code can be asked for: those that end within two days or ended less than [RENEW_DAYS] ago. */
    fun due(g: GrowthState, now: Long): List<String> = listOfNotNull(g.pro, g.pass).filter { p ->
        val end = p.expiresAtMillis
        p.source == SOURCE && end != null && now > end - 2 * DAY_MS && now < end + RENEW_DAYS * DAY_MS
    }.mapNotNull { it.orderId }.filter { ORDER.matches(it) }.distinct()

    companion object {
        /** An order paid with Paddle. A code made by hand has another number and can't renew itself. */
        private val ORDER = Regex("txn_[a-z0-9]{26}")
        const val RENEW_DAYS = 60
        const val SOURCE = "code"
        private val PRODUCTS = Plan.entries.mapNotNull { it.productId } + Entitlements.PASS
    }
}
