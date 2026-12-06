package com.duke.orca.android.kotlin.biblelockscreen.plan

import android.content.Context
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

// 읽기 계획 진행을 저장하고 읽는다. 바뀔 때마다 version 을 올려 열린 화면이 다시 그린다.
object ReadingPlans {
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun current(context: Context): ReadingPlan? = ReadingPlan.of(DataStore.Plan.getId(context))

    fun read(context: Context): Set<Int> = DataStore.Plan.getRead(context).mapNotNull { it.toIntOrNull() }.toSet()

    // 새로 시작하면 앞 계획의 기록은 지운다.
    fun start(context: Context, plan: ReadingPlan) {
        DataStore.Plan.putId(context, plan.id)
        DataStore.Plan.putRead(context, emptySet())
        DataStore.Plan.putDoneOn(context, 0L)
        _version.value++
    }

    // 오늘 하루 분량을 마쳤는지(마친 날이 오늘이면 잠금화면의 오늘의 읽기를 숨긴다).
    fun isTodayDone(context: Context) = DataStore.Plan.getDoneOn(context) == today()

    // 오늘의 읽기(아직 다 읽지 않은 첫째 날의 장). 계획이 없거나 다 마쳤으면 빈 목록.
    fun todays(context: Context): List<Int> {
        val plan = current(context) ?: return emptyList()

        return plan.day(plan.currentDay(read(context)))
    }

    // 장을 읽음·안 읽음으로 바꾼다. 이번에 그날 분량을 마쳤으면 true.
    fun setRead(context: Context, book: Int, chapter: Int, isRead: Boolean): Boolean {
        val plan = current(context) ?: return false
        val code = Chapter.code(book, chapter)

        if (plan.contains(code).not()) return false

        val before = read(context)

        if ((code in before) == isRead) return false

        val after = if (isRead) before + code else before - code

        DataStore.Plan.putRead(context, after.map { it.toString() }.toSet())

        val isDayDone = isRead && plan.day(plan.currentDay(before)).let { day -> code in day && day.all { it in after } }

        if (isDayDone) DataStore.Plan.putDoneOn(context, today())

        _version.value++

        return isDayDone
    }

    private fun today() = LocalDate.now().toEpochDay()
}
