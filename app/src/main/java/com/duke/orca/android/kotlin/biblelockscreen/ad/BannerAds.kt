package com.duke.orca.android.kotlin.biblelockscreen.ad

import android.view.ViewGroup
import androidx.core.view.isVisible
import com.applovin.mediation.MaxAd
import com.applovin.mediation.MaxAdFormat
import com.applovin.mediation.MaxAdViewAdListener
import com.applovin.mediation.MaxError
import com.applovin.mediation.ads.MaxAdView
import timber.log.Timber

// 읽기 화면 아래 배너(AppLovin MAX, 화면 폭에 맞춘 적응형). 단위 ID 가 비었거나 SDK 가 아직 안 켜졌거나
// 광고를 쉬는 동안(NativeAds.isHeld)엔 붙이지 않는다. 자리(container)는 광고를 받은 뒤에야 보이게 한다.
object BannerAds {
    fun attach(container: ViewGroup): MaxAdView? {
        if (MaxKeys.BANNER_AD_UNIT_ID.isBlank() || NativeAds.isInitialized.not() || NativeAds.isHeld) return null

        val context = container.context
        val height = MaxAdFormat.BANNER.getAdaptiveSize(context).height
        val heightPx = (height * context.resources.displayMetrics.density).toInt()

        return MaxAdView(MaxKeys.BANNER_AD_UNIT_ID, MaxAdFormat.BANNER, context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx)

            setListener(object : MaxAdViewAdListener {
                override fun onAdLoaded(ad: MaxAd) {
                    container.isVisible = true
                }

                override fun onAdLoadFailed(adUnitId: String, error: MaxError) {
                    Timber.w("banner ad load failed: ${error.code} ${error.message}")
                }

                override fun onAdDisplayed(ad: MaxAd) = Unit
                override fun onAdHidden(ad: MaxAd) = Unit
                override fun onAdClicked(ad: MaxAd) = Unit
                override fun onAdDisplayFailed(ad: MaxAd, error: MaxError) = Unit
                override fun onAdExpanded(ad: MaxAd) = Unit
                override fun onAdCollapsed(ad: MaxAd) = Unit
            })

            container.addView(this)
            loadAd()
        }
    }
}
