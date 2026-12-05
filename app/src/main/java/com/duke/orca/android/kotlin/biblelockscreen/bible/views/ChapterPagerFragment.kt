package com.duke.orca.android.kotlin.biblelockscreen.bible.views

import androidx.core.os.BundleCompat
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.Toolbar
import androidx.fragment.app.*
import androidx.viewpager2.widget.ViewPager2
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.ad.BannerAds
import com.duke.orca.android.kotlin.biblelockscreen.ad.ChapterMrec
import com.duke.orca.android.kotlin.biblelockscreen.ad.NativeAds
import com.duke.orca.android.kotlin.biblelockscreen.application.*
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.*
import com.duke.orca.android.kotlin.biblelockscreen.base.viewmodels.FragmentContainerViewModel
import com.duke.orca.android.kotlin.biblelockscreen.base.views.BaseDialogFragment
import com.duke.orca.android.kotlin.biblelockscreen.base.views.BaseFragment
import com.duke.orca.android.kotlin.biblelockscreen.bible.adapters.ChapterPagerAdapter
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.BookToChapters
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Content
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Translation
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Position
import com.duke.orca.android.kotlin.biblelockscreen.bible.viewmodels.ChapterPagerViewModel
import com.duke.orca.android.kotlin.biblelockscreen.databinding.FragmentChapterPagerBinding
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.Database
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.SubDatabase
import com.duke.orca.android.kotlin.biblelockscreen.settings.views.FontSettingsBottomSheetDialogFragment
import com.applovin.mediation.ads.MaxAdView
import com.duke.orca.android.kotlin.biblelockscreen.settings.views.TranslationSelectionDialogFragment
import com.duke.orca.android.kotlin.biblelockscreen.widget.DropdownMenu
import com.duke.orca.android.kotlin.biblelockscreen.listen.BibleReader
import com.duke.orca.android.kotlin.biblelockscreen.base.views.BaseLockScreenActivity
import com.duke.orca.android.kotlin.biblelockscreen.listen.ListenQuota
import com.duke.orca.android.kotlin.biblelockscreen.listen.ReadingService
import com.duke.orca.android.kotlin.biblelockscreen.ad.RewardedAds
import android.app.NotificationManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runBlocking

