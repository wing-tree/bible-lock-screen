package com.duke.orca.android.kotlin.biblelockscreen.ad

import android.content.Context
import android.view.ViewGroup
import com.applovin.mediation.MaxAd
import com.applovin.mediation.MaxAdFormat
import com.applovin.mediation.MaxAdViewAdListener
import com.applovin.mediation.MaxAdViewConfiguration
import com.applovin.mediation.MaxError
import com.applovin.mediation.ads.MaxAdView
import timber.log.Timber

// 네이티브가 비었을 때 구절 카드에 대신 붙이는 320x50 배너(AppLovin MAX). 잠금화면 화면마다 하나를 받아 두고,
// 구절 아래 빈자리에 들어가면 붙인다(카드 빈자리가 MREC 300x250 에는 늘 모자라다).
// 받아 둔 동안엔 자동 새로고침을 멈추고, 카드에 붙으면 다시 켠다.
// 받지 못하면 RETRY_DELAY 가 지난 뒤 넘길 때(load) 다시 받는다.
class CardBanners(private val context: Context) {
    private var destroyed = false
    private var loading: MaxAdView? = null
    private var ready: MaxAdView? = null
    private var failedAt = 0L

    val hasReady: Boolean
        get() = ready != null

    // 배너 높이(dp).
    val heightDp: Int
        get() = MaxAdFormat.BANNER.size.height

    val widthDp: Int
        get() = MaxAdFormat.BANNER.size.width

    fun load() {
        if (destroyed || loading != null || ready != null) return
        if (MaxKeys.CARD_BANNER_AD_UNIT_ID.isBlank() || NativeAds.isInitialized.not() || NativeAds.isHeld) return
        if (System.currentTimeMillis() - failedAt < RETRY_DELAY) return

        // 카드 안에 제 크기(320x50) 그대로 두므로 화면 폭에 맞춰 늘어나는 적응형은 끈다.
        val config = MaxAdViewConfiguration.builder()
            .setAdaptiveType(MaxAdViewConfiguration.AdaptiveType.NONE)
            .build()

        val view = MaxAdView(MaxKeys.CARD_BANNER_AD_UNIT_ID, MaxAdFormat.BANNER, config)

        view.setListener(object : MaxAdViewAdListener {
            override fun onAdLoaded(ad: MaxAd) {
                // 카드에 붙은 뒤의 새로고침도 여기로 온다. 처음 받은 것만 챙긴다.
                if (loading !== view) return

                loading = null

                if (destroyed || ready != null) {
                    view.destroy()
                    return
                }

                view.stopAutoRefresh()
                ready = view
            }

            override fun onAdLoadFailed(adUnitId: String, error: MaxError) {
                Timber.w("card banner load failed: ${error.code} ${error.message}")

                if (loading !== view) return

                loading = null
                failedAt = System.currentTimeMillis()
                view.destroy()
            }

            override fun onAdDisplayed(ad: MaxAd) = Unit
            override fun onAdHidden(ad: MaxAd) = Unit
            override fun onAdClicked(ad: MaxAd) = Unit
            override fun onAdDisplayFailed(ad: MaxAd, error: MaxError) = Unit
            override fun onAdExpanded(ad: MaxAd) = Unit
            override fun onAdCollapsed(ad: MaxAd) = Unit
        })

        loading = view
        view.loadAd()
    }

    // 꺼내도 바로 다음 것을 받지 않는다(다음에 넘길 때 받는다).
    fun take(): MaxAdView? = ready?.also { ready = null }

    // 카드가 사라질 때 돌려받는다. 카드에 붙었던 배너라 버린다.
    fun giveBack(view: MaxAdView) {
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }

    fun destroy() {
        destroyed = true
        loading?.destroy()
        ready?.destroy()
        loading = null
        ready = null
    }

    companion object {
        private const val RETRY_DELAY = 60_000L
    }
}
