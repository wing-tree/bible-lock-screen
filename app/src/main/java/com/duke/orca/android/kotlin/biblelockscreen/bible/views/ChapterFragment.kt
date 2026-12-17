package com.duke.orca.android.kotlin.biblelockscreen.bible.views

import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Application
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Duration
import com.duke.orca.android.kotlin.biblelockscreen.application.fadeIn
import com.duke.orca.android.kotlin.biblelockscreen.application.isNonZero
import com.duke.orca.android.kotlin.biblelockscreen.base.LinearLayoutManagerWrapper
import com.duke.orca.android.kotlin.biblelockscreen.base.views.ViewStubFragment
import com.duke.orca.android.kotlin.biblelockscreen.ad.ChapterMrec
import com.duke.orca.android.kotlin.biblelockscreen.ad.NativeAds
import com.duke.orca.android.kotlin.biblelockscreen.bible.adapters.ChapterMrecAdapter
import com.duke.orca.android.kotlin.biblelockscreen.bible.adapters.WordAdapter
import com.duke.orca.android.kotlin.biblelockscreen.bible.copyToClipboard
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Content
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Font
import com.duke.orca.android.kotlin.biblelockscreen.bible.share
import com.duke.orca.android.kotlin.biblelockscreen.bible.shareAsImage
import com.duke.orca.android.kotlin.biblelockscreen.bible.viewmodels.ChapterViewModel
import com.duke.orca.android.kotlin.biblelockscreen.databinding.FragmentChapterBinding
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.listen.BibleReader
import com.duke.orca.android.kotlin.biblelockscreen.plan.PlanDialogs
import com.duke.orca.android.kotlin.biblelockscreen.plan.PlanFooterAdapter
import com.duke.orca.android.kotlin.biblelockscreen.plan.ReadingPlans
import com.duke.orca.android.kotlin.biblelockscreen.plan.Chapter
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.math.roundToInt

