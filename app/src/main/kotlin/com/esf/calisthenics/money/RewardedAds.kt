package com.esf.calisthenics.money

import android.app.Activity
import android.content.Context
import com.esf.calisthenics.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Optional rewarded video (AdMob). Rules (enforced by RewardedVideo in domain and by the UI):
 * only when the user taps "Watch a video", never during a workout or a test, at most 3 a day, never for Pro.
 * Consent comes first (Google UMP: GDPR / US state privacy messages); without consent no ad is requested.
 *
 * Debug builds use Google's public test ids. Release builds keep ads off until real ids are set in
 * gradle.properties / keystore.properties (ADMOB_APP_ID, ADMOB_REWARDED_ID): see docs/MONETIZATION.md.
 */
class RewardedAds(private val context: Context) {
    val enabled: Boolean = BuildConfig.ADS_ENABLED
    private val started = AtomicBoolean(false)
    private var ad: RewardedAd? = null
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready
    private val consent: ConsentInformation by lazy { UserMessagingPlatform.getConsentInformation(context) }

    val privacyOptionsRequired: Boolean
        get() = consent.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    /** Shows the consent form if the user's region needs one, then starts the SDK and preloads one ad. */
    suspend fun prepare(activity: Activity) {
        if (!enabled) return
        suspendCancellableCoroutine { c ->
            consent.requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { if (c.isActive) c.resume(Unit) }
            }, { if (c.isActive) c.resume(Unit) })
        }
        if (!consent.canRequestAds()) return
        if (started.compareAndSet(false, true)) MobileAds.initialize(context) {}
        load()
    }

    /** Settings → Privacy choices (required when UMP says so). */
    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {}
    }

    private fun load() {
        if (ad != null || !consent.canRequestAds()) return
        RewardedAd.load(context, BuildConfig.ADMOB_REWARDED_ID, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(a: RewardedAd) { ad = a; _ready.value = true }
            override fun onAdFailedToLoad(e: LoadAdError) { ad = null; _ready.value = false }
        })
    }

    /** Returns true only if the user watched to the end (the SDK's reward callback). */
    suspend fun show(activity: Activity): Boolean {
        val a = ad ?: run { load(); return false }
        return suspendCancellableCoroutine { c ->
            var earned = false
            a.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() { ad = null; _ready.value = false; load(); if (c.isActive) c.resume(earned) }
                override fun onAdFailedToShowFullScreenContent(e: AdError) { ad = null; _ready.value = false; load(); if (c.isActive) c.resume(false) }
            }
            a.show(activity) { earned = true }
        }
    }
}
