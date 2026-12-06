package com.duke.orca.android.kotlin.biblelockscreen.plan

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.appcompat.widget.Toolbar
import androidx.core.view.isVisible
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Key
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.RequestKey
import com.duke.orca.android.kotlin.biblelockscreen.base.views.BaseFragment
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Content
import com.duke.orca.android.kotlin.biblelockscreen.bible.views.ChapterPagerFragment
import com.duke.orca.android.kotlin.biblelockscreen.databinding.FragmentReadingPlanBinding
import com.duke.orca.android.kotlin.biblelockscreen.databinding.PreferenceBinding
import com.duke.orca.android.kotlin.biblelockscreen.databinding.ReadingPlanChapterItemBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

// 읽기 계획 화면. 계획이 없으면 고르고, 있으면 진행률과 오늘의 읽기(장마다 체크)를 보여 준다.
// 읽기 화면에서 열었으면(fragmentResultSetRequired) 고른 장을 결과로 돌려주고 닫는다. 잠금화면에서 열었으면 읽기 화면을 위에 띄운다.
@AndroidEntryPoint
class ReadingPlanFragment : BaseFragment<FragmentReadingPlanBinding>() {
    override val toolbar: Toolbar by lazy { viewBinding.toolbar }

    private val fragmentResultSetRequired by lazy {
        arguments?.getBoolean(Key.FRAGMENT_RESULT_SET_REQUIRED) ?: false
    }

    // 계획 바꾸기를 눌러 계획 목록을 펼쳤는지.
    private var isChoosing = false

    override fun inflate(inflater: LayoutInflater, container: ViewGroup?): FragmentReadingPlanBinding {
        return FragmentReadingPlanBinding.inflate(inflater, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewBinding.categoryPlans.textViewCategory.setText(R.string.plan_choose)
        viewBinding.buttonChangePlan.setOnClickListener {
            isChoosing = true
            render()
            viewBinding.nestedScrollView.post {
                viewBinding.nestedScrollView.smoothScrollTo(0, viewBinding.categoryPlans.root.top)
            }
        }

        bindPlans()

        // 읽기 화면에서 장을 끝까지 읽으면 체크가 바뀐다.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                ReadingPlans.version.collect { render() }
            }
        }
    }

    private fun bindPlans() {
        val inflater = layoutInflater

        viewBinding.linearLayoutPlans.removeAllViews()

        ReadingPlan.entries.forEachIndexed { index, plan ->
            PreferenceBinding.inflate(inflater, viewBinding.linearLayoutPlans, true).apply {
                imageViewIcon.setImageResource(R.drawable.ic_round_event_available_24)
                textViewBody.setText(plan.title)
                textViewSummary.text = getString(R.string.plan_summary, plan.chaptersPerDay, plan.days)
                viewDivider.isVisible = index < ReadingPlan.entries.lastIndex
                root.setOnClickListener { choose(plan) }
            }
        }
    }

    private fun choose(plan: ReadingPlan) {
        val context = requireContext()

        if (ReadingPlans.current(context) == null) {
            start(plan)
            return
        }

        MaterialAlertDialogBuilder(context)
            .setTitle(plan.title)
            .setMessage(R.string.plan_change_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.plan_start) { _, _ -> start(plan) }
            .show()
    }

    private fun start(plan: ReadingPlan) {
        isChoosing = false
        ReadingPlans.start(requireContext(), plan)
        viewBinding.nestedScrollView.scrollTo(0, 0)
    }

    private fun render() {
        val context = context ?: return
        val plan = ReadingPlans.current(context)
        val read = ReadingPlans.read(context)

        with(viewBinding) {
            val hasPlan = plan != null
            val isCompleted = plan?.isCompleted(read) == true
            val isTodayDone = hasPlan && ReadingPlans.isTodayDone(context)

            linearLayoutProgress.isVisible = hasPlan
            textViewDone.isVisible = isTodayDone && isCompleted.not()
            categoryReading.root.isVisible = hasPlan && isCompleted.not()
            linearLayoutChapters.isVisible = hasPlan && isCompleted.not()
            buttonStartReading.isVisible = hasPlan && isCompleted.not()
            textViewCompleted.isVisible = isCompleted
            buttonChangePlan.isVisible = hasPlan && isChoosing.not()
            categoryPlans.root.isVisible = hasPlan.not() || isChoosing
            linearLayoutPlans.isVisible = hasPlan.not() || isChoosing

            if (plan == null) {
                linearLayoutChapters.removeAllViews()
                return
            }

            val day = plan.currentDay(read)

            textViewPlan.setText(plan.title)
            textViewDay.text = getString(R.string.plan_day, (day + 1).coerceAtMost(plan.days), plan.days)
            progressIndicator.setProgressCompat(plan.percent(read), false)
            textViewPercent.text = getString(R.string.plan_percent, plan.percent(read))
            categoryReading.textViewCategory.setText(if (isTodayDone) R.string.next_reading else R.string.todays_reading)

            val chapters = plan.day(day)

            linearLayoutChapters.removeAllViews()

            chapters.forEach { code ->
                ReadingPlanChapterItemBinding.inflate(layoutInflater, linearLayoutChapters, true).apply {
                    val isRead = code in read

                    textViewChapter.text = label(listOf(code))
                    checkBox.isChecked = isRead
                    root.setOnClickListener {
                        ReadingPlans.setRead(context, Chapter.book(code), Chapter.chapter(code), isRead.not())
                    }
                }
            }

            // 그날 분량에서 아직 읽지 않은 첫 장부터 연다.
            val next = chapters.firstOrNull { it !in read } ?: chapters.firstOrNull()

            buttonStartReading.setOnClickListener {
                next?.let { open(Chapter.book(it), Chapter.chapter(it)) }
            }
        }
    }

    private fun label(codes: List<Int>): String {
        val bible = bible

        return Chapter.label(codes, { bible.name(it) }) { name, range -> getString(R.string.plan_chapter_range, name, range) }
    }

    private fun open(book: Int, chapter: Int) {
        val content = Content(book, chapter, 1, "")

        if (fragmentResultSetRequired) {
            setFragmentResult(RequestKey.READING_PLAN, Bundle().apply { putParcelable(Key.CONTENT, content) })
            parentFragmentManager.popBackStackImmediate()
        } else {
            addFragment(R.id.fragment_container_view, parentFragmentManager, ChapterPagerFragment.newInstance(content))
        }
    }

    companion object {
        fun newInstance(fragmentResultSetRequired: Boolean): ReadingPlanFragment {
            return ReadingPlanFragment().apply {
                arguments = Bundle().apply {
                    putBoolean(Key.FRAGMENT_RESULT_SET_REQUIRED, fragmentResultSetRequired)
                }
            }
        }
    }
}

@get:StringRes
val ReadingPlan.title: Int
    get() = when (this) {
        ReadingPlan.BIBLE_YEAR -> R.string.plan_bible_year
        ReadingPlan.NEW_TESTAMENT_90 -> R.string.plan_new_testament_90
        ReadingPlan.GOSPELS_30 -> R.string.plan_gospels_30
    }
