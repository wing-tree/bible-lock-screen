package com.duke.orca.android.kotlin.biblelockscreen.ad

import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.isVisible
import com.unity3d.mediation.LevelPlayAdError
import com.unity3d.mediation.LevelPlayAdInfo
import com.unity3d.mediation.LevelPlayAdSize
import com.unity3d.mediation.banner.LevelPlayBannerAdView
import com.unity3d.mediation.banner.LevelPlayBannerAdViewListener
import timber.log.Timber

// 배너 광고. 단위 ID 가 비었거나 LevelPlay 가 아직 안 켜졌거나 광고를 쉬는 동안(NativeAds.isHeld)엔 붙이지 않는다.
// 자리(container)는 광고를 받은 뒤에야 보이게 한다.
object BannerAds {
    // 읽기 화면 아래 배너.
    fun attach(container: ViewGroup): LevelPlayBannerAdView? {
        val adSize = LevelPlayAdSize.createAdaptiveAdSize(container.context) ?: LevelPlayAdSize.BANNER

        return attach(container, LevelPlayKeys.BANNER_AD_UNIT_ID, adSize, null)
    }

    // 네이티브를 못 받은 구절 카드에 대신 붙이는 MREC(300x250). 위 여백을 두고 가운데 정렬한다.
    fun attachMrec(container: ViewGroup, topMargin: Int): LevelPlayBannerAdView? {
        val layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER_HORIZONTAL
        ).apply { this.topMargin = topMargin }

        return attach(container, LevelPlayKeys.MREC_AD_UNIT_ID, LevelPlayAdSize.MEDIUM_RECTANGLE, layoutParams)
    }

    private fun attach(
        container: ViewGroup,
        adUnitId: String,
        adSize: LevelPlayAdSize,
        layoutParams: ViewGroup.LayoutParams?
    ): LevelPlayBannerAdView? {
        if (adUnitId.isBlank() || NativeAds.isInitialized.not() || NativeAds.isHeld) return null

        val config = LevelPlayBannerAdView.Config.Builder()
            .setAdSize(adSize)
            .build()

        return LevelPlayBannerAdView(container.context, adUnitId, config).apply {
            setBannerListener(object : LevelPlayBannerAdViewListener {
                override fun onAdLoaded(adInfo: LevelPlayAdInfo) {
                    container.isVisible = true
                }

                override fun onAdLoadFailed(error: LevelPlayAdError) {
                    Timber.w("banner ad load failed ($adUnitId): $error")
                }
            })

            if (layoutParams == null) container.addView(this) else container.addView(this, layoutParams)
            loadAd()
        }
    }
}
