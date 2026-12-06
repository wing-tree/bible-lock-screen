package com.duke.orca.android.kotlin.biblelockscreen.plan

import android.content.Context
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object PlanDialogs {
    // 하루 분량을 마쳤을 때 축하한다(계획을 모두 마쳤으면 그걸 알린다).
    fun showDayDone(context: Context, plan: ReadingPlan, day: Int) {
        val isCompleted = plan.isCompleted(ReadingPlans.read(context))

        MaterialAlertDialogBuilder(context)
            .setIcon(R.drawable.ic_round_check_circle_24)
            .setTitle(if (isCompleted) context.getString(R.string.plan_completed) else context.getString(R.string.plan_day_done, day + 1))
            .setMessage(context.getString(plan.title))
            .setPositiveButton(R.string.ok, null)
            .show()
    }
}
