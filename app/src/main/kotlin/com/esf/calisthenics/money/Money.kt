package com.esf.calisthenics.money

import com.esf.calisthenics.core.domain.OpenEdition
import android.app.Activity
import com.esf.calisthenics.core.domain.growth.Cosmetics
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Entitlements
import com.esf.calisthenics.core.domain.growth.ProFeature
import com.esf.calisthenics.core.domain.growth.UnlockCode
import com.esf.calisthenics.core.domain.growth.RewardedVideo
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.repository.GrowthRepository
import com.esf.calisthenics.core.model.ProEntitlement

/** Joins the store, the ads and growth.json. Every grant goes through here, once. */
class Money(val store: Store, private val growth: GrowthRepository, val ads: RewardedAds, private val clock: Clock, /** Null when this build knows no seller. */ private val codes: UnlockCode? = null, private val passport: suspend () -> String? = { null }, /** The newest code of an order, or null. */ private val nextCode: suspend (order: String) -> String? = { null }) {

    /** False in the free version: no prices, packs or subscription anywhere, and the Pro features are open to everyone. */
    val selling: Boolean get() = store !is NoStore

    /** Plans come only as codes: Google Play neither sells nor cancels them. */
    val onlyCodes: Boolean get() = store is CodeStore

    /** Whether an unlock code can be entered. */
    val takesCodes: Boolean get() = selling && codes != null

    /** At app start: ask the store what the user owns (the store is the source of truth for Pro). */
    suspend fun refresh() {
        if (!selling) {
            growth.update { g -> if (g.pro?.source == Entitlements.INCLUDED && g.pro?.expiresAtMillis == null) g else g.copy(pro = ProEntitlement(Products.ULTRA, null, source = Entitlements.INCLUDED)) }
            if (OpenEdition.on) growth.update(OpenEdition::stock)
            return
        }
        // Coming from the free version: Pro has to be bought from now on.
        val number = passport()
        growth.update { g ->
            val sold = if (g.pro?.source == Entitlements.INCLUDED) g.copy(pro = null) else g
            if (number == null) sold else codes?.check(sold, number, clock.nowMillis()) ?: sold
        }
        if (number != null) renew(number)
        runCatching { store.connect() }
        val owned = runCatching { store.restore() }.getOrNull() ?: return
        fun of(vararg ids: String) = ids.firstNotNullOfOrNull { id -> owned.firstOrNull { it.productId == id } }?.let(::entitled)
        // Only drop what the store gave; never touch another source.
        fun keep(old: ProEntitlement?) = old.takeUnless { it?.source == source() && store is PlayStore }
        val plan = of(Products.ULTRA, Products.PRO)
        val pass = of(Products.PASS)
        growth.update { g ->
            // A better plan from a code stays.
            val better = plan != null && Entitlements.plan(g.copy(pro = plan), clock.nowMillis()) >= Entitlements.plan(g.copy(pro = keep(g.pro)), clock.nowMillis())
            g.copy(pro = if (better) plan else keep(g.pro), pass = pass ?: keep(g.pass))
        }
    }

    /** A subscription paid on the website goes on: its order gives a new code when the old one runs out, so nobody types one every month. */
    private suspend fun renew(number: String) {
        val now = clock.nowMillis()
        codes?.due(growth.current(), now)?.forEach { order ->
            nextCode(order)?.let { codes.read(it, number, now).unlock }?.let { u -> growth.update { codes.use(it, u, now) } }
        }
    }

    private fun source() = if (store is FakeStore) "debug" else "play"

    /** Play re-confirms at each start; 3 days of offline grace in between. */
    private fun entitled(r: PurchaseResult.Success) = ProEntitlement(r.productId, r.expiresAtMillis ?: (clock.nowMillis() + 3 * DAY_MS), r.trial, source(), r.orderId)

    /** Reads an unlock code out of what was typed or pasted, and says what happened. */
    suspend fun redeem(text: String): String {
        val number = passport() ?: return "Create your athlete first."
        val now = clock.nowMillis()
        val answer = codes?.read(text, number, now) ?: return "This version takes no codes."
        val u = answer.unlock ?: return answer.problem.orEmpty()
        var changed = false
        growth.update { g -> codes.use(g, u, now).also { changed = it != g } }
        val until = java.text.DateFormat.getDateInstance().format(java.util.Date(u.untilMillis))
        return if (changed) "Unlocked until $until. Thank you!" else "You already have this or more."
    }

    suspend fun buy(activity: Activity, offer: StoreOffer): String = when (val r = store.buy(activity, offer)) {
        is PurchaseResult.Success -> {
            growth.update { g ->
                if (r.productId == Products.PASS) g.copy(pass = entitled(r))
                else if (r.productId in Products.subscriptions) g.copy(pro = entitled(r))
                else {
                    Cosmetics.packs.firstOrNull { it.productId == r.productId }?.let { Cosmetics.grantPack(g, it) } ?: g
                }
            }
            val name = when (r.productId) { Products.PRO -> "ESF Pro"; Products.ULTRA -> "ESF Ultra"; Products.PASS -> "the Event Organizer Pass"; else -> null }
            if (name != null) "Welcome to $name!" + if (r.trial) " Your free trial has started." else ""
            else "Pack added to your collection."
        }
        PurchaseResult.Cancelled -> "Purchase cancelled."
        PurchaseResult.Pending -> "Payment pending: your item arrives as soon as it clears."
        is PurchaseResult.Failed -> "Couldn't complete the purchase: ${r.message}"
    }

    suspend fun restore(): String {
        refresh()
        val g = growth.current()
        val now = clock.nowMillis()
        return if (Entitlements.isPro(g, now) || Entitlements.has(g, ProFeature.ORGANIZER, now)) "Your plan is restored." else "No active subscription found for this Google account."
    }

    /** User tapped "Watch a video". Grants the reward only when the SDK confirms it was earned. */
    suspend fun watch(activity: Activity, reward: RewardedVideo.Reward): String {
        val now = clock.nowMillis()
        val today = now / DAY_MS
        if (!RewardedVideo.canOffer(growth.current(), today, now, inSession = false)) return "No more videos today. Come back tomorrow!"
        ads.prepare(activity)
        if (!ads.show(activity)) return "The video isn't ready yet. Try again in a moment."
        growth.update { RewardedVideo.grant(it, today, reward) }
        return "Thanks! ${reward.label}"
    }
}