@FlowPreview
@AndroidEntryPoint
class ChapterFragment : ViewStubFragment(),
    OptionChoiceDialogFragment.OnOptionChoiceListener
{
    override val layoutResource: Int
        get() = R.layout.fragment_chapter

    private val viewModel by viewModels<ChapterViewModel>()
    private val book by lazy { arguments?.getInt(Key.BOOK) ?: 1 }
    private val chapter by lazy { arguments?.getInt(Key.CHAPTER) ?: 1 }

    private val wordAdapter by lazy {
        WordAdapter(requireContext()).apply {
            setOnOptionsItemSelectedListener(object : WordAdapter.OnOptionsItemSelectedListener {
                override fun onOptionsItemSelected(
                    item: WordAdapter.AdapterItem.Word,
                    optionsItem: WordAdapter.OptionsItem
                ) {
                    when(optionsItem) {
                        is WordAdapter.OptionsItem.Highlight -> viewModel.updateHighlightColor(item.id, optionsItem.highlightColor)
                        is WordAdapter.OptionsItem.Favorite -> viewModel.updateFavorite(item.id, optionsItem.liked)
                        is WordAdapter.OptionsItem.More -> {
                            OptionChoiceDialogFragment.newInstance(options, item.content).also {
                                it.show(childFragmentManager, it.tag)
                            }
                        }
                    }
                }
            })
        }
    }

    // 장 끝 광고. 지금 보고 있는 장(RESUMED)에만 붙는다.
    private val mrecAdapter = ChapterMrecAdapter()

    // 읽기 계획에 든 장이면 장 끝에 "읽음 완료" 버튼을 둔다.
    private val planFooterAdapter = PlanFooterAdapter { onMarkReadClick(it) }

    private val options by lazy { arrayOf(getString(R.string.copy), getString(R.string.share), getString(R.string.share_as_image)) }

    private var _viewBinding: FragmentChapterBinding? = null
    private val viewBinding: FragmentChapterBinding get() = _viewBinding!!

    override fun onInflate(view: View) {
        _viewBinding = FragmentChapterBinding.bind(view)

//        viewModel.highlightColor.observe(viewLifecycleOwner, { highlightColor ->
//            wordAdapter.setHighlightColor(highlightColor) { adapterItem ->
//                adapterItem.also {
//                    if (it is WordAdapter.AdapterItem.Word && it.highlightColor.isNonZero()) {
//                        viewModel.updateHighlightColor(it.id, highlightColor)
//                    }
//                }
//            }
//        })

        with(viewBinding) {
            val position = viewModel.getPosition(book, chapter)

            recyclerViewChapter.apply {
                adapter = ConcatAdapter(wordAdapter, planFooterAdapter, mrecAdapter)
                layoutManager = LinearLayoutManagerWrapper(requireContext())
                setHasFixedSize(true)

                with(itemAnimator) {
                    if (this is SimpleItemAnimator) {
                        supportsChangeAnimations = false
                    }
                }

                // 장 끝 몇 절 앞까지 오면 장 끝 광고를 받는다(받는 순간 노출로 세므로 미리 받지 않는다).
                addOnScrollListener(object : RecyclerView.OnScrollListener() {
                    override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                        loadMrecNearEnd()
                    }
                })

                addOnItemTouchListener(pinchToZoom())

                delayOnLifecycle(Duration.Delay.SCROLL) {
                    scrollToPosition(position)
                    fadeIn(Duration.Animation.FADE_IN)
                }
            }
        }

        // 광고를 받아 두었고 보여 줄 수 있으면, 이 장을 보는 동안 장 끝에 붙인다.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                // 옆 장은 미리 그려 두므로(그땐 RESUMED 가 아니라 받지 않음), 스크롤이 없는 짧은 장은 이 장을 볼 때 한 번 더 본다.
                _viewBinding?.recyclerViewChapter?.post { loadMrecNearEnd() }

                try {
                    combine(ChapterMrec.isReady, NativeAds.isAvailable) { ready, available -> ready && available }
                        .collect { mrecAdapter.isShown = it }
                } finally {
                    mrecAdapter.isShown = false
                }
            }
        }

        // 읽기 계획이 바뀌면(읽음 표시·계획 바꾸기) 장 끝 버튼을 다시 그린다.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                ReadingPlans.version.collect {
                    val context = context ?: return@collect

                    planFooterAdapter.update(
                        ReadingPlans.ENABLED && ReadingPlans.isInPlan(context, book, chapter),
                        ReadingPlans.isRead(context, book, chapter)
                    )
                }
            }
        }

        // 성경 듣기로 이 장을 읽고 있으면 읽는 구절을 표시하고 따라간다.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                BibleReader.state.collect { showReading(it) }
            }
        }
    }

    // 두 손가락으로 벌리고 오므려 본문 글자 크기를 1 씩 바꾼다. 집는 동안엔 화면에만 바꾸고 손을 떼면 저장한다.
    private fun pinchToZoom(): RecyclerView.OnItemTouchListener {
        var startSize = DataStore.Font.DEFAULT_SIZE
        var scale = 1f
        var anchorPosition = RecyclerView.NO_POSITION
        var anchorOffset = 0

        val detector = ScaleGestureDetector(requireContext(), object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                val recyclerView = _viewBinding?.recyclerViewChapter ?: return false

                startSize = wordAdapter.currentFont?.size ?: DataStore.Font.DEFAULT_SIZE
                scale = 1f

                // 손가락 사이에 있던 구절을 그 자리에 붙잡아 둔다.
                val child = recyclerView.findChildViewUnder(detector.focusX, detector.focusY)
                anchorPosition = child?.let { recyclerView.getChildAdapterPosition(it) } ?: RecyclerView.NO_POSITION
                anchorOffset = (child?.top ?: 0) - recyclerView.paddingTop

                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                scale *= detector.scaleFactor

                val font = wordAdapter.currentFont ?: Font.getDefaultFont()
                val size = (startSize * scale).roundToInt().toFloat()
                    .coerceIn(DataStore.Font.MIN_SIZE, DataStore.Font.MAX_SIZE)

                if (size != font.size) {
                    wordAdapter.setFont(font.copy(size = size))
                    showFontSize(size)

                    if (anchorPosition != RecyclerView.NO_POSITION) {
                        (_viewBinding?.recyclerViewChapter?.layoutManager as? LinearLayoutManager)
                            ?.scrollToPositionWithOffset(anchorPosition, anchorOffset)
                    }
                }

                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                val size = wordAdapter.currentFont?.size ?: return

                if (size != startSize) viewModel.putFontSize(size)

                _viewBinding?.textViewFontSize?.let { textView ->
                    textView.animate().alpha(0f).setStartDelay(FONT_SIZE_HIDE_DELAY).withEndAction {
                        textView.visibility = View.GONE
                    }
                }
            }
        })

        return object : RecyclerView.OnItemTouchListener {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                detector.onTouchEvent(e)

                // 두 번째 손가락이 닿으면 장 넘기기(ViewPager2)와 스크롤을 막고 집기를 받는다.
                if (e.pointerCount > 1) {
                    rv.parent?.requestDisallowInterceptTouchEvent(true)
                    rv.stopScroll()
                    return true
                }

                return detector.isInProgress
            }

            override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
                detector.onTouchEvent(e)
            }

            override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
            }
        }
    }

    private fun showFontSize(size: Float) {
        val textView = _viewBinding?.textViewFontSize ?: return

        textView.text = size.roundToInt().toString()
        textView.animate().cancel()
        textView.alpha = 1f
        textView.visibility = View.VISIBLE
    }

    private fun loadMrecNearEnd() {
        if (isResumed.not() || NativeAds.isAvailable.value.not()) return

        val layoutManager = _viewBinding?.recyclerViewChapter?.layoutManager as? LinearLayoutManager ?: return
        val count = wordAdapter.itemCount

        if (count > 0 && layoutManager.findLastVisibleItemPosition() >= count - MREC_LOAD_AHEAD) {
            ChapterMrec.load()
        }
    }

    // 장 끝 "읽음 완료"를 누르면 읽음으로 남기고, 그날 분량을 마쳤으면 축하하고, 아니면 그날 다음 장으로 넘어간다.
    private fun onMarkReadClick(isRead: Boolean) {
        val context = requireContext()

        if (isRead) {
            ReadingPlans.setRead(context, book, chapter, false)
            return
        }

        val day = ReadingPlans.setRead(context, book, chapter, true)
        val plan = ReadingPlans.current(context) ?: return

        if (day >= 0) {
            PlanDialogs.showDayDone(context, plan, day)
        } else {
            ReadingPlans.nextUnread(context, book, chapter)?.let {
                (parentFragment as? ChapterPagerFragment)?.openChapter(Chapter.book(it), Chapter.chapter(it))
            }
        }
    }

    private fun showReading(reading: BibleReader.Reading?) {
        val verse = if (reading != null && reading.book == book && reading.chapter == chapter) reading.verse else -1
        val position = wordAdapter.setReadingVerse(verse)

        if (position < 0) return

        val recyclerView = _viewBinding?.recyclerViewChapter ?: return
        val layoutManager = recyclerView.layoutManager as? LinearLayoutManager ?: return

        // 다 보이지 않을 때만 위에서 1/4 쯤으로 옮긴다.
        if (position < layoutManager.findFirstCompletelyVisibleItemPosition() ||
            position > layoutManager.findLastCompletelyVisibleItemPosition()
        ) {
            layoutManager.scrollToPositionWithOffset(position, recyclerView.height / 4)
        }
    }

    // 화면 맨 위에 보이는 구절 번호. 듣기를 여기서부터 시작한다.
    fun firstVisibleVerse(): Int {
        val layoutManager = _viewBinding?.recyclerViewChapter?.layoutManager as? LinearLayoutManager ?: return 1
        val item = wordAdapter.currentList.getOrNull(layoutManager.findFirstVisibleItemPosition())

        return (item as? WordAdapter.AdapterItem.Word)?.verse ?: 1
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        super.onCreateView(inflater, container, savedInstanceState)

        initData()
        observe()

        return viewStubBinding.root
    }

    override fun onPause() {
        insertPosition()
        super.onPause()
    }

    private fun insertPosition() {
        try {
            val layoutManager = viewBinding.recyclerViewChapter.layoutManager

            if (layoutManager is LinearLayoutManager) {
                val position = layoutManager.findLastCompletelyVisibleItemPosition()

                viewModel.insertPosition(book, chapter, position)
            }
        } catch (e: NullPointerException) {
            Timber.e(e)
        }
    }

    override fun onDestroyView() {
        _viewBinding = null
        super.onDestroyView()
    }

    private fun initData() {
        viewModel.getVerses(book, chapter)
        viewModel.getSubVerses(book, chapter)
        viewModel.getThirdVerses(book, chapter)
    }

    private fun observe() {
        viewModel.pair.observe(viewLifecycleOwner, { (adapterItems, font) ->
            wordAdapter.submitList(adapterItems) {
                wordAdapter.setFont(font)
                showReading(BibleReader.state.value)
            }
        })
    }

    override fun onOptionChoice(
        dialogFragment: DialogFragment,
        option: String,
        content: Content
    ) {
        when(option) {
            options[0] -> {
                copyToClipboard(requireContext(), viewModel.book, content)
                dialogFragment.dismiss()
            }
            options[1] -> {
                share(requireContext(), viewModel.book, content)
                dialogFragment.dismiss()
            }
            options[2] -> {
                shareAsImage(requireContext(), viewModel.book, content)
                dialogFragment.dismiss()
            }
        }
    }

    companion object {
        private const val PACKAGE_NAME = "${Application.PACKAGE_NAME}.bible.views"

        // 장 끝에서 이만큼 앞의 구절이 보이면 장 끝 광고를 받는다(2: 마지막 바로 앞 구절). 받는 순간 노출로 세므로 끝까지 읽을 때만 받는다.
        private const val MREC_LOAD_AHEAD = 2

        // 핀치를 끝내고 글자 크기 표시를 지우기까지(ms).
        private const val FONT_SIZE_HIDE_DELAY = 600L

        private object Key {
            private const val OBJECT_NAME = "Key"
            const val BOOK = "$PACKAGE_NAME.$OBJECT_NAME.BOOK"
            const val CHAPTER = "$PACKAGE_NAME.$OBJECT_NAME.CHAPTER"
        }

        fun newInstance(book: Int, chapter: Int): ChapterFragment {
            return ChapterFragment().apply {
                arguments = Bundle().apply {
                    putInt(Key.BOOK, book)
                    putInt(Key.CHAPTER, chapter)
                }
            }
        }
    }
}