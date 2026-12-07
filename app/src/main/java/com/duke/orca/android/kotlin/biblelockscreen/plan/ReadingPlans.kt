package com.duke.orca.android.kotlin.biblelockscreen.plan

import android.content.Context
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

// 읽기 계획 진행을 저장하고 읽는다. 바뀔 때마다 version 을 올려 열린 화면이 다시 그린다.
object ReadingPlans {
    // 읽기 계획을 앱에 보일지. 다듬는 동안 꺼 둔다(서랍 메뉴·잠금화면 오늘의 읽기·장 끝 읽음 표시가 모두 숨는다).
    // 코드와 저장된 기록은 그대로라 켜면 다시 나온다.
    const val ENABLED = false

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun current(context: Context): ReadingPlan? = ReadingPlan.of(DataStore.Plan.getId(context))

    fun read(context: Context): Set<Int> = DataStore.Plan.getRead(context).mapNotNull { it.toIntOrNull() }.toSet()

    // 새로 시작하면 앞 계획의 기록은 지운다.
    fun start(context: Context, plan: ReadingPlan) {
        DataStore.Plan.putId(context, plan.id)
        DataStore.Plan.putRead(context, emptySet())
        DataStore.Plan.putDoneOn(context, 0L)
        DataStore.Plan.putDoneDay(context, -1)
        _version.value++
    }

    // 오늘 하루 분량을 마쳤는지(마친 날이 오늘이면 잠금화면의 오늘의 읽기를 숨긴다).
    fun isTodayDone(context: Context) = DataStore.Plan.getDoneOn(context) == today()

    // 오늘의 읽기(아직 다 읽지 않은 첫째 날의 장). 계획이 없거나 다 마쳤으면 빈 목록.
    fun todays(context: Context): List<Int> {
        val plan = current(context) ?: return emptyList()

        return plan.day(plan.currentDay(read(context)))
    }

    // 오늘 마친 날(0 부터). 오늘 마친 날이 없으면 -1.
    fun todayDoneDay(context: Context) = if (isTodayDone(context)) DataStore.Plan.getDoneDay(context) else -1

    fun isInPlan(context: Context, book: Int, chapter: Int) = current(context)?.contains(Chapter.code(book, chapter)) == true

    fun isRead(context: Context, book: Int, chapter: Int) = Chapter.code(book, chapter) in read(context)

    // 장을 읽음·안 읽음으로 바꾼다. 이번에 그 장이 든 날을 다 마쳤으면 그날(0 부터), 아니면 -1.
    fun setRead(context: Context, book: Int, chapter: Int, isRead: Boolean): Int {
        val plan = current(context) ?: return -1
        val code = Chapter.code(book, chapter)

        if (plan.contains(code).not()) return -1

        val before = read(context)

        if ((code in before) == isRead) return -1

        val after = if (isRead) before + code else before - code

        DataStore.Plan.putRead(context, after.map { it.toString() }.toSet())

        val day = plan.dayOf(code)
        val isDayDone = isRead && plan.isDayDone(day, after)

        if (isDayDone) {
            DataStore.Plan.putDoneOn(context, today())
            DataStore.Plan.putDoneDay(context, day)
        } else if (isRead.not() && todayDoneDay(context) == day) {
            // 오늘 마친 날의 장을 다시 안 읽음으로 돌리면 오늘 마침도 거둔다(잠금화면 오늘의 읽기가 다시 보이게).
            DataStore.Plan.putDoneOn(context, -1L)
            DataStore.Plan.putDoneDay(context, -1)
        }

        _version.value++

        return if (isDayDone) day else -1
    }

    // 그날 분량에서 이 장 다음으로 읽지 않은 장(없으면 null).
    fun nextUnread(context: Context, book: Int, chapter: Int): Int? {
        val plan = current(context) ?: return null
        val read = read(context)
        val day = plan.day(plan.dayOf(Chapter.code(book, chapter)))

        return day.firstOrNull { it !in read }
    }

    private fun today() = LocalDate.now().toEpochDay()
}
