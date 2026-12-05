package com.duke.orca.android.kotlin.biblelockscreen.ad

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.applovin.mediation.MaxAd
import com.applovin.mediation.MaxError
import com.applovin.mediation.nativeAds.MaxNativeAdListener
import com.applovin.mediation.nativeAds.MaxNativeAdLoader
import com.applovin.mediation.nativeAds.MaxNativeAdView
import com.applovin.mediation.nativeAds.MaxNativeAdViewBinder
import com.applovin.sdk.AppLovinMediationProvider
import com.applovin.sdk.AppLovinSdk
import com.applovin.sdk.AppLovinSdkInitializationConfiguration
import com.duke.orca.android.kotlin.biblelockscreen.BuildConfig
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.store.Billing
import com.facebook.ads.AdSettings
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.TimeUnit

// 잠금화면 구절 카드에 섞는 네이티브 광고(AppLovin MAX). 하나를 받아 두고, 꺼내 가면 바로 다음 것을 받는다.
// 잠금화면을 OPEN_INTERVAL 번 열 때마다 첫 카드에, 한 판 안에서는 연 횟수와 상관없이 SWIPE_INTERVAL 장마다 붙인다.
// 차례인데 네이티브가 비었으면 배너(CardBanners)로 대신 채운다.
// 새로 설치하고 GRACE_PERIOD 동안과 광고 제거를 산 뒤에는 네이티브·배너 모두 붙이지 않고, 네이티브를 받지도 않는다.
// 쉬는 기간이 끝나면 다음에 잠금화면을 열 때부터 받는다.
// 받지 못하면 MIN_RETRY_DELAY 부터 두 배씩 늘려 MAX_RETRY_DELAY 까지 기다렸다가 다시 받고, 받으면 처음 간격으로 돌린다.
object NativeAds {
    private const val OPEN_INTERVAL = 3
    private const val SWIPE_INTERVAL = 5

    private val MIN_RETRY_DELAY = TimeUnit.MINUTES.toMillis(1)
    private val MAX_RETRY_DELAY = TimeUnit.MINUTES.toMillis(30)
    private val GRACE_PERIOD = TimeUnit.DAYS.toMillis(1)

    // 테스트 에뮬레이터(BibleInYou_Test)의 광고 ID 와 Meta 해시. 디버그 빌드에서 테스트 광고만 받게 한다.
    private const val TEST_DEVICE_GAID = "150e93cf-bdc0-4f9c-9b3e-40dc1483efde"
    private const val META_TEST_DEVICE = "fdd50659-78a2-42d0-b343-027bcb9f5ae7"

    private val handler = Handler(Looper.getMainLooper())
    private val rendered = mutableSetOf<MaxAd>()

    private lateinit var context: Context
    private var loader: MaxNativeAdLoader? = null

    private val scope = MainScope()

    var isInitialized = false
        private set

    private var sdkStarted = false
    private var installedAt = 0L

    // 광고를 쉬는지. 설치한 지 GRACE_PERIOD 가 안 지났거나(첫날의 이탈을 줄이려고) 광고 제거를 샀다.
    val isHeld: Boolean
        get() = System.currentTimeMillis() - installedAt < GRACE_PERIOD || Billing.isAdFree.value

    // 지금 광고를 보여 줄 수 있는지(SDK 가 켜졌고 쉬는 중이 아니다). 바뀌는 때를 맞춰 화면들이 배너를 붙이거나 뗀다.
    // SDK 가 켜질 때, 쉬는 기간이 끝날 때, 광고 제거를 사거나 환불받을 때, 잠금화면을 열 때 다시 잰다.
    private val _isAvailable = MutableStateFlow(false)
    val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    // SDK 키가 있어 광고를 쓰는지. SDK 초기화 전에도 연 횟수는 센다.
    private var enabled = false

    private var loading = false
    private var ready: MaxAd? = null

    // 연달아 받지 못한 횟수와, 그다음 받기를 시작해도 되는 때(SystemClock.uptimeMillis 기준).
    private var failures = 0
    private var retryAt = 0L
    private val retry = Runnable { load() }

    // 잠금화면을 연 횟수(앱이 다시 떠도 이어서 센다).
    private var opens = 0
        set(value) {
            field = value
            DataStore.Ad.putOpens(context, value)
        }

    // 이번 판의 첫 카드(또는 마지막 광고 카드)에서 몇 장 넘어왔는지.
    private var swipes = 0

    private val listener = object : MaxNativeAdListener() {
        override fun onNativeAdLoaded(nativeAdView: MaxNativeAdView?, ad: MaxAd) {
            loading = false
            failures = 0
            retryAt = 0L

            // 받는 사이에 못 보인 광고를 돌려받았으면 그걸 먼저 쓰고 새 것은 버린다.
            if (ready == null) ready = ad else loader?.destroy(ad)
        }

        override fun onNativeAdLoadFailed(adUnitId: String, error: MaxError) {
            val networks = error.waterfall?.networkResponses.orEmpty().joinToString {
                "${it.mediatedNetwork.name}: ${it.error?.code} ${it.error?.message}"
            }

            Timber.w("native ad load failed: ${error.code} ${error.message} [$networks]")
            loading = false

            val delay = (MIN_RETRY_DELAY shl failures.coerceAtMost(5)).coerceAtMost(MAX_RETRY_DELAY)

            failures++
            retryAt = SystemClock.uptimeMillis() + delay
            handler.removeCallbacks(retry)
            handler.postDelayed(retry, delay)
        }

        // 오래 묵어 쓸 수 없게 된 광고는 버리고 새로 받는다.
        override fun onNativeAdExpired(ad: MaxAd) {
            if (ready === ad) {
                ready = null
                loader?.destroy(ad)
                load()
            }
        }
    }

    fun init(context: Context) {
        // SDK 키가 없으면 광고를 아예 붙이지 않는다.
        if (MaxKeys.SDK_KEY.isBlank()) return

        this.context = context.applicationContext
        opens = DataStore.Ad.getOpens(context)
        installedAt = try {
            context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        } catch (e: Exception) {
            0L
        }
        enabled = true

        // 쉬는 기간이 끝나는 때 바로 받기 시작한다. 기기가 깊이 잠든 동안엔 이 시계가 멈춰 늦을 수 있어 잠금화면을 열 때도 다시 잰다.
        val graceLeft = installedAt + GRACE_PERIOD - System.currentTimeMillis()

        if (graceLeft > 0) handler.postDelayed({ refresh() }, graceLeft)

        // 광고 제거를 사면 받아 둔 광고를 버리고 멈추고, 환불받으면 다시 켠다. 처음 값도 여기로 와서 SDK 를 켠다.
        scope.launch { Billing.isAdFree.collect { refresh() } }
    }

    // 광고 제거를 산 채로는 SDK 를 켜지 않는다.
    private fun startSdk() {
        if (sdkStarted) return

        sdkStarted = true

        val sdk = AppLovinSdk.getInstance(context)
        val config = AppLovinSdkInitializationConfiguration.builder(MaxKeys.SDK_KEY, context)
            .setMediationProvider(AppLovinMediationProvider.MAX)

        if (BuildConfig.DEBUG) {
            sdk.settings.setVerboseLogging(true)
            config.setTestDeviceAdvertisingIds(listOf(TEST_DEVICE_GAID))
            AdSettings.addTestDevice(META_TEST_DEVICE)
        }

        sdk.initialize(config.build()) {
            isInitialized = true

            if (MaxKeys.NATIVE_AD_UNIT_ID.isNotBlank()) {
                loader = MaxNativeAdLoader(MaxKeys.NATIVE_AD_UNIT_ID, this.context).apply {
                    setNativeAdListener(listener)
                }
            }

            RewardedAds.load(this.context)
            refresh()
        }
    }

    // 광고를 보여 줄 수 있는지 다시 재고, 할 수 있으면 받고 없으면 멈춘다.
    private fun refresh() {
        if (enabled.not()) return
        if (Billing.isAdFree.value.not()) startSdk()

        val available = isInitialized && isHeld.not()

        _isAvailable.value = available

        if (available) load() else stop()
    }

    // 다시 받기를 거두고 받아 둔 광고를 버린다. 이미 카드에 붙은 광고는 카드가 사라질 때 돌려받아 버린다.
    private fun stop() {
        handler.removeCallbacks(retry)

        ready?.let {
            ready = null
            loader?.destroy(it)
        }
    }

