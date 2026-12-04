package com.duke.orca.android.kotlin.biblelockscreen.ad

import android.content.Context
import android.os.SystemClock
import android.view.ViewGroup
import com.applovin.mediation.MaxAd
import com.applovin.mediation.MaxAdFormat
import com.applovin.mediation.MaxAdViewAdListener
import com.applovin.mediation.MaxAdViewConfiguration
import com.applovin.mediation.MaxError
import com.applovin.mediation.ads.MaxAdView
import timber.log.Timber
import java.util.concurrent.TimeUnit

// 네이티브가 비었을 때 구절 카드에 대신 붙이는 320x50 배너(AppLovin MAX). 잠금화면 화면마다 하나를 받아 두고,
// 구절 아래 빈자리에 들어가면 붙인다(카드 빈자리가 MREC 300x250 에는 늘 모자라다).
// 받아 둔 동안엔 자동 새로고침을 멈추고, 카드에 붙으면 그 카드가 보이는 동안만 켠다(VerseFragment).
// 받지 못하면 MIN_RETRY_DELAY 부터 두 배씩 늘려 MAX_RETRY_DELAY 까지 기다린 뒤 넘길 때(load) 다시 받는다.
// 잠금화면을 열 때마다 새로 만들어지므로 기다리는 때는 인스턴스가 아니라 companion 에 둔다.
class CardBanners(private val context: Context) {
    private var destroyed = false
    private var loading: MaxAdView? = null
    private var ready: MaxAdView? = null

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
        if (SystemClock.elapsedRealtime() < retryAt) return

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
                failures = 0
                retryAt = 0L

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
                view.destroy()

                val delay = (MIN_RETRY_DELAY shl failures.coerceAtMost(5)).coerceAtMost(MAX_RETRY_DELAY)

                failures++
                retryAt = SystemClock.elapsedRealtime() + delay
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
        private val MIN_RETRY_DELAY = TimeUnit.MINUTES.toMillis(1)
        private val MAX_RETRY_DELAY = TimeUnit.MINUTES.toMillis(30)

        // 연달아 받지 못한 횟수와, 그다음 받기를 시작해도 되는 때(SystemClock.elapsedRealtime 기준).
        private var failures = 0
        private var retryAt = 0L
    }
}
