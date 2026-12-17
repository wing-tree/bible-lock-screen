package com.duke.orca.android.kotlin.biblelockscreen.store

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.consumePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.TimeUnit

// 프리미엄(월·연 구독, 평생)과 후원을 파는 Play 결제.
// 산 기록은 DataStore 에 남겨 Play 에 닿지 않아도 프리미엄을 그대로 두고, 닿으면 Play 의 구매 내역으로 다시 맞춘다
// (환불되거나 구독이 끝나면 무료로 돌아온다).
object Billing : PurchasesUpdatedListener {
    // 예전에 팔던 광고 제거. 산 사람은 프리미엄 평생으로 친다.
    const val REMOVE_ADS = "remove_ads"
    const val LIFETIME = "premium_lifetime"
    const val SUBSCRIPTION = "premium"

    private const val MONTHLY = "monthly"
    private const val YEARLY = "yearly"

    // 후원(몇 번이든 살 수 있다). 작은 금액부터.
    val SUPPORTS = listOf("support_small", "support_medium", "support_large")

    private val RESTORE_INTERVAL = TimeUnit.HOURS.toMillis(6)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var context: Context
    private lateinit var billingClient: BillingClient

    private var products = emptyMap<String, ProductDetails>()
    private var restoredAt = 0L

    // 프리미엄인지. 광고도 이 값으로 끈다.
    private val _isPremium = MutableStateFlow(false)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    // 구독으로 프리미엄인지(평생이면 false). 구독 관리 단추를 보일지 정한다.
    private val _isSubscribed = MutableStateFlow(false)
    val isSubscribed: StateFlow<Boolean> = _isSubscribed.asStateFlow()

    // 한 번이라도 후원했는지.
    private val _isSupporter = MutableStateFlow(false)
    val isSupporter: StateFlow<Boolean> = _isSupporter.asStateFlow()

    // 스토어에서 받은 상품과 가격. 받기 전이거나 팔지 않는 상품은 비어 있다.
    private val _catalog = MutableStateFlow(Catalog())
    val catalog: StateFlow<Catalog> = _catalog.asStateFlow()

    fun init(context: Context) {
        this.context = context.applicationContext
        _isPremium.value = DataStore.Ad.isAdFree(context)
        _isSupporter.value = DataStore.Premium.isSupporter(context)

        billingClient = BillingClient.newBuilder(context)
            .setListener(this)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()

        connect()
    }

    private fun connect() {
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingResponseCode.OK) {
                    scope.launch {
                        queryProducts()
                        restore()
                    }
                } else {
                    Timber.w("billing setup failed: $billingResult")
                }
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    // 잠금화면 서비스로 앱이 몇 주씩 떠 있으므로, 화면을 열 때 가끔 구매 내역을 다시 맞춘다(구독 만료·환불).
    fun refresh() {
        if (::billingClient.isInitialized.not()) return

        // 켤 때 Play 에 닿지 못했으면 다시 잇는다.
        if (billingClient.isReady.not()) {
            if (billingClient.connectionState == BillingClient.ConnectionState.DISCONNECTED) connect()
            return
        }

        scope.launch {
            if (products.isEmpty()) queryProducts()
            if (restoredAt == 0L || SystemClock.elapsedRealtime() - restoredAt > RESTORE_INTERVAL) restore()
        }
    }

    // 한 번에 같은 종류만 물을 수 있어 일회성과 구독을 나눠 받는다.
    private suspend fun queryProducts() {
        val found = query(ProductType.INAPP, SUPPORTS + LIFETIME) + query(ProductType.SUBS, listOf(SUBSCRIPTION))

        products = found.associateBy { it.productId }
        _catalog.value = Catalog(
            plans = buildMap {
                products[SUBSCRIPTION]?.let { details ->
                    details.offerOf(YEARLY)?.let { put(Plan.YEARLY, it.toOffer()) }
                    details.offerOf(MONTHLY)?.let { put(Plan.MONTHLY, it.toOffer()) }
                }
                products[LIFETIME]?.oneTimePurchaseOfferDetails?.let {
                    put(Plan.LIFETIME, Offer(it.formattedPrice, it.priceAmountMicros))
                }
            },
            supports = buildMap {
                SUPPORTS.forEach { id ->
                    products[id]?.oneTimePurchaseOfferDetails?.let { put(id, it.formattedPrice) }
                }
            }
        )
    }

    private suspend fun query(type: String, ids: List<String>): List<ProductDetails> {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(ids.map {
                QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(type).build()
            })
            .build()

        return billingClient.queryProductDetails(params).productDetailsList.orEmpty()
    }

    // 무료 체험이 있으면 그 혜택을 먼저 고른다(이미 쓴 사람에겐 Play 가 내려 주지 않는다).
    private fun ProductDetails.offerOf(basePlan: String): ProductDetails.SubscriptionOfferDetails? =
        subscriptionOfferDetails?.filter { it.basePlanId == basePlan }
            ?.maxByOrNull { if (it.pricingPhases.pricingPhaseList.first().priceAmountMicros == 0L) 1 else 0 }