    // 광고를 쉬는 동안엔 받지 않는다(보여 주지 못할 요청은 보내지 않는다). 다시 받을 때가 안 됐으면 기다린다.
    private fun load() {
        val loader = loader ?: return

        if (isInitialized.not() || isHeld || loading || ready != null) return
        if (SystemClock.uptimeMillis() < retryAt) return

        loading = true
        loader.loadAd()
    }

    // 카드 레이아웃(native_ad_verse)으로 광고 자리를 만든다. render 하기 전엔 광고가 아니라 빈 틀이다.
    fun createAdView(context: Context): MaxNativeAdView {
        val binder = MaxNativeAdViewBinder.Builder(R.layout.native_ad_verse)
            .setTitleTextViewId(R.id.text_view_ad_title)
            .setBodyTextViewId(R.id.text_view_ad_body)
            .setCallToActionButtonId(R.id.text_view_ad_call_to_action)
            .setIconImageViewId(R.id.image_view_ad_icon)
            .setOptionsContentViewGroupId(R.id.frame_layout_ad_options)
            .setMediaContentViewGroupId(R.id.media_view_ad)
            .build()

        return MaxNativeAdView(binder, context)
    }

    // 광고를 틀에 그린다. 그린 광고는 노출된 것으로 보고, 돌려받으면 버린다.
    fun render(adView: MaxNativeAdView, ad: MaxAd): Boolean {
        val loader = loader ?: return false

        if (loader.render(adView, ad).not()) return false

        rendered.add(ad)

        return true
    }

    // 잠금화면이 새로 열렸다.
    fun onOpened() {
        if (enabled.not()) return

        opens++
        swipes = 0

        // 쉬는 기간이 끝났는지 다시 재고, 받아 둔 게 없으면 여기서 받기 시작한다.
        refresh()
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
            is CardAd.Native -> giveBack(ad.ad)
            is CardAd.Banner -> ad.view?.let { ad.owner.giveBack(it) }
        }
    }

    // 카드가 사라질 때 돌려받는다. 그린 광고는 버리고, 못 그린 광고는 다음 차례에 다시 쓴다.
    private fun giveBack(ad: MaxAd) {
        if (rendered.remove(ad) || ready != null || ad.nativeAd?.isExpired == true) {
            loader?.destroy(ad)
        } else {
            ready = ad
        }

        load()
    }
}

// 구절 카드에 붙는 광고 하나. 네이티브거나, 네이티브가 비어 대신 붙이는 배너.
// 배너는 카드가 빈자리를 잰 뒤 꺼낸다(view).
sealed interface CardAd {
    class Native(val ad: MaxAd) : CardAd
    class Banner(val owner: CardBanners) : CardAd {
        var view: com.applovin.mediation.ads.MaxAdView? = null
    }
}

object MaxKeys {
    // 비어 있으면 광고가 나오지 않는다.
    const val SDK_KEY = "3XTFLQIzK5lbOcL7ywk2xy1CHr5OiRO122SgmOPLcWNSzWbvH20hSNTQusm2I90JUNtGgMDTl42ryZwldBf4Pn"

    // 잠금화면 구절 카드 네이티브(Manual). 비어 있으면 네이티브 없이 배너로만 채운다.
    const val NATIVE_AD_UNIT_ID = "31fe96d348e65945"

    // 읽기 화면 아래 배너. 비어 있으면 배너를 붙이지 않는다.
    const val BANNER_AD_UNIT_ID = "73b0b2287d8e51f0"

    // 읽기 화면 장 끝 MREC(300x250). 비어 있으면 장 끝 광고를 붙이지 않는다.
    const val MREC_AD_UNIT_ID = "0011a59e98609c8d"

    // 성경 듣기 시간을 더 받는 리워드. 비어 있으면 광고로 시간을 더 받을 수 없다.
    const val REWARDED_AD_UNIT_ID = "d5ac9bdc107fc167"

    // 네이티브가 비었을 때 구절 카드에 대신 붙이는 배너. 따로 없으면 읽기 화면 배너 단위를 같이 쓴다.
    const val CARD_BANNER_AD_UNIT_ID = BANNER_AD_UNIT_ID
}