@AndroidEntryPoint
class ChapterPagerFragment : BaseFragment<FragmentChapterPagerBinding>(),
    BaseDialogFragment.LifecycleCallback,
    BookSelectionDialogFragment.OnBookSelectedListener,
    TranslationSelectionDialogFragment.OnClickListener
{
    override val toolbar: Toolbar by lazy { viewBinding.toolbar }

    private var bannerAdView: MaxAdView? = null

    private val activityViewModel by activityViewModels<FragmentContainerViewModel>()
    private val viewModel by viewModels<ChapterPagerViewModel>()

    private val fragment: ChapterPagerFragment
        get() = this

    private val onPageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) {
            super.onPageSelected(position)
            viewModel.setCurrentChapter(position.inc())
        }
    }

    private val limit = 2

    private var chapterPagerAdapter: ChapterPagerAdapter? = null
    private var currentBook = 1
    private var currentChapter = 1

    override fun inflate(
        inflater: LayoutInflater,
        container: ViewGroup?
    ): FragmentChapterPagerBinding {
        return FragmentChapterPagerBinding.inflate(inflater, container, false)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        super.onCreateView(inflater, container, savedInstanceState)

        arguments?.let { BundleCompat.getParcelable(it, Key.CONTENT, Content::class.java) }?.let {
            setup(it.book, it.chapter, it.verse)
        } ?: run {
            runBlocking {
                val recentlyRead = viewModel.recentlyReadDataStore.data.flowOn(Dispatchers.IO).first()

                setup(recentlyRead.book, recentlyRead.chapter, 1)
            }
        }

        return viewBinding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // 내비게이션 바를 아래 막대와 같은 색으로 칠한다(다크 모드에서 두 색이 갈라져 보이지 않게).
        (activity as? BaseLockScreenActivity)?.setNavigationBarColor(ContextCompat.getColor(requireContext(), R.color.toolbar))
        bind()
        observe()

        // 광고를 보여 줄 수 있게 되면 바로 배너를 붙이고, 못 보여 주게 되면(광고 제거를 샀다) 뗀다.
        viewLifecycleOwner.lifecycleScope.launch {
            NativeAds.isAvailable.collect { isAvailable ->
                if (isAvailable) {
                    if (bannerAdView == null) bannerAdView = BannerAds.attach(viewBinding.frameLayoutBanner)
                } else {
                    ChapterMrec.destroy()
                    bannerAdView?.let {
                        viewBinding.frameLayoutBanner.removeView(it)
                        it.destroy()
                    }
                    bannerAdView = null
                    viewBinding.frameLayoutBanner.visibility = View.GONE
                }
            }
        }

        setFragmentResultListener(RequestKey.HIGHLIGHTS_FRAGMENT) { _, bundle ->
            val verse = BundleCompat.getParcelable(bundle, Key.CONTENT, Content::class.java)

            verse?.let {
                clear()
                setup(it.book, it.chapter, it.verse)
            }
        }

        setFragmentResultListener(RequestKey.FAVORITES_FRAGMENT) { _, bundle ->
            val verse = BundleCompat.getParcelable(bundle, Key.CONTENT, Content::class.java)

            verse?.let {
                clear()
                setup(it.book, it.chapter, it.verse)
            }
        }
    }

    // 읽기 화면이 가려진 동안엔 아래 배너가 새로고침(새 요청)하지 않게 한다.
    override fun onResume() {
        super.onResume()
        bannerAdView?.startAutoRefresh()
    }

    override fun onPause() {
        bannerAdView?.stopAutoRefresh()
        viewModel.updateRecentlyRead(currentBook, currentChapter)
        super.onPause()
    }

    override fun onBookSelected(
        dialogFragment: BookSelectionDialogFragment,
        item: BookSelectionDialogFragment.AdapterItem.Book
    ) {
        if (currentBook.not(item.book)) {
            clear()
            setup(item.book, 1)
        }

        delayOnLifecycle(Duration.Delay.DISMISS) {
            dialogFragment.dismiss()
        }
    }

    override fun onDialogFragmentViewCreated(tag: String) {
        when(tag){
            BookSelectionDialogFragment.TAG -> {
                delayOnLifecycle(Duration.Delay.ROTATE) {
                    viewBinding.imageViewBook.rotate(180.0f, Duration.Animation.ROTATION)
                }
            }
            TranslationSelectionDialogFragment.TAG -> {
                delayOnLifecycle(Duration.Delay.ROTATE) {
                    viewBinding.imageViewTranslation.rotate(180.0f, Duration.Animation.ROTATION)
                }
            }
        }
    }

    override fun onDialogFragmentViewDestroyed(tag: String) {
        when(tag) {
            BookSelectionDialogFragment.TAG -> {
                delayOnLifecycle(Duration.Delay.ROTATE) {
                    viewBinding.imageViewBook.rotate(0.0f, Duration.Animation.ROTATION)
                }
            }
            TranslationSelectionDialogFragment.TAG -> {
                delayOnLifecycle(Duration.Delay.ROTATE) {
                    viewBinding.imageViewTranslation.rotate(0.0f, Duration.Animation.ROTATION)
                }
            }
        }
    }

    override fun onNegativeButtonClick(dialogFragment: DialogFragment) {
        dialogFragment.dismiss()
    }

    override fun onPositiveButtonClick(
        dialogFragment: DialogFragment,
        translation: Translation.Model,
        subTranslation: Translation.Model?,
        isTranslationChanged: Boolean,
        isSubTranslationChanged: Boolean
    ) {
        if (isTranslationChanged) {
            DataStore.Translation.putFileName(requireContext(), translation.fileName)
        }

        if (isSubTranslationChanged) {
            subTranslation?.let {
                DataStore.Translation.putSubFileName(requireContext(), it.fileName)
            } ?: run {
                DataStore.Translation.putSubFileName(requireContext(), BLANK)
            }
        }

        if (isTranslationChanged || isSubTranslationChanged) {
            activityViewModel.setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_RECREATE, true))
            clear()

            if (isTranslationChanged) {
                Database.refresh(requireContext())
            }

            if (isSubTranslationChanged) {
                SubDatabase.refresh(requireContext())
            }
        }

        delayOnLifecycle(Duration.Delay.DISMISS) {
            if (isTranslationChanged || isSubTranslationChanged) {
                onTranslationChanged()
            }

            dialogFragment.dismiss()
        }
    }

    override fun onDestroyView() {
        (activity as? BaseLockScreenActivity)?.setNavigationBarColor(null)
        limitDialog?.dismiss()
        limitDialog = null
        bannerAdView?.destroy()
        bannerAdView = null
        ChapterMrec.destroy()
        super.onDestroyView()
    }

    private fun clear() {
        viewBinding.viewPager2.adapter = null
        chapterPagerAdapter = null
    }

    private fun setup(book: Int, chapter: Int, verse: Int = -1) {
        with(viewBinding) {
            val fileName = DataStore.Translation.getFileName(requireContext())
            val subFileName = DataStore.Translation.getSubFileName(requireContext())

            textViewTranslation.text = Translation.findNameByFileName(fileName)

            if (subFileName.isNotBlank()) {
                textViewSubTranslation.show()
                textViewSubTranslation.text = Translation.findNameByFileName(subFileName)
            } else {
                textViewSubTranslation.hide()
                textViewSubTranslation.text = BLANK
            }

            textViewBook.text = bible.name(book)

            val chapters =  BookToChapters.findChaptersByBookId(book).toStringArray()

            dropdownMenuChapter.setAdapter(DropdownMenu.ArrayAdapter(chapters))
            chapterPagerAdapter = ChapterPagerAdapter(fragment, book)

            viewModel.insertPosition(Position(book, chapter, verse.dec()))

            viewPager2.apply {
                // 넘긴 장마다 화면 상태가 쌓여 저장 묶음이 커지므로 저장하지 않는다(위치는 setCurrentItem 으로 되살림).
                isSaveEnabled = false
                adapter = chapterPagerAdapter
                offscreenPageLimit = limit
                registerOnPageChangeCallback(onPageChangeCallback)
                setCurrentItem(chapter.dec(), false)
            }
        }

        currentBook = book
    }

    private fun observe() {
        viewModel.currentChapter.observe(viewLifecycleOwner, { chapter ->
            with(viewBinding) {
                dropdownMenuChapter.setText("$chapter")
            }

            currentChapter = chapter
        })

        // 듣는 동안엔 정지 버튼으로 바꾸고, 읽는 장이 넘어가면 화면도 넘긴다(같은 책을 보고 있을 때만).
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var lastChapter = -1

                BibleReader.state.collect { reading ->
                    viewBinding.imageViewListen.setImageResource(
                        if (reading == null) R.drawable.ic_round_headphones_24 else R.drawable.ic_round_stop_24
                    )

                    if (reading != null && reading.book == currentBook && reading.chapter != lastChapter) {
                        if (lastChapter != -1 && reading.chapter != currentChapter) {
                            viewBinding.viewPager2.setCurrentItem(reading.chapter.dec(), true)
                        }

                        lastChapter = reading.chapter
                    }

                    if (reading == null) lastChapter = -1
                }
            }
        }
        // 듣기 시간을 다 썼으면 "광고 보고 더 듣기" 창을 띄운다.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                BibleReader.limit.collect { reading ->
                    if (reading != null) showLimitDialog(reading)
                }
            }
        }
    }

    private var limitDialog: AlertDialog? = null

    private fun showLimitDialog(reading: BibleReader.Reading) {
        if (limitDialog?.isShowing == true) return

        requireContext().getSystemService(NotificationManager::class.java)
            .cancel(ReadingService.LIMIT_NOTIFICATION_ID)

        limitDialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.listen_limit_title)
            .setMessage(R.string.listen_limit_message)
            .setNegativeButton(R.string.cancel) { _, _ -> BibleReader.clearLimit() }
            .setPositiveButton(R.string.listen_watch_ad) { _, _ -> watchAdToListen(reading) }
            .setOnCancelListener { BibleReader.clearLimit() }
            .show()
    }

    // 광고를 끝까지 보면 듣기 시간을 받고 멈춘 자리부터 이어 읽는다.
    private fun watchAdToListen(reading: BibleReader.Reading) {
        val context = requireContext().applicationContext

        BibleReader.clearLimit()

        val isShown = RewardedAds.show(requireActivity()) { isRewarded ->
            if (isRewarded) {
                ListenQuota.reward(context)
                Toast.makeText(
                    context,
                    context.getString(
                        R.string.listen_rewarded,
                        (ListenQuota.REWARD_MS / 60_000L).toInt(),
                        ListenQuota.remainingMinutes(context)
                    ),
                    Toast.LENGTH_LONG
                ).show()
                BibleReader.start(context, reading.book, reading.chapter, reading.verse)
            }
        }

        if (isShown.not()) {
            Toast.makeText(context, R.string.listen_ad_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun bind() {
        with(viewBinding) {
            toolbar.setNavigationOnClickListener {
                requireActivity().onBackPressedDispatcher.onBackPressed()
            }

            constraintLayoutTranslation.setOnClickListener {
                TranslationSelectionDialogFragment().also {
                    it.show(childFragmentManager, it.tag)
                }
            }

            imageViewTranslation.setOnClickListener {
                constraintLayoutTranslation.performClick()
            }

            linearLayoutBook.setOnClickListener {
                viewBinding.imageViewBook.performClick()
            }

            imageViewBook.setOnClickListener {
                BookSelectionDialogFragment.newInstance(
                    currentBook
                ).also {
                    it.show(childFragmentManager, it.tag)
                }
            }

            dropdownMenuChapter.setOnItemClickListener { position, _ ->
                viewPager2.setCurrentItem(position, false)
            }

            imageViewHighlight.setOnClickListener {
                addFragment(HighlightsFragment.newInstance(true))
            }

            imageViewFavorites.setOnClickListener {
                addFragment(FavoritesFragment.newInstance(true))
            }

            // 듣는 중이면 멈추고, 아니면 지금 화면 맨 위 구절부터 메인 성경을 읽는다.
            imageViewListen.setOnClickListener {
                if (BibleReader.state.value != null) {
                    BibleReader.stop(requireContext())
                } else {
                    val position = viewPager2.currentItem
                    val chapter = position.inc()
                    val chapterFragment = childFragmentManager.findFragmentByTag("f$position") as? ChapterFragment
                    val verse = chapterFragment?.firstVisibleVerse() ?: 1

                    BibleReader.start(requireContext(), currentBook, chapter, verse)

                    // 한도가 있으면 남은 시간을 잠깐 알려 준다(시간이 없으면 한도 창이 대신 뜬다).
                    if (ListenQuota.isUnlimited.not() && ListenQuota.hasTime(requireContext())) {
                        Toast.makeText(
                            requireContext(),
                            getString(R.string.listen_remaining, ListenQuota.remainingMinutes(requireContext())),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            imageViewFont.setOnClickListener {
                FontSettingsBottomSheetDialogFragment().also {
                    it.show(childFragmentManager, it.tag)
                }
            }
        }

        val isDarkMode = DataStore.Display.isDarkMode(requireContext())

        if (isDarkMode) {
            viewBinding.imageViewDarkMode.setImageResource(R.drawable.ic_round_light_mode_24)
        } else {
            viewBinding.imageViewDarkMode.setImageResource(R.drawable.ic_round_dark_mode_24)
        }

        viewBinding.imageViewDarkMode.setOnClickListener {
            // 누르면 시스템 설정 따르기를 멈추고 지금과 반대로 정한다.
            val nightMode = if (isDarkMode) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES

            viewModel.updateRecentlyRead(currentBook, currentChapter)

            delayOnLifecycle(Duration.Delay.RECREATE) {
                DataStore.Display.putNightMode(requireContext(), nightMode)
            }
        }
    }

    private fun addFragment(fragment: Fragment) {
        parentFragmentManager.beginTransaction()
            .setCustomAnimations(
                R.anim.slide_in_right,
                R.anim.slide_out_left,
                R.anim.slide_in_left,
                R.anim.slide_out_right
            )
            .setReorderingAllowed(true)
            .add(R.id.fragment_container_view, fragment, fragment.tag)
            .addToBackStack(fragment.tag)
            .commit()
    }

    private fun onTranslationChanged() {
        setup(currentBook, currentChapter)
    }

    companion object {
        fun newInstance(content: Content): ChapterPagerFragment {
            return ChapterPagerFragment().apply {
                arguments = Bundle().apply {
                    putParcelable(Key.CONTENT, content)
                }
            }
        }
    }
}