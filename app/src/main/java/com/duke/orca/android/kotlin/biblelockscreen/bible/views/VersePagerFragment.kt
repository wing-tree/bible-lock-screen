package com.duke.orca.android.kotlin.biblelockscreen.bible.views

import android.annotation.SuppressLint
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.*
import androidx.activity.OnBackPressedCallback
import androidx.core.view.GravityCompat.END
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import androidx.viewpager2.widget.ViewPager2
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.ad.NativeAds
import com.duke.orca.android.kotlin.biblelockscreen.application.*
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.*
import com.duke.orca.android.kotlin.biblelockscreen.base.views.BaseDialogFragment
import com.duke.orca.android.kotlin.biblelockscreen.base.views.BaseFragment
import com.duke.orca.android.kotlin.biblelockscreen.base.views.FragmentContainerActivity
import com.duke.orca.android.kotlin.biblelockscreen.bible.adapters.VersePagerAdapter
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.BookToChapters
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Content
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.DailyVerses
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Verse
import com.duke.orca.android.kotlin.biblelockscreen.bible.pagetransformer.PageTransformer
import com.duke.orca.android.kotlin.biblelockscreen.bible.unlock.UnlockController
import com.duke.orca.android.kotlin.biblelockscreen.bible.useTranslationFont
import com.duke.orca.android.kotlin.biblelockscreen.bible.viewmodels.VersePagerViewModel
import com.duke.orca.android.kotlin.biblelockscreen.databinding.FragmentVersePagerBinding
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.devicecredential.DeviceCredential
import com.duke.orca.android.kotlin.biblelockscreen.devicecredential.annotation.RequireDeviceCredential
import com.duke.orca.android.kotlin.biblelockscreen.lockscreen.LockBackground
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.Database
import com.duke.orca.android.kotlin.biblelockscreen.plan.Chapter
import com.duke.orca.android.kotlin.biblelockscreen.plan.ReadingPlanFragment
import com.duke.orca.android.kotlin.biblelockscreen.plan.ReadingPlans
import com.duke.orca.android.kotlin.biblelockscreen.review.Review
import com.duke.orca.android.kotlin.biblelockscreen.settings.views.FontSettingsFragment
import com.duke.orca.android.kotlin.biblelockscreen.settings.views.LockScreenSettingsFragment
import com.duke.orca.android.kotlin.biblelockscreen.settings.views.SettingsFragment
import com.duke.orca.android.kotlin.biblelockscreen.store.Billing
import com.duke.orca.android.kotlin.biblelockscreen.store.StoreFragment
import com.duke.orca.android.kotlin.biblelockscreen.widget.DropdownMenu
import com.google.android.material.navigation.NavigationView
import dagger.hilt.android.AndroidEntryPoint
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.schedulers.Schedulers
import io.reactivex.rxjava3.subjects.BehaviorSubject
import kotlin.math.abs
import java.time.LocalDate
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

