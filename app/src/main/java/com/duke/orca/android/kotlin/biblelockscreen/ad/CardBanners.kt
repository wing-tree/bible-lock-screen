package com.duke.orca.android.kotlin.biblelockscreen.ad

import android.content.Context
import android.view.ViewGroup
import com.unity3d.mediation.LevelPlayAdError
import com.unity3d.mediation.LevelPlayAdInfo
import com.unity3d.mediation.LevelPlayAdSize
import com.unity3d.mediation.banner.LevelPlayBannerAdView
import com.unity3d.mediation.banner.LevelPlayBannerAdViewListener
import timber.log.Timber

// 네이티브가 비었을 때 구절 카드에 대신 붙이는 배너. 잠금화면 화면마다 320x90·320x50 을 하나씩 받아 두고,
// 구절 아래 빈자리에 들어가는 큰 쪽을 붙인다(카드 빈자리가 MREC 300x250 에는 늘 모자라다).
// 배너 단위를 같이 쓴다. 받아 둔 동안엔 자동 새로고침을 멈추고, 카드에 붙으면 다시 켠다.
// 받지 못하면 RETRY_DELAY 가 지난 뒤 넘길 때(load) 다시 받는다.
class CardBanners(private val context: Context) {
    private val slots = listOf(Slot(LevelPlayAdSize.LARGE), Slot(LevelPlayAdSize.BANNER))
    private val displayed = mutableSetOf<LevelPlayBannerAdView>()

    private var destroyed = false

    val hasReady: Boolean
        get() = slots.any { it.ready != null }

    fun load() {
        if (destroyed) return
        if (LevelPlayKeys.BANNER_AD_UNIT_ID.isBlank() || NativeAds.isInitialized.not() || NativeAds.isHeld) return

        slots.forEach { it.load() }
    }

    // 빈 높이(dp)에 들어가는 가장 큰 배너를 꺼낸다. 꺼내도 바로 다음 것을 받지 않는다(다음에 넘길 때 받는다).
    fun take(freeHeightDp: Int): LevelPlayBannerAdView? {
        val slot = slots.firstOrNull { it.ready != null && it.size.height <= freeHeightDp } ?: return null

        return slot.ready?.also { slot.ready = null }
    }

    // 카드가 사라질 때 돌려받는다. 보인 광고는 버리고, 못 보인 광고는 다음 차례에 다시 쓴다.
    fun giveBack(view: LevelPlayBannerAdView) {
        (view.parent as? ViewGroup)?.removeView(view)

        val slot = slots.firstOrNull { it.size.height == view.adSize?.height }

        if (displayed.remove(view) || destroyed || slot == null || slot.ready != null) {
            view.destroy()
        } else {
            view.pauseAutoRefresh()
            slot.ready = view
        }
    }

    fun destroy() {
        destroyed = true
        slots.forEach { it.destroy() }
    }

    private inner class Slot(val size: LevelPlayAdSize) {
        var loading: LevelPlayBannerAdView? = null
        var ready: LevelPlayBannerAdView? = null

        private var failedAt = 0L

        fun load() {
            if (loading != null || ready != null) return
            if (System.currentTimeMillis() - failedAt < RETRY_DELAY) return

            val config = LevelPlayBannerAdView.Config.Builder()
                .setAdSize(size)
                .build()

            val view = LevelPlayBannerAdView(context, LevelPlayKeys.BANNER_AD_UNIT_ID, config)

            view.setBannerListener(object : LevelPlayBannerAdViewListener {
                override fun onAdLoaded(adInfo: LevelPlayAdInfo) {
                    // 카드에 붙은 뒤의 새로고침도 여기로 온다. 처음 받은 것만 챙긴다.
                    if (loading !== view) return

                    loading = null

                    // 받는 사이에 못 보인 광고를 돌려받았으면 그걸 먼저 쓰고 새 것은 버린다.
                    if (destroyed || ready != null) {
                        view.destroy()
                        return
                    }

                    view.pauseAutoRefresh()
                    ready = view
                }

                override fun onAdLoadFailed(error: LevelPlayAdError) {
                    Timber.w("card banner ${size.description} load failed: $error")

                    if (loading !== view) return

                    loading = null
                    failedAt = System.currentTimeMillis()
                    view.destroy()
                }

                override fun onAdDisplayed(adInfo: LevelPlayAdInfo) {
                    displayed.add(view)
                }
            })

            loading = view
            view.loadAd()
        }

        fun destroy() {
            loading?.destroy()
            ready?.destroy()
            loading = null
            ready = null
        }
    }

    companion object {
        private const val RETRY_DELAY = 60_000L
    }
}
