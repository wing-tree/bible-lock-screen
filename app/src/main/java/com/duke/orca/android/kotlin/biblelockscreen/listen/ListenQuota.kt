package com.duke.orca.android.kotlin.biblelockscreen.listen

import android.content.Context
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.store.Billing
import java.time.LocalDate

// 듣기 시간 한도. 하루 FREE_MS 는 무료(자정에 다시 채움), 다 쓰면 리워드 광고 한 번에 REWARD_MS 씩 더 준다.
// 광고로 받은 시간은 날이 바뀌어도 남는다. 광고 제거를 샀으면 한도가 없다(설치 직후 광고를 쉬는 사흘은 한도 그대로).
object ListenQuota {
    const val FREE_MS = 15 * 60_000L
    const val REWARD_MS = 30 * 60_000L

    val isUnlimited: Boolean
        get() = Billing.isPremium.value

    fun remainingMs(context: Context): Long {
        if (isUnlimited) return Long.MAX_VALUE

        rollDay(context)

        val free = (FREE_MS - DataStore.Listen.getUsedMs(context)).coerceAtLeast(0L)

        return free + DataStore.Listen.getBonusMs(context)
    }

    fun hasTime(context: Context) = remainingMs(context) > 0L

    // 화면에 보일 남은 시간(분, 올림).
    fun remainingMinutes(context: Context): Int =
        ((remainingMs(context) + 59_999L) / 60_000L).toInt()

    // 읽은 시간을 깎는다. 오늘 무료 몫을 먼저 쓰고, 모자라면 광고로 받은 시간을 쓴다.
    fun consume(context: Context, ms: Long) {
        if (isUnlimited) return

        rollDay(context)

        val used = DataStore.Listen.getUsedMs(context)
        val free = (FREE_MS - used).coerceAtLeast(0L)
        val fromFree = minOf(free, ms)

        if (fromFree > 0L) DataStore.Listen.putUsedMs(context, used + fromFree)

        val rest = ms - fromFree

        if (rest > 0L) {
            val bonus = DataStore.Listen.getBonusMs(context)
            DataStore.Listen.putBonusMs(context, (bonus - rest).coerceAtLeast(0L))
        }
    }

    fun reward(context: Context) {
        DataStore.Listen.putBonusMs(context, DataStore.Listen.getBonusMs(context) + REWARD_MS)
    }

    private fun rollDay(context: Context) {
        val today = LocalDate.now().toEpochDay()

        if (DataStore.Listen.getDay(context) != today) {
            DataStore.Listen.putDay(context, today)
            DataStore.Listen.putUsedMs(context, 0L)
        }
    }
}
