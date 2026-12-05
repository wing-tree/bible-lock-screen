package com.duke.orca.android.kotlin.biblelockscreen.ad

import android.os.SystemClock
import android.view.ViewGroup
import com.applovin.mediation.MaxAd
import com.applovin.mediation.MaxAdFormat
import com.applovin.mediation.MaxAdViewAdListener
import com.applovin.mediation.MaxAdViewConfiguration
import com.applovin.mediation.MaxError
import com.applovin.mediation.ads.MaxAdView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.util.concurrent.TimeUnit

// 읽기 화면 장 끝에 붙이는 MREC(300x250, AppLovin MAX). 하나만 받아 두고, 지금 보고 있는 장의 끝에 옮겨 붙인다.
// MAX 는 받는 순간 노출을 세므로, 장 끝 몇 절 앞까지 읽었을 때에야 받는다(ChapterFragment).
// 받아 둔 동안엔 자동 새로고침을 멈추고, 장 끝에 붙어 있는 동안만 켠다.
// 광고를 보여 줄 수 없게 되면(광고 제거·쉬는 기간) 버린다. 받지 못하면 1분부터 두 배씩 30분까지 기다린다.
object ChapterMrec {
    private val MIN_RETRY_DELAY = TimeUnit.MINUTES.toMillis(1)
    private val MAX_RETRY_DELAY = TimeUnit.MINUTES.toMillis(30)

    private var view: MaxAdView? = null
    private var failures = 0
    private var retryAt = 0L

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    fun load() {
        if (view != null) return
        if (MaxKeys.MREC_AD_UNIT_ID.isBlank() || NativeAds.isAvailable.value.not()) return
        if (SystemClock.elapsedRealtime() < retryAt) return

        val config = MaxAdViewConfiguration.builder()
            .setAdaptiveType(MaxAdViewConfiguration.AdaptiveType.NONE)
            .build()

        val adView = MaxAdView(MaxKeys.MREC_AD_UNIT_ID, MaxAdFormat.MREC, config)

        adView.setListener(object : MaxAdViewAdListener {
            override fun onAdLoaded(ad: MaxAd) {
                if (view !== adView) return

                failures = 0
                retryAt = 0L

                // 장 끝에 붙기 전에는 새로고침하지 않는다.
                if (adView.parent == null) adView.stopAutoRefresh()

                _isReady.value = true
            }

            override fun onAdLoadFailed(adUnitId: String, error: MaxError) {
                Timber.w("chapter mrec load failed: ${error.code} ${error.message}")

                if (view !== adView || _isReady.value) return

                destroy()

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

        view = adView
        adView.loadAd()
    }

    // 장 끝 자리에 옮겨 붙이고 새로고침을 켠다.
    fun attach(container: ViewGroup) {
        val adView = view?.takeIf { _isReady.value } ?: return

        if (adView.parent === container) return

        (adView.parent as? ViewGroup)?.removeView(adView)
        container.addView(adView)
        adView.startAutoRefresh()
    }

    // 그 자리에서 떼고 새로고침을 멈춘다(다른 장에 붙었으면 그대로 둔다).
    fun detach(container: ViewGroup) {
        val adView = view ?: return

        if (adView.parent !== container) return

        container.removeView(adView)
        adView.stopAutoRefresh()
    }

    fun destroy() {
        view?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        view = null
        _isReady.value = false
    }
}