@AndroidEntryPoint
@RequireDeviceCredential
class VersePagerFragment : BaseFragment<FragmentVersePagerBinding>(),
    BaseDialogFragment.LifecycleCallback,
    BookSelectionDialogFragment.OnBookSelectedListener,
    NavigationView.OnNavigationItemSelectedListener {
    override fun inflate(
        inflater: LayoutInflater,
        container: ViewGroup?
    ): FragmentVersePagerBinding {
        return FragmentVersePagerBinding.inflate(inflater, container, false)
    }

    private val viewModel by viewModels<VersePagerViewModel>()
    private val drawerLayout by lazy { viewBinding.drawerLayout }
    private val versePagerAdapter by lazy { VersePagerAdapter(this) }
    private val unlockController by lazy {
        UnlockController(viewBinding, object : UnlockController.Callback {
            override fun onOutOfRanged() {
                if (DeviceCredential.requireUnlock(requireContext())) {
                    confirmDeviceCredential()
                } else {
                    requireActivity().finish()
                }
            }
        })
    }

    private val limit = 2

    private var currentVerse: Verse? = null
    private var currentPageMargin = 0.0f

    private val onPageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) {
            super.onPageSelected(position)
            viewModel.get(versePagerAdapter.idAt(position))
            updateArrows(position)
            placeAd(position)
        }

        // 끝의 가짜 칸에 멈추면 같은 구절의 진짜 칸으로 옮긴다(넘긴 것으로 치지 않게 광고 자리도 맞춘다).
        override fun onPageScrollStateChanged(state: Int) {
            super.onPageScrollStateChanged(state)
            if (state != ViewPager2.SCROLL_STATE_IDLE) return

            versePagerAdapter.wrap(viewBinding.viewPager2.currentItem)?.let {
                lastPosition = it
                viewBinding.viewPager2.setCurrentItem(it, false)
            }
        }
    }

    private var lastPosition = -1

    // 처음 보이는 카드는 열 때의 차례로, 그 뒤로는 넘긴 방향의 다음 카드(아직 안 보이는 카드)에 붙여
    // 넘기는 중에 광고가 갑자기 생기지 않게 한다.
    private fun placeAd(position: Int) {
        val previous = lastPosition

        lastPosition = position

        if (previous == position) return

        if (previous < 0) {
            NativeAds.onOpened()
            placeFirstAd(position, FIRST_AD_ATTEMPTS)
            return
        }

        NativeAds.onSwiped()

        val next = if (position > previous) position.inc() else position.dec()

        if (next !in 0 until versePagerAdapter.itemCount) return

        val fragment = verseFragmentAt(next) ?: return
        val ad = NativeAds.takeForSwipe() ?: return

        if (fragment.showAd(ad).not()) {
            NativeAds.putBackForSwipe(ad)
        }
    }

    // 첫 카드는 막 만들어지는 중이라 구절이 보이고 자리를 잡을 때까지 잠깐씩 기다렸다가 붙인다.
    private fun placeFirstAd(position: Int, attempts: Int) {
        if (view == null || lastPosition != position) return

        val fragment = verseFragmentAt(position)

        if (fragment?.isReadyForAd != true) {
            if (attempts > 0) {
                viewBinding.viewPager2.postDelayed({ placeFirstAd(position, attempts.dec()) }, FIRST_AD_DELAY)
            }

            return
        }

        val ad = NativeAds.takeForOpen() ?: return

        if (fragment.showAd(ad).not()) {
            NativeAds.putBackForOpen(ad)
        }
    }

    private fun verseFragmentAt(position: Int) =
        childFragmentManager.findFragmentByTag("f${versePagerAdapter.getItemId(position)}") as? VerseFragment

    private val onBackPressedCallback by lazy {
        object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(END)) {
                    drawerLayout.closeDrawer(END)
                } else {
                    if (childFragmentManager.backStackEntryCount > 0) {
                        childFragmentManager.popBackStackImmediate()
                    } else {
                        val unlockWithBackKey = DataStore.LockScreen.getUnlockWithBackKey(requireContext())

                        if (unlockWithBackKey) {
                            finish()
                        } else {
                            viewBinding.frameLayoutUnlock.animateRipple(Duration.SHORT)
                        }
                    }
                }
            }
        }
    }

    private val onDrawListener = ViewTreeObserver.OnDrawListener {
        try {
            with(viewBinding.viewPreviousFake) {
                if (abs(translationX) == 0.0f) {
                    setPageTransformer(PageMargin.small, false)
                    hide(true)
                    viewBinding.viewNextFake.hide(true)
                } else {
                    val position = viewBinding.viewPager2.currentItem

                    if (position > 0) {
                        show()
                    }

                    if (position < versePagerAdapter.itemCount.dec()) {
                        viewBinding.viewNextFake.show()
                    }

                    setPageTransformer(PageMargin.medium, false)
                }
            }
        } catch (e: NullPointerException) {
            Timber.e(e)
        }
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        requireActivity().onBackPressedDispatcher.addCallback(this, onBackPressedCallback)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        super.onCreateView(inflater, container, savedInstanceState)
        putActivityResultLauncher(Key.FRAGMENT_CONTAINER) { activityResult ->
            if (activityResult.resultCode == Activity.RESULT_OK) {
                activityResult.data?.let { data ->
                    if (data.getBooleanExtra(EXTRA_RECREATE, false)) {
                        recreate()
                    }
                }
            }
        }

        putActivityResultLauncher(Key.CHAPTER_PAGER) { activityResult ->
            if (activityResult.resultCode == Activity.RESULT_OK) {
                activityResult.data?.let { data ->
                    if (data.getBooleanExtra(EXTRA_RECREATE, false)) {
                        recreate()
                    }
                }
            }
        }

        putBehaviourSubject(Key.DROPDOWN_MENU, BehaviorSubject.create())
        putBehaviourSubject(Key.VIEW_PAGER2, BehaviorSubject.create())

        return viewBinding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        subscribe()
        bind()
    }

    // 사용자가 고른 배경 사진이 있으면 깔고, 없으면 기기 배경화면이 보이게 비워 둔다.
    override fun onStart() {
        super.onStart()

        viewLifecycleOwner.lifecycleScope.launch {
            val background = withContext(Dispatchers.IO) { LockBackground.load(requireContext().applicationContext) }

            // 시스템 바 뒤까지 덮게 창에 건다. 없으면 비워 기기 배경화면을 비춘다.
            requireActivity().window.setBackgroundDrawable(background ?: ColorDrawable(Color.TRANSPARENT))
        }

        showReadingPlan()
        viewBinding.imageViewSupporter.isVisible = Billing.isSupporter.value
    }

    // 읽기 계획이 있고 오늘 분량이 남았으면 오늘의 읽기를 보여 주고, 누르면 아직 읽지 않은 첫 장을 연다.
    private fun showReadingPlan() {
        val context = requireContext()
        val chapters = if (ReadingPlans.isTodayDone(context)) emptyList() else ReadingPlans.todays(context)
        val read = ReadingPlans.read(context)
        val next = chapters.firstOrNull { it !in read }

        with(viewBinding.textViewReadingPlan) {
            if (ReadingPlans.ENABLED.not() || next == null) {
                visibility = View.GONE
                return
            }

            val bible = viewModel.bibleBook
            val label = Chapter.label(chapters, { bible.name(it) }) { name, range ->
                getString(R.string.plan_chapter_range, name, range)
            }

            text = "${getString(R.string.todays_reading)} · $label"
            visibility = View.VISIBLE
            setOnClickListener {
                Intent(requireContext(), FragmentContainerActivity::class.java).also {
                    it.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    it.putExtra(EXTRA_SIMPLE_NAME, ChapterPagerFragment::class.java.simpleName)
                    it.putExtra(EXTRA_CONTENT, Content(Chapter.book(next), Chapter.chapter(next), 1, ""))
                    getActivityResultLauncher(Key.FRAGMENT_CONTAINER)?.launch(it)
                    overridePendingTransition(R.anim.slide_in_right, R.anim.z_adjustment_bottom)
                }
            }
        }
    }

    override fun onStop() {
        if (viewBinding.drawerLayout.isDrawerOpen(END)) {
            viewBinding.drawerLayout.closeDrawer(END, false)
        }

        super.onStop()
    }

    override fun onDestroyView() {
        // 구절을 정하기 전에 화면이 닫히면 저장된 자리를 덮어쓰지 않는다.
        if (viewBinding.viewPager2.adapter != null) {
            DataStore.Verse.putCurrentVerse(requireContext(), versePagerAdapter.idAt(viewBinding.viewPager2.currentItem))
        }

        viewBinding.viewPreviousFake.viewTreeObserver.removeOnDrawListener(onDrawListener)
        viewBinding.viewPager2.unregisterOnPageChangeCallback(onPageChangeCallback)
        viewBinding.viewPager2.adapter = null
        super.onDestroyView()
    }

    override fun onDetach() {
        onBackPressedCallback.remove()
        super.onDetach()
    }

    override fun onNavigationItemSelected(item: MenuItem): Boolean {
        when(item.itemId) {
            R.id.item_search -> launchFragmentContainerActivity(SearchFragment::class.java.simpleName)
            R.id.item_favorites -> launchFragmentContainerActivity(FavoritesFragment::class.java.simpleName)
            R.id.item_bible -> launchFragmentContainerActivity(ChapterPagerFragment::class.java.simpleName)
            R.id.item_reading_plan -> launchFragmentContainerActivity(ReadingPlanFragment::class.java.simpleName)
            R.id.item_settings -> launchFragmentContainerActivity(SettingsFragment::class.java.simpleName)
            R.id.item_lock_screen -> launchFragmentContainerActivity(LockScreenSettingsFragment::class.java.simpleName)
            R.id.item_font -> launchFragmentContainerActivity(FontSettingsFragment::class.java.simpleName)
            R.id.item_store -> launchFragmentContainerActivity(StoreFragment::class.java.simpleName)
            R.id.item_share_the_app -> shareApplication(requireContext())
            R.id.item_write_review -> Review.launchReviewFlow(requireActivity())
        }

        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bind() {
        unlockController.init()

        viewBinding.navigationView.setNavigationItemSelectedListener(this)
        viewBinding.navigationView.menu.findItem(R.id.item_reading_plan)?.isVisible = ReadingPlans.ENABLED

        viewBinding.imageViewBible.setOnClickListener {
            launchFragmentContainerActivity(ChapterPagerFragment::class.java.simpleName)
        }

        viewBinding.imageViewSearch.setOnClickListener {
            launchFragmentContainerActivity(SearchFragment::class.java.simpleName)
        }

        viewBinding.imageViewFavorite.setOnClickListener {
            launchFragmentContainerActivity(FavoritesFragment::class.java.simpleName)
        }

        viewBinding.imageViewMenu.setOnClickListener {
            with(drawerLayout) {
                if (isDrawerVisible(END).not()) {
                    openDrawer(END)
                }
            }
        }

        viewBinding.linearLayoutBook.setOnClickListener {
            BookSelectionDialogFragment.newInstance(
                currentVerse?.book ?: 0
            ).also {
                it.show(childFragmentManager, it.tag)
            }
        }

        viewBinding.imageViewBook.setOnClickListener {
            viewBinding.linearLayoutBook.performClick()
        }

        viewBinding.dropdownMenuChapter.setOnItemClickListener { position, _ ->
            val book = currentVerse?.book ?: 1

            moveTo(book, position.inc(), 1)
        }

        viewBinding.dropdownMenuVerse.setOnItemClickListener { position, _ ->
            val book = currentVerse?.book ?: 1
            val chapter = currentVerse?.chapter ?: 1

            moveTo(book, chapter, position.inc())
        }

        viewBinding.imageViewPrevious.setOnClickListener {
            with(viewBinding.viewPager2) { setCurrentItem(currentItem.dec(), true) }
        }

        viewBinding.imageViewNext.setOnClickListener {
            with(viewBinding.viewPager2) { setCurrentItem(currentItem.inc(), true) }
        }

        setPageTransformer(PageMargin.medium, false)

        viewLifecycleOwner.lifecycleScope.launch {
            val start = startVerse()

            // 넘긴 구절마다 쌓이는 화면 상태가 잠금 해제 때 1MB 를 넘겨 TransactionTooLargeException 이 난다.
            // 위치는 setCurrentItem 으로 직접 되살리므로 페이저 상태는 저장하지 않는다.
            viewBinding.viewPager2.isSaveEnabled = false
            viewBinding.viewPager2.adapter = versePagerAdapter
            viewBinding.viewPager2.offscreenPageLimit = limit
            viewBinding.viewPager2.registerOnPageChangeCallback(onPageChangeCallback)
            viewBinding.viewPager2.setCurrentItem(versePagerAdapter.positionOf(start).coerceAtLeast(0), false)

            getBehaviourSubject(Key.VIEW_PAGER2)?.onNext(Unit)
        }
    }

    private fun subscribe() {
        ifLet(
            getBehaviourSubject(Key.DROPDOWN_MENU),
            getBehaviourSubject(Key.VIEW_PAGER2)
        ) {
            compositeDisposable.add(Observable.zip(it[0], it[1]) { _, _ ->
            }.subscribe ({
                viewBinding.constraintLayoutContent.fadeIn(Duration.Animation.FADE_IN) {
                    setPageTransformer(PageMargin.small, true) {
                        viewBinding.viewPreviousFake.viewTreeObserver.addOnDrawListener(onDrawListener)
                    }
                }
            }) { t ->
                Timber.e(t)
            })
        }

        compositeDisposable.add(viewModel.behaviorSubject
            .ofType(Verse::class.java)
            .observeOn(AndroidSchedulers.mainThread())
            .subscribeOn(Schedulers.io())
            .subscribe {
                if (currentVerse?.book.not(it.book)) {
                    viewBinding.textViewBook.useTranslationFont(DataStore.Translation.getFileName(requireContext()))
                    viewBinding.textViewBook.text = viewModel.bibleBook.name(it.book)

                    viewBinding.dropdownMenuChapter.setAdapter(
                        DropdownMenu.ArrayAdapter(
                            BookToChapters.findChaptersByBookId(it.book).toStringArray()
                        ), it.chapter.dec()
                    )
                }

                if (currentVerse?.chapter.not(it.chapter)) {
                    viewBinding.dropdownMenuChapter.setText("${it.chapter}")
                }

                if (currentVerse?.verse.not(it.verse)) {
                    viewBinding.dropdownMenuVerse.setText("${it.verse}")
                }

                if (currentVerse?.book.not(it.book) or currentVerse?.chapter.not(it.chapter)) {
                    lifecycleScope.launch {
                        val itemCount = viewModel.getVerseCount(it.book, it.chapter)

                        viewBinding.dropdownMenuVerse.setAdapter(
                            DropdownMenu.ArrayAdapter(
                                intRange(1, itemCount).toStringArray()
                            ), it.verse.dec()
                        )
                    }
                }

                currentVerse = it

                getBehaviourSubject(Key.DROPDOWN_MENU)?.onNext(Unit)
            }
        )
    }

    private fun launchFragmentContainerActivity(simpleName: String) {
        Intent(requireContext(), FragmentContainerActivity::class.java).also {
            it.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            it.putExtra(EXTRA_SIMPLE_NAME, simpleName)
            getActivityResultLauncher(Key.FRAGMENT_CONTAINER)?.launch(it)
            overridePendingTransition(R.anim.slide_in_right, R.anim.z_adjustment_bottom)
        }
    }

    // 첫 구절·마지막 구절에서는 더 갈 곳이 없는 쪽 화살표를 숨긴다.
    private fun updateArrows(position: Int) {
        val isLooping = versePagerAdapter.isLooping

        viewBinding.imageViewPrevious.visibility = if (isLooping || position > 0) View.VISIBLE else View.INVISIBLE
        viewBinding.imageViewNext.visibility = if (isLooping || position < versePagerAdapter.itemCount.dec()) View.VISIBLE else View.INVISIBLE
    }

    // 설정한 구절 순서에 맞춰 시작할 구절 id 를 정한다. 즐겨찾기만 보기면 넘길 목록도 여기서 정한다.
    private suspend fun startVerse(): Int {
        val context = requireContext()
        val current = DataStore.Verse.getCurrentVerse(context)

        return when (DataStore.LockScreen.getVerseOrder(context)) {
            DataStore.LockScreen.VerseOrder.DAILY -> DailyVerses.today().let { (book, chapter, verse) ->
                viewModel.get(book, chapter, verse)?.id ?: current
            }
            DataStore.LockScreen.VerseOrder.FAVORITES -> {
                // 즐겨찾기가 없으면 성경 전체를 그대로 넘긴다.
                viewModel.getFavoriteIds().takeIf { it.isNotEmpty() }?.let { versePagerAdapter.ids = it }
                current
            }
            DataStore.LockScreen.VerseOrder.RANDOM -> Random.nextInt(VERSE_COUNT)
            else -> {
                // 날이 바뀐 뒤 처음 열면 마지막으로 본 구절의 다음 구절(계시록 끝 다음은 창세기 1:1).
                // 며칠 만에 열어도 한 구절만 넘긴다. 처음(기록 없음)은 그대로.
                val today = LocalDate.now().toEpochDay()
                val day = DataStore.Verse.getVerseDay(context)

                if (day != today) DataStore.Verse.putVerseDay(context, today)
                if (day in 1 until today) Math.floorMod(current.inc(), VERSE_COUNT) else current
            }
        }
    }

    private fun moveTo(book: Int, chapter: Int, verse: Int) {
        lifecycleScope.launch(Dispatchers.Main) {
            viewModel.get(book, chapter, verse)?.let {
                // 즐겨찾기만 보다가 목록에 없는 구절로 가면 성경 전체로 돌아간다.
                if (versePagerAdapter.positionOf(it.id) < 0) {
                    versePagerAdapter.ids = null
                    versePagerAdapter.notifyDataSetChanged()
                }

                viewBinding.viewPager2.setCurrentItem(versePagerAdapter.positionOf(it.id), false)
            }
        }
    }

    private fun confirmDeviceCredential() {
        DeviceCredential.confirmDeviceCredential(requireActivity(), object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissCancelled() {
                super.onDismissCancelled()
                unlockController.restore()
            }

            override fun onDismissError() {
                super.onDismissError()
                unlockController.restore()
            }

            override fun onDismissSucceeded() {
                super.onDismissSucceeded()
                requireActivity().finish()
            }
        })
    }

    private fun setPageTransformer(
        pageMargin: Float,
        scheduleAnimation: Boolean,
        onPageAnimationEnd: (() -> Unit)? = null
    ) {
        try {
            if (currentPageMargin == pageMargin) return

            viewBinding.viewPager2.setPageTransformer(PageTransformer(
                pageMargin,
                scheduleAnimation
            ).apply {
                onPageAnimationEnd?.let {
                    setPageAnimatorListener(object : PageTransformer.PageAnimatorListener {
                        override fun onPageAnimationEnd() {
                            it.invoke()
                        }
                    })
                }
            })

            currentPageMargin = pageMargin
        } catch (e: NullPointerException) {
            Timber.e(e)
        }
    }

    override fun onBookSelected(dialogFragment: BookSelectionDialogFragment, item: BookSelectionDialogFragment.AdapterItem.Book) {
        delayOnLifecycle(Duration.Delay.DISMISS) {
            dialogFragment.dismiss()
        }

        moveTo(item.index.inc(), 1, 1)
    }

    override fun onDialogFragmentViewCreated(tag: String) {
        when(tag) {
            BookSelectionDialogFragment.TAG -> {
                delayOnLifecycle(Duration.Delay.ROTATE) {
                    viewBinding.imageViewBook.rotate(180.0f, Duration.Animation.ROTATION)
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
        }
    }

    private fun recreate() {
        viewBinding.viewPreviousFake.viewTreeObserver.removeOnDrawListener(onDrawListener)

        Database.refresh(requireContext())

        findNavController().navigate(
            R.id.bibleVersePagerFragment,
            arguments,
            NavOptions.Builder()
                .setPopUpTo(R.id.bibleVersePagerFragment, true)
                .build()
        )
    }

    companion object {
        private const val PACKAGE_NAME = "${Application.PACKAGE_NAME}.bible.views"

        // 첫 카드가 준비되길 기다리는 간격과 횟수(합쳐 약 3초).
        private const val FIRST_AD_DELAY = 100L
        private const val FIRST_AD_ATTEMPTS = 30

        private object Key {
            const val CHAPTER_PAGER = "$PACKAGE_NAME.CHAPTER_PAGER"
            const val DEVICE_CREDENTIAL = "$PACKAGE_NAME.DEVICE_CREDENTIAL"
            const val DROPDOWN_MENU = "$PACKAGE_NAME.DROPDOWN_MENU"
            const val FRAGMENT_CONTAINER = "$PACKAGE_NAME.FRAGMENT_CONTAINER"
            const val VIEW_PAGER2 = "$PACKAGE_NAME.VIEW_PAGER2"
        }
    }
}