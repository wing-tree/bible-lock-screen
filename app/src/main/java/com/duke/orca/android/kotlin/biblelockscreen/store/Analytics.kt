package com.duke.orca.android.kotlin.biblelockscreen.store

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics

// 구매 화면이 어디서 열리고 무엇이 팔리는지 남긴다(개인 정보는 넣지 않는다).
object Analytics {
    fun storeView(context: Context, source: String) = log(context, "store_view", "source" to source)

    fun purchaseTap(context: Context, product: String, source: String) =
        log(context, "purchase_tap", "product" to product, "source" to source)

    fun purchaseDone(context: Context, product: String) = log(context, "purchase_done", "product" to product)

    private fun log(context: Context, name: String, vararg params: Pair<String, String>) {
        FirebaseAnalytics.getInstance(context).logEvent(name, Bundle().apply {
            params.forEach { (key, value) -> putString(key, value) }
        })
    }
}
