package com.esf.calisthenics.money

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.esf.calisthenics.core.domain.growth.Cosmetics
import com.esf.calisthenics.core.domain.growth.Entitlements
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Product ids: must be created with these exact ids in Play Console (see docs/MONETIZATION.md). */
object Products {
    const val PRO = "esf_pro"                 // subscription with base plans "monthly" and "yearly"
    const val ULTRA = "esf_ultra"             // the same base plans; prices are a proposal, see docs/MONETIZATION.md
    const val PASS = Entitlements.PASS        // Event Organizer Pass, the same base plans
    val subscriptions = listOf(ULTRA, PRO, PASS)
    const val PLAN_MONTHLY = "monthly"         // $4.99 / month, 7-day free trial offer
    const val PLAN_YEARLY = "yearly"           // $29.99 / year, 7-day free trial offer
    val packs = Cosmetics.packs.map { it.productId }
}

data class StoreOffer(
    val productId: String,
    val plan: String?,
    val title: String,
    val price: String,
    val trialDays: Int,
    internal val token: String? = null,
)

sealed interface PurchaseResult {
    data class Success(val productId: String, val orderId: String?, val expiresAtMillis: Long?, val trial: Boolean) : PurchaseResult
    data object Cancelled : PurchaseResult
    data object Pending : PurchaseResult
    data class Failed(val message: String) : PurchaseResult
}

/** What the app needs from a store. Google Play in release builds; [FakeStore] in debug builds. */
interface Store {
    val name: String
    val offers: StateFlow<List<StoreOffer>>
    suspend fun connect()
    suspend fun buy(activity: Activity, offer: StoreOffer): PurchaseResult
    /** Active subscription and owned one-time packs, straight from the store. */
    suspend fun restore(): List<PurchaseResult.Success>
}

/** The free version: nothing to buy, and everything ESF Pro would add is included (see [Money.refresh]). */
object NoStore : Store {
    override val name = "No store"
    override val offers: StateFlow<List<StoreOffer>> = MutableStateFlow(emptyList())
    override suspend fun connect() = Unit
    override suspend fun buy(activity: Activity, offer: StoreOffer): PurchaseResult = PurchaseResult.Failed("Nothing is for sale in this version")
    override suspend fun restore(): List<PurchaseResult.Success> = emptyList()
}

/** Plans come only from unlock codes. Nothing is sold inside the app, and it doesn't say where they are sold: Google Play asks for that. */
object CodeStore : Store by NoStore {
    override val name = "Unlock codes"
}

/**
 * Debug-only store: no money, no Google account, every purchase succeeds instantly so the paywall,
 * trial, restore and pack flows can be tested on an emulator.
 */
class FakeStore(private val now: () -> Long) : Store {
    override val name = "Test store (debug build, no real money)"
    private val owned = mutableListOf<PurchaseResult.Success>()
    private val state = MutableStateFlow(
        listOf(
            StoreOffer(Products.PRO, Products.PLAN_MONTHLY, "ESF Pro monthly", "$4.99", 7),
            StoreOffer(Products.PRO, Products.PLAN_YEARLY, "ESF Pro yearly", "$29.99", 7),
            StoreOffer(Products.ULTRA, Products.PLAN_MONTHLY, "ESF Ultra monthly", "$9.99", 7),
            StoreOffer(Products.ULTRA, Products.PLAN_YEARLY, "ESF Ultra yearly", "$59.99", 7),
            StoreOffer(Products.PASS, Products.PLAN_MONTHLY, "Event Organizer Pass", "$4.99", 0),
        ) + Cosmetics.packs.map { StoreOffer(it.productId, null, it.name, it.fallbackPrice, 0) },
    )
    override val offers: StateFlow<List<StoreOffer>> = state

    override suspend fun connect() = Unit

    override suspend fun buy(activity: Activity, offer: StoreOffer): PurchaseResult {
        val day = 86_400_000L
        val r = PurchaseResult.Success(
            productId = offer.productId,
            orderId = "TEST-${now()}",
            expiresAtMillis = when (offer.plan) {
                Products.PLAN_MONTHLY -> now() + 7 * day // trial first
                Products.PLAN_YEARLY -> now() + 7 * day
                else -> null
            },
            trial = offer.trialDays > 0,
        )
        if (offer.plan != null) owned.removeAll { it.productId == offer.productId }
        owned += r
        return r
    }

    override suspend fun restore(): List<PurchaseResult.Success> = owned.filter { it.productId in Products.subscriptions }
}

