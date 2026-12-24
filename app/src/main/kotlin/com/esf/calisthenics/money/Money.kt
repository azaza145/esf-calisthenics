package com.esf.calisthenics.money

import com.esf.calisthenics.core.domain.OpenEdition
import android.app.Activity
import com.esf.calisthenics.core.domain.growth.Cosmetics
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.RewardedVideo
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.repository.GrowthRepository
import com.esf.calisthenics.core.model.ProEntitlement

/** Joins the store, the ads and growth.json. Every grant goes through here, once. */
class Money(val store: Store, private val growth: GrowthRepository, val ads: RewardedAds, private val clock: Clock) {

    /** False in the free version: no prices, packs or subscription anywhere, and the Pro features are open to everyone. */
    val selling: Boolean get() = store !is NoStore

    /** At app start: ask the store what the user owns (the store is the source of truth for Pro). */
    suspend fun refresh() {
        if (!selling) {
            growth.update { g -> if (g.pro?.source == INCLUDED && g.pro?.expiresAtMillis == null) g else g.copy(pro = ProEntitlement(Products.PRO, null, source = INCLUDED)) }
            if (OpenEdition.on) growth.update(OpenEdition::stock)
            return
        }
        // Coming from the free version: Pro has to be bought from now on.
        growth.update { g -> if (g.pro?.source == INCLUDED) g.copy(pro = null) else g }
        runCatching { store.connect() }
        val owned = runCatching { store.restore() }.getOrNull() ?: return
        val pro = owned.firstOrNull { it.productId == Products.PRO }
        growth.update { g ->
            when {
                pro != null -> g.copy(pro = ProEntitlement(Products.PRO, pro.expiresAtMillis ?: (clock.nowMillis() + 3 * DAY_MS), pro.trial, source(), pro.orderId))
                // Only drop Pro the store gave; never touch another source.
                g.pro?.source == source() && store is PlayStore -> g.copy(pro = null)
                else -> g
            }
        }
    }

    private fun source() = if (store is FakeStore) "debug" else "play"

    suspend fun buy(activity: Activity, offer: StoreOffer): String = when (val r = store.buy(activity, offer)) {
        is PurchaseResult.Success -> {
            growth.update { g ->
                if (r.productId == Products.PRO) {
                    // Play re-confirms at each start; 3 days of offline grace in between.
                    g.copy(pro = ProEntitlement(Products.PRO, r.expiresAtMillis ?: (clock.nowMillis() + 3 * DAY_MS), r.trial, source(), r.orderId))
                } else {
                    Cosmetics.packs.firstOrNull { it.productId == r.productId }?.let { Cosmetics.grantPack(g, it) } ?: g
                }
            }
            if (r.productId == Products.PRO) (if (r.trial) "Welcome to ESF Pro! Your free trial has started." else "Welcome to ESF Pro!")
            else "Pack added to your collection."
        }
        PurchaseResult.Cancelled -> "Purchase cancelled."
        PurchaseResult.Pending -> "Payment pending: your item arrives as soon as it clears."
        is PurchaseResult.Failed -> "Couldn't complete the purchase: ${r.message}"
    }

    suspend fun restore(): String {
        refresh()
        return if (growth.current().pro != null) "ESF Pro restored." else "No active subscription found for this Google account."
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

    private companion object {
        /** [ProEntitlement.source] of the free version. */
        const val INCLUDED = "included"
    }
}
