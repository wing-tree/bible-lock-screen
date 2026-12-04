package com.duke.orca.android.kotlin.biblelockscreen.ad

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.applovin.mediation.MaxAd
import com.applovin.mediation.MaxError
import com.applovin.mediation.MaxReward
import com.applovin.mediation.MaxRewardedAdListener
import com.applovin.mediation.ads.MaxRewardedAd
import timber.log.Timber

// 리워드 광고(AppLovin MAX). 성경 듣기 시간을 더 받을 때 쓴다. SDK 가 켜지면 하나를 받아 두고, 보고 나면 다음 것을 받는다.
// 설치 직후 광고를 쉬는 동안(NativeAds.isHeld)에도 받는다. 듣기 한도는 그 기간에도 있기 때문이다.
object RewardedAds {
    // 성경 듣기를 숨겨 둔 동안엔 리워드를 보여 줄 곳이 없어 받지 않는다(보여 주지 못할 요청은 보내지 않는다).
    // 듣기를 다시 열 때 true 로 바꾼다.
    private const val IS_ENABLED = false

    private const val RETRY_DELAY = 60_000L

    private val handler = Handler(Looper.getMainLooper())

    private var ad: MaxRewardedAd? = null
    private var isRewarded = false
    private var onClosed: ((Boolean) -> Unit)? = null

    val isReady: Boolean
        get() = ad?.isReady == true

    private val listener = object : MaxRewardedAdListener {
        override fun onAdLoaded(ad: MaxAd) = Unit

        override fun onAdLoadFailed(adUnitId: String, error: MaxError) {
            Timber.w("rewarded ad load failed: ${error.code} ${error.message}")
            handler.postDelayed({ this@RewardedAds.ad?.loadAd() }, RETRY_DELAY)
        }

        override fun onAdDisplayed(ad: MaxAd) = Unit
        override fun onAdClicked(ad: MaxAd) = Unit

        override fun onUserRewarded(ad: MaxAd, reward: MaxReward) {
            isRewarded = true
        }

        override fun onAdHidden(ad: MaxAd) {
            close()
        }

        override fun onAdDisplayFailed(ad: MaxAd, error: MaxError) {
            Timber.w("rewarded ad display failed: ${error.code} ${error.message}")
            close()
        }
    }

    // NativeAds 가 SDK 를 켠 뒤 부른다.
    fun load(context: Context) {
        if (IS_ENABLED.not() || MaxKeys.REWARDED_AD_UNIT_ID.isBlank() || ad != null) return

        ad = MaxRewardedAd.getInstance(MaxKeys.REWARDED_AD_UNIT_ID, context.applicationContext).apply {
            setListener(listener)
            loadAd()
        }
    }

    // 광고를 띄운다. 닫히면 보상을 받았는지 알려 준다. 준비가 안 됐으면 false 를 돌려주고 띄우지 않는다.
    fun show(activity: Activity, onClosed: (Boolean) -> Unit): Boolean {
        val ad = ad ?: return false

        if (ad.isReady.not()) return false

        isRewarded = false
        this.onClosed = onClosed
        ad.showAd(activity)

        return true
    }

    private fun close() {
        val callback = onClosed

        onClosed = null
        callback?.invoke(isRewarded)
        isRewarded = false
        ad?.loadAd()
    }
}
