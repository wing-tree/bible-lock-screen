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
import android.content.res.ColorStateList
import android.graphics.Color
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.duke.orca.android.kotlin.biblelockscreen.databinding.FragmentReadingPlanBinding
import com.duke.orca.android.kotlin.biblelockscreen.databinding.PlanDayItemBinding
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

    // 보고 있는 날(0 부터). -1 이면 처음 그릴 때 정한다(오늘 마친 날, 없으면 아직 다 읽지 않은 첫째 날).
    private var selectedDay = -1

    // 지금 그려 둔 장 줄(장 코드, 줄)과 그 줄을 만든 계획·날.
    private var chapterRows: List<Pair<Int, ReadingPlanChapterItemBinding>> = emptyList()
    private var chapterRowsKey: Pair<ReadingPlan, Int>? = null

    private val dayAdapter = DayAdapter { day ->
        selectedDay = day
        render()
    }

    override fun inflate(inflater: LayoutInflater, container: ViewGroup?): FragmentReadingPlanBinding {
        return FragmentReadingPlanBinding.inflate(inflater, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 뷰를 다시 만들었으면(뒤로 돌아옴) 장 줄도 새로 만든다.
        chapterRows = emptyList()
        chapterRowsKey = null

        viewBinding.categoryPlans.textViewCategory.setText(R.string.plan_choose)
        viewBinding.buttonChangePlan.setOnClickListener {
            isChoosing = true
            render()
            viewBinding.nestedScrollView.post {
                viewBinding.nestedScrollView.smoothScrollTo(0, viewBinding.categoryPlans.root.top)
            }
        }

        bindPlans()

        viewBinding.recyclerViewDays.apply {
            adapter = dayAdapter
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            itemAnimator = null
        }

        viewBinding.buttonNextDay.setOnClickListener {
            selectedDay++
            render()
            scrollToSelectedDay()
        }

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
        selectedDay = 0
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

            linearLayoutProgress.isVisible = hasPlan
            recyclerViewDays.isVisible = hasPlan
            textViewDone.isVisible = false
            buttonNextDay.isVisible = false
            categoryReading.root.isVisible = hasPlan && isCompleted.not()
            linearLayoutChapters.isVisible = hasPlan && isCompleted.not()
            buttonStartReading.isVisible = hasPlan && isCompleted.not()
            textViewCompleted.isVisible = isCompleted
            buttonChangePlan.isVisible = hasPlan && isChoosing.not()
            categoryPlans.root.isVisible = hasPlan.not() || isChoosing
            linearLayoutPlans.isVisible = hasPlan.not() || isChoosing

            if (plan == null) {
                linearLayoutChapters.removeAllViews()
                chapterRows = emptyList()
                chapterRowsKey = null
                return
            }

            val isFirstRender = selectedDay < 0

            if (isFirstRender) {
                selectedDay = ReadingPlans.todayDoneDay(context).takeIf { it >= 0 } ?: plan.currentDay(read)
            }

            selectedDay = selectedDay.coerceIn(0, plan.days - 1)

            val day = selectedDay
            val isDayDone = plan.isDayDone(day, read)

            textViewPlan.setText(plan.title)
            textViewDay.text = getString(R.string.plan_days_done, plan.completedDays(read), plan.days)
            progressIndicator.setProgressCompat(plan.percent(read), false)
            textViewPercent.text = getString(R.string.plan_percent, plan.percent(read))

            recyclerViewDays.isVisible = isCompleted.not()
            dayAdapter.submit(plan, read, day)

            if (isFirstRender) scrollToSelectedDay()

            categoryReading.textViewCategory.text = getString(R.string.plan_day_title, day + 1)
            textViewDone.isVisible = isDayDone && isCompleted.not()
            textViewDone.text = getString(R.string.plan_day_done, day + 1)
            buttonStartReading.isVisible = isDayDone.not() && isCompleted.not()
            buttonNextDay.isVisible = isDayDone && isCompleted.not() && day + 1 < plan.days

            val chapters = plan.day(day)

            // 계획·날이 바뀔 때만 줄을 새로 만든다. 체크만 바뀌면 있는 줄을 고쳐, 다른 줄의 체크 애니메이션이 다시 돌지 않게 한다.
            val rowsKey = plan to day
            val isNewRows = rowsKey != chapterRowsKey

            if (isNewRows) {
                chapterRowsKey = rowsKey
                linearLayoutChapters.removeAllViews()
                chapterRows = chapters.map { code ->
                    code to ReadingPlanChapterItemBinding.inflate(layoutInflater, linearLayoutChapters, true).apply {
                        textViewChapter.text = label(listOf(code))
                        checkBox.setOnClickListener {
                            val isRead = code !in ReadingPlans.read(context)
                            val doneDay = ReadingPlans.setRead(context, Chapter.book(code), Chapter.chapter(code), isRead)

                            if (doneDay >= 0) PlanDialogs.showDayDone(context, plan, doneDay)
                        }
                        root.setOnClickListener { open(Chapter.book(code), Chapter.chapter(code)) }
                    }
                }
            }

            chapterRows.forEach { (code, row) ->
                val isRead = code in read

                row.textViewChapter.setTextColor(
                    ContextCompat.getColor(context, if (isRead) R.color.medium_emphasis else R.color.high_emphasis)
                )
                row.checkBox.isChecked = isRead
                // 새로 만든 줄은 애니메이션 없이 바로 그 상태로 보인다.
                if (isNewRows) row.checkBox.jumpDrawablesToCurrentState()
            }

            // 그날 분량에서 아직 읽지 않은 첫 장부터 연다.
            val next = chapters.firstOrNull { it !in read } ?: chapters.firstOrNull()

            buttonStartReading.setOnClickListener {
                next?.let { open(Chapter.book(it), Chapter.chapter(it)) }
            }
        }
    }

    private fun scrollToSelectedDay() {
        val recyclerView = viewBinding.recyclerViewDays

        recyclerView.post {
            val layoutManager = recyclerView.layoutManager as? LinearLayoutManager ?: return@post
            val itemWidth = resources.getDimensionPixelSize(R.dimen.width_48dp)

            // 고른 날을 가운데쯤에 둔다.
            layoutManager.scrollToPositionWithOffset(selectedDay, (recyclerView.width - itemWidth) / 2)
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

// 날짜 띠. 고른 날은 칠하고, 마친 날은 체크로 보인다.
private class DayAdapter(private val onClick: (Int) -> Unit) : RecyclerView.Adapter<DayAdapter.ViewHolder>() {
    class ViewHolder(val binding: PlanDayItemBinding) : RecyclerView.ViewHolder(binding.root)

    private var plan: ReadingPlan? = null
    private var read: Set<Int> = emptySet()
    private var selected = 0

    @android.annotation.SuppressLint("NotifyDataSetChanged")
    fun submit(plan: ReadingPlan, read: Set<Int>, selected: Int) {
        this.plan = plan
        this.read = read
        this.selected = selected
        notifyDataSetChanged()
    }

    override fun getItemCount() = plan?.days ?: 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(PlanDayItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val plan = plan ?: return
        val context = holder.itemView.context
        val accent = ContextCompat.getColor(context, R.color.accent_text)
        val isSelected = position == selected
        val isDone = plan.isDayDone(position, read)

        with(holder.binding) {
            textViewDay.text = if (isDone) "" else "${position + 1}"
            textViewDay.setTextColor(ContextCompat.getColor(context, if (isSelected) R.color.white else R.color.high_emphasis))
            textViewDay.backgroundTintList = ColorStateList.valueOf(
                when {
                    isSelected -> accent
                    isDone -> ContextCompat.getColor(context, R.color.divider)
                    else -> Color.TRANSPARENT
                }
            )
            imageViewDone.isVisible = isDone
            imageViewDone.setImageResource(R.drawable.ic_round_check_24)
            imageViewDone.imageTintList = ColorStateList.valueOf(if (isSelected) ContextCompat.getColor(context, R.color.white) else accent)
            root.contentDescription = "${position + 1}"
            textViewDay.setOnClickListener { onClick(position) }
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
