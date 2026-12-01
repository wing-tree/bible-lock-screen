package com.duke.orca.android.kotlin.biblelockscreen.ad

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.facebook.ads.AdSettings
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.BuildConfig
import com.duke.orca.android.kotlin.biblelockscreen.store.Billing
import com.ironsource.mediationsdk.ads.nativead.LevelPlayNativeAd
import com.ironsource.mediationsdk.ads.nativead.LevelPlayNativeAdListener
import com.ironsource.mediationsdk.adunit.adapter.utility.AdInfo
import com.ironsource.mediationsdk.logger.IronSourceError
import com.unity3d.mediation.banner.LevelPlayBannerAdView
import com.unity3d.mediation.LevelPlay
import com.unity3d.mediation.LevelPlayConfiguration
import com.unity3d.mediation.LevelPlayInitError
import com.unity3d.mediation.LevelPlayInitListener
import com.unity3d.mediation.LevelPlayInitRequest
import timber.log.Timber
import java.util.concurrent.TimeUnit

// 잠금화면 구절 카드에 섞는 네이티브 광고. 하나를 받아 두고, 꺼내 가면 바로 다음 것을 받는다.
// 잠금화면을 OPEN_INTERVAL 번 열 때마다 첫 카드에, 한 판 안에서는 연 횟수와 상관없이 SWIPE_INTERVAL 장마다 붙인다.
// 차례인데 네이티브가 비었으면 배너(CardBanners)로 대신 채운다.
// 새로 설치하고 GRACE_PERIOD 동안과 광고 제거를 산 뒤에는 네이티브·배너 모두 붙이지 않는다.
object NativeAds {
    private const val OPEN_INTERVAL = 3
    private const val SWIPE_INTERVAL = 7

    private const val RETRY_DELAY = 60_000L
    private val GRACE_PERIOD = TimeUnit.DAYS.toMillis(3)
    private const val META_TEST_DEVICE = "fdd50659-78a2-42d0-b343-027bcb9f5ae7"

    private val handler = Handler(Looper.getMainLooper())
    private val impressed = mutableSetOf<LevelPlayNativeAd>()

    private lateinit var context: Context

    var isInitialized = false
        private set

    private var installedAt = 0L

    // 광고를 쉬는지. 설치한 지 GRACE_PERIOD 가 안 지났거나(처음 며칠의 이탈을 줄이려고) 광고 제거를 샀다.
    val isHeld: Boolean
        get() = System.currentTimeMillis() - installedAt < GRACE_PERIOD || Billing.isAdFree.value

    // 앱 키가 있어 광고를 쓰는지. SDK 초기화 전에도 연 횟수는 센다.
    private var enabled = false

    private var loading = false
    private var ready: LevelPlayNativeAd? = null

    // 잠금화면을 연 횟수(앱이 다시 떠도 이어서 센다).
    private var opens = 0
        set(value) {
            field = value
            DataStore.Ad.putOpens(context, value)
        }

    // 이번 판의 첫 카드(또는 마지막 광고 카드)에서 몇 장 넘어왔는지.
    private var swipes = 0

    private val listener = object : LevelPlayNativeAdListener {
        override fun onAdLoaded(nativeAd: LevelPlayNativeAd?, adInfo: AdInfo?) {
            loading = false

            // 받는 사이에 못 보인 광고를 돌려받았으면 그걸 먼저 쓰고 새 것은 버린다.
            if (ready == null) ready = nativeAd else nativeAd?.destroyAd()
        }

        override fun onAdLoadFailed(nativeAd: LevelPlayNativeAd?, error: IronSourceError?) {
            Timber.w("native ad load failed: $error")
            loading = false
            nativeAd?.destroyAd()
            handler.postDelayed(::load, RETRY_DELAY)
        }

        override fun onAdImpression(nativeAd: LevelPlayNativeAd?, adInfo: AdInfo?) {
            nativeAd?.let { impressed.add(it) }
        }

        override fun onAdClicked(nativeAd: LevelPlayNativeAd?, adInfo: AdInfo?) = Unit
    }