/** Google Play Billing 9. Purchases are acknowledged on the device; see docs for server verification. */
class PlayStore(context: Context) : Store {
    override val name = "Google Play"
    private val state = MutableStateFlow<List<StoreOffer>>(emptyList())
    override val offers: StateFlow<List<StoreOffer>> = state
    private val details = HashMap<String, ProductDetails>()
    private var pending: CompletableDeferred<Pair<BillingResult, List<Purchase>?>>? = null

    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases -> pending?.complete(result to purchases) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    private suspend fun ready(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { c ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(r: BillingResult) { if (c.isActive) c.resume(r.responseCode == BillingClient.BillingResponseCode.OK) }
                override fun onBillingServiceDisconnected() { if (c.isActive) c.resume(false) }
            })
        }
    }

    private suspend fun query(type: String, ids: List<String>): List<ProductDetails> = suspendCancellableCoroutine { c ->
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            ids.map { QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(type).build() },
        ).build()
        client.queryProductDetailsAsync(params) { _, result -> if (c.isActive) c.resume(result.productDetailsList) }
    }

    override suspend fun connect() {
        if (!ready()) return
        val subs = query(BillingClient.ProductType.SUBS, Products.subscriptions)
        val inapp = query(BillingClient.ProductType.INAPP, Products.packs)
        (subs + inapp).forEach { details[it.productId] = it }
        state.value = subs.flatMap { d ->
            // One offer per base plan: prefer the free-trial offer when the user is eligible.
            d.subscriptionOfferDetails.orEmpty().groupBy { it.basePlanId }.map { (plan, offers) ->
                val best = offers.firstOrNull { o -> o.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L } } ?: offers.first()
                val phases = best.pricingPhases.pricingPhaseList
                val trial = phases.firstOrNull { it.priceAmountMicros == 0L }?.billingPeriod?.let(::periodDays) ?: 0
                StoreOffer(d.productId, plan, d.name, phases.last().formattedPrice, trial, best.offerToken)
            }
        } + inapp.map { d -> StoreOffer(d.productId, null, d.name, d.oneTimePurchaseOfferDetails?.formattedPrice ?: "", 0) }
    }

    override suspend fun buy(activity: Activity, offer: StoreOffer): PurchaseResult {
        if (!ready()) return PurchaseResult.Failed("Google Play is not available")
        val d = details[offer.productId] ?: return PurchaseResult.Failed("Product not found")
        val p = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d)
            .apply { offer.token?.let { setOfferToken(it) } }.build()
        val wait = CompletableDeferred<Pair<BillingResult, List<Purchase>?>>().also { pending = it }
        val launch = client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(p)).build())
        if (launch.responseCode != BillingClient.BillingResponseCode.OK) return PurchaseResult.Failed(launch.debugMessage)
        val (result, purchases) = wait.await()
        return when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val bought = purchases?.firstOrNull { offer.productId in it.products } ?: return PurchaseResult.Failed("No purchase")
                if (bought.purchaseState == Purchase.PurchaseState.PENDING) return PurchaseResult.Pending
                finish(bought, consumable = offer.plan == null)
                PurchaseResult.Success(offer.productId, bought.orderId, null, offer.trialDays > 0)
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> PurchaseResult.Cancelled
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> PurchaseResult.Success(offer.productId, null, null, false)
            else -> PurchaseResult.Failed(result.debugMessage.ifBlank { "Purchase failed (${result.responseCode})" })
        }
    }

    /** Subscriptions are acknowledged; packs are consumed (their gems and items are granted once by the app). */
    private suspend fun finish(p: Purchase, consumable: Boolean) = suspendCancellableCoroutine { c ->
        if (consumable) {
            client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { _, _ -> if (c.isActive) c.resume(Unit) }
        } else if (!p.isAcknowledged) {
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { if (c.isActive) c.resume(Unit) }
        } else c.resume(Unit)
    }

    override suspend fun restore(): List<PurchaseResult.Success> {
        if (!ready()) return emptyList()
        val subs = suspendCancellableCoroutine { c ->
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()) { _, list ->
                if (c.isActive) c.resume(list)
            }
        }
        return subs.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }.mapNotNull {
            if (!it.isAcknowledged) finish(it, consumable = false)
            val product = it.products.firstOrNull { p -> p in Products.subscriptions } ?: return@mapNotNull null
            // Play keeps the subscription active while this purchase is returned; re-checked at every app start.
            PurchaseResult.Success(product, it.orderId, null, false)
        }
    }

    private fun periodDays(iso: String): Int {
        val n = iso.filter(Char::isDigit).toIntOrNull() ?: return 0
        return when { iso.endsWith("D") -> n; iso.endsWith("W") -> n * 7; iso.endsWith("M") -> n * 30; else -> n * 365 }
    }
}