    private fun ProductDetails.SubscriptionOfferDetails.toOffer(): Offer {
        val phases = pricingPhases.pricingPhaseList
        val regular = phases.last()
        val trial = phases.first().takeIf { it.priceAmountMicros == 0L }

        return Offer(regular.formattedPrice, regular.priceAmountMicros, trial?.let { Catalog.daysOf(it.billingPeriod) } ?: 0)
    }

    // Play 의 구매 내역으로 프리미엄인지 맞춘다. 산 게 있으면 true, 없으면 false, Play 에 닿지 못하면 null.
    // 일회성과 구독 가운데 하나라도 읽지 못하면 그대로 둔다(산 사람을 무료로 돌리지 않게).
    suspend fun restore(): Boolean? {
        if (::billingClient.isInitialized.not() || billingClient.isReady.not()) return null

        val oneTime = purchases(ProductType.INAPP) ?: return null
        val subscriptions = purchases(ProductType.SUBS) ?: return null
        val lifetime = oneTime.filter { it.isLifetime }
        val isOwned = lifetime.isNotEmpty() || subscriptions.isNotEmpty()

        restoredAt = SystemClock.elapsedRealtime()
        (lifetime + subscriptions).forEach { acknowledge(it) }
        // 사는 도중 앱이 꺼져 쓰지 못한 후원.
        oneTime.filter { it.isSupport }.forEach { consume(it) }
        _isSubscribed.value = subscriptions.isNotEmpty() && lifetime.isEmpty()
        setPremium(isOwned)

        return isOwned
    }

    private suspend fun purchases(type: String): List<Purchase>? {
        val params = QueryPurchasesParams.newBuilder().setProductType(type).build()
        val result = billingClient.queryPurchasesAsync(params)

        if (result.billingResult.responseCode != BillingResponseCode.OK) return null

        return result.purchasesList.filter { it.isPurchased }
    }

    // 결제 창을 띄운다. 상품을 아직 못 받았거나 띄우지 못하면 false.
    fun purchase(activity: Activity, plan: Plan): Boolean = when (plan) {
        Plan.LIFETIME -> launch(activity, LIFETIME)
        Plan.MONTHLY -> launch(activity, SUBSCRIPTION, MONTHLY)
        Plan.YEARLY -> launch(activity, SUBSCRIPTION, YEARLY)
    }

    fun support(activity: Activity, id: String): Boolean = launch(activity, id)

    private fun launch(activity: Activity, id: String, basePlan: String? = null): Boolean {
        val details = products[id] ?: return false
        val builder = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details)

        if (basePlan != null) builder.setOfferToken(details.offerOf(basePlan)?.offerToken ?: return false)

        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(builder.build()))
            .build()

        return billingClient.launchBillingFlow(activity, params).responseCode == BillingResponseCode.OK
    }

    // 결제 대기(PENDING)는 끝날 때 다시 이리로 온다.
    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingResponseCode.OK -> purchases?.filter { it.isPurchased }?.forEach { purchase ->
                purchase.products.forEach { Analytics.purchaseDone(context, it) }

                if (purchase.isSupport) {
                    scope.launch { consume(purchase) }
                } else {
                    if (SUBSCRIPTION in purchase.products) _isSubscribed.value = true

                    setPremium(true)
                    scope.launch { acknowledge(purchase) }
                }
            }
            BillingResponseCode.ITEM_ALREADY_OWNED -> scope.launch { restore() }
            BillingResponseCode.USER_CANCELED -> Unit
            else -> Timber.w("purchase failed: $billingResult")
        }
    }

    private val Purchase.isPurchased: Boolean
        get() = purchaseState == Purchase.PurchaseState.PURCHASED

    private val Purchase.isLifetime: Boolean
        get() = LIFETIME in products || REMOVE_ADS in products

    private val Purchase.isSupport: Boolean
        get() = products.any { it in SUPPORTS }

    // 사흘 안에 확인하지 않으면 Play 가 환불한다.
    private suspend fun acknowledge(purchase: Purchase) {
        if (purchase.isAcknowledged) return

        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        val result = billingClient.acknowledgePurchase(params)

        if (result.responseCode != BillingResponseCode.OK) {
            Timber.w("acknowledge failed: $result")
        }
    }

    // 후원은 써 버려야 다시 할 수 있다. 쓰기에 실패하면 다음 restore 에서 다시 한다.
    private suspend fun consume(purchase: Purchase) {
        _isSupporter.value = true
        DataStore.Premium.putSupporter(context, true)

        val params = ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
        val result = billingClient.consumePurchase(params).billingResult

        if (result.responseCode != BillingResponseCode.OK) {
            Timber.w("consume failed: $result")
        }
    }

    private fun setPremium(value: Boolean) {
        if (_isPremium.value == value) return

        _isPremium.value = value
        DataStore.Ad.putAdFree(context, value)
    }
}