    fun init(context: Context) {
        // 앱 키가 없으면 광고를 아예 붙이지 않는다.
        if (LevelPlayKeys.APP_KEY.isBlank()) return

        // 광고 제거를 샀으면 SDK 도 켜지 않는다.
        if (Billing.isAdFree.value) return

        this.context = context.applicationContext
        opens = DataStore.Ad.getOpens(context)
        installedAt = try {
            context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        } catch (e: Exception) {
            0L
        }
        enabled = true

        if (BuildConfig.DEBUG) {
            LevelPlay.setAdaptersDebug(true)
            LevelPlay.setMetaData("is_test_suite", "enable")
            // 테스트 에뮬레이터(BibleInYou_Test)가 Meta 테스트 광고를 받게 한다.
            AdSettings.addTestDevice(META_TEST_DEVICE)
        }

        LevelPlay.init(
            context,
            LevelPlayInitRequest.Builder(LevelPlayKeys.APP_KEY).build(),
            object : LevelPlayInitListener {
                override fun onInitSuccess(configuration: LevelPlayConfiguration) {
                    if (BuildConfig.DEBUG) LevelPlay.validateIntegration(context)
                    isInitialized = true
                    load()
                }

                override fun onInitFailed(error: LevelPlayInitError) {
                    Timber.w("LevelPlay init failed: $error")
                }
            }
        )
    }

    private fun load() {
        if (isInitialized.not() || loading || ready != null) return

        loading = true
        LevelPlayNativeAd.Builder()
            .withListener(listener)
            .build()
            .loadAd()
    }

    // 잠금화면이 새로 열렸다.
    fun onOpened() {
        if (enabled.not()) return

        opens++
        swipes = 0
    }

    fun onSwiped() {
        swipes++
    }

    // 첫 카드에 붙일 차례면 꺼내 준다.
    fun takeForOpen(cardBanners: CardBanners?): CardAd? {
        if (isHeld || opens < OPEN_INTERVAL) return null

        return take(cardBanners)?.also { opens = 0 }
    }

    // 넘긴 방향의 다음 카드가 SWIPE_INTERVAL 장째면 꺼내 준다.
    // 다음에 넘기면 광고 카드에 닿아 0 이 되도록 -1 로 둔다.
    fun takeForSwipe(cardBanners: CardBanners?): CardAd? {
        if (isHeld || swipes < SWIPE_INTERVAL.dec()) return null

        return take(cardBanners)?.also { swipes = -1 }
    }

    private fun take(cardBanners: CardBanners?): CardAd? {
        ready?.let {
            ready = null
            load()
            return CardAd.Native(it)
        }

        return cardBanners?.takeIf { it.hasReady }?.let { CardAd.Banner(it) }
    }

    // 카드에 자리가 없어 못 붙였다. 차례를 되돌려 다음 열기(또는 다음 카드)에 다시 쓴다.
    fun putBackForOpen(ad: CardAd) {
        opens = OPEN_INTERVAL
        giveBack(ad)
    }

    fun putBackForSwipe(ad: CardAd) {
        swipes = SWIPE_INTERVAL.dec()
        giveBack(ad)
    }

    fun giveBack(ad: CardAd) {
        when (ad) {
            is CardAd.Native -> giveBack(ad.nativeAd)
            is CardAd.Banner -> ad.view?.let { ad.owner.giveBack(it) }
        }
    }

    // 카드가 사라질 때 돌려받는다. 보인 광고는 버리고, 못 보인 광고는 다음 차례에 다시 쓴다.
    private fun giveBack(nativeAd: LevelPlayNativeAd) {
        if (impressed.remove(nativeAd) || ready != null) {
            nativeAd.destroyAd()
        } else {
            ready = nativeAd
        }

        load()
    }
}

// 구절 카드에 붙는 광고 하나. 네이티브거나, 네이티브가 비어 대신 붙이는 배너.
// 배너는 카드가 빈자리를 잰 뒤 크기를 골라 꺼낸다(view).
sealed interface CardAd {
    class Native(val nativeAd: LevelPlayNativeAd) : CardAd
    class Banner(val owner: CardBanners) : CardAd {
        var view: LevelPlayBannerAdView? = null
    }
}

object LevelPlayKeys {
    // 비어 있으면 광고가 나오지 않는다.
    const val APP_KEY = "295fa9cad"

    // 읽기 화면 아래 배너 단위. 비어 있으면 배너를 붙이지 않는다.
    const val BANNER_AD_UNIT_ID = "4utu7a1opm76mrkc"

    // 네이티브 광고 단위. SDK 9.7 네이티브 API 는 단위 ID 를 받지 않아(앱 키로 대시보드 단위가 잡힌다) 받아만 둔다.
    const val NATIVE_AD_UNIT_ID = "phckhlax6jdk9td4"
}
