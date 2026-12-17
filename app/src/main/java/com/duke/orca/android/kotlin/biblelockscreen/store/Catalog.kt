package com.duke.orca.android.kotlin.biblelockscreen.store

import java.time.Period
import kotlin.math.roundToInt

// 프리미엄을 사는 세 가지 방법.
enum class Plan { YEARLY, MONTHLY, LIFETIME }

// 스토어에서 받은 값. micros 는 할인율 계산에만 쓴다.
data class Offer(val price: String, val micros: Long, val trialDays: Int = 0)

data class Catalog(val plans: Map<Plan, Offer> = emptyMap(), val supports: Map<String, String> = emptyMap()) {
    // 연 구독이 월 구독 열두 번보다 몇 % 싼지. 싸지 않거나 모르면 0.
    val yearlySaving: Int
        get() {
            val yearly = plans[Plan.YEARLY]?.micros ?: return 0
            val monthly = plans[Plan.MONTHLY]?.micros ?: return 0

            if (monthly <= 0L) return 0

            return ((1 - yearly / (monthly * 12.0)) * 100).roundToInt().coerceAtLeast(0)
        }

    companion object {
        // 무료 체험 기간(ISO 8601, P7D·P1W 등)을 날수로. 읽지 못하면 0.
        fun daysOf(period: String): Int = try {
            Period.parse(period).let { it.days + it.months * 30 + it.years * 365 }
        } catch (e: Exception) {
            0
        }
    }
}
