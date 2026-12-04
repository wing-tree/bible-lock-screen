package com.duke.orca.android.kotlin.biblelockscreen.bible.views

import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.ad.CardAd
import com.duke.orca.android.kotlin.biblelockscreen.ad.NativeAds
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Application
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.BLANK
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Duration
import com.duke.orca.android.kotlin.biblelockscreen.application.fadeIn
import com.duke.orca.android.kotlin.biblelockscreen.application.hide
import com.duke.orca.android.kotlin.biblelockscreen.application.isNotVisible
import com.duke.orca.android.kotlin.biblelockscreen.application.show
import com.duke.orca.android.kotlin.biblelockscreen.base.views.BaseFragment
import com.duke.orca.android.kotlin.biblelockscreen.bible.copyToClipboard
import com.duke.orca.android.kotlin.biblelockscreen.bible.hyphenated
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Content
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Font
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Verse
import com.duke.orca.android.kotlin.biblelockscreen.bible.share
import com.duke.orca.android.kotlin.biblelockscreen.bible.shareAsImage
import com.duke.orca.android.kotlin.biblelockscreen.bible.viewmodels.VerseViewModel
import com.duke.orca.android.kotlin.biblelockscreen.databinding.FragmentVerseBinding
import com.applovin.mediation.MaxAd
import com.applovin.mediation.nativeAds.MaxNativeAdView
import com.like.LikeButton
import com.like.OnLikeListener
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.atomic.AtomicBoolean

@AndroidEntryPoint
class VerseFragment : BaseFragment<FragmentVerseBinding>(),
    OptionChoiceDialogFragment.OnOptionChoiceListener {
    private val viewModel by viewModels<VerseViewModel>()
    private val options by lazy { arrayOf(getString(R.string.copy), getString(R.string.share), getString(R.string.share_as_image)) }
    private val onResumed = AtomicBoolean(false)

    private var currentFont: Font? = null
    private var ad: CardAd? = null

    // 카드에 틀만 붙이고 아직 그리지 않은 네이티브. 그리면(render) MAX 가 노출로 세므로, 카드가 보일 때(onResume) 그린다.
    private var unrendered: Pair<MaxNativeAdView, MaxAd>? = null

    override fun inflate(
        inflater: LayoutInflater,
        container: ViewGroup?
    ): FragmentVerseBinding {
        return FragmentVerseBinding.inflate(inflater, container, false)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        super.onCreateView(inflater, container, savedInstanceState)
        observe(viewBinding)

        val id = arguments?.getInt(Key.ID) ?: 0

        viewModel.loadVerseById(id)

        return viewBinding.root
    }

    // 페이저는 넘기기가 멈춘 뒤 지금 보이는 카드만 resume 한다. 네이티브는 이때 그리고,
    // 카드에 붙은 배너는 그 카드가 보이는 동안만 새로고침한다.
    override fun onResume() {
        super.onResume()
        onResumed.set(true)
        renderNativeAd()
        (ad as? CardAd.Banner)?.view?.startAutoRefresh()
    }

    override fun onPause() {
        onResumed.set(false)
        (ad as? CardAd.Banner)?.view?.stopAutoRefresh()
        super.onPause()
    }

    private fun observe(binding: FragmentVerseBinding) {
        viewModel.triple.observe(viewLifecycleOwner) { triple ->
            triple?.let { (verse, subVerse, font) ->
                val typeface = binding.textViewWord.typeface

                with(font) {
                    currentFont?.let {
                        if (it.contentEquals(this)) {
                            return@with
                        }
                    }

                    binding.textViewWord.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
                    binding.textViewWord.typeface =
                        Typeface.create(typeface, if (bold) Typeface.BOLD else Typeface.NORMAL)
                    binding.textViewWord.gravity = textAlignment

                    binding.textViewSubWord.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
                    binding.textViewSubWord.typeface =
                        Typeface.create(typeface, if (bold) Typeface.BOLD else Typeface.NORMAL)
                    binding.textViewSubWord.gravity = textAlignment

                    with(
                        size.minus(
                            when {
                                size > 16.0f -> 4
                                size > 24.0f -> 8
                                else -> 2
                            }
                        )
                    ) {
                        binding.textViewBook.setTextSize(TypedValue.COMPLEX_UNIT_DIP, this)
                        binding.textViewChapter.setTextSize(TypedValue.COMPLEX_UNIT_DIP, this)
                        binding.textViewColon.setTextSize(TypedValue.COMPLEX_UNIT_DIP, this)
                        binding.textViewVerse.setTextSize(TypedValue.COMPLEX_UNIT_DIP, this)

                        binding.textViewSubBook.setTextSize(TypedValue.COMPLEX_UNIT_DIP, this)
                        binding.textViewSubChapter.setTextSize(TypedValue.COMPLEX_UNIT_DIP, this)
                        binding.textViewSubColon.setTextSize(TypedValue.COMPLEX_UNIT_DIP, this)
                        binding.textViewSubVerse.setTextSize(TypedValue.COMPLEX_UNIT_DIP, this)
                    }

                    currentFont = this
                }

                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = font.textAlignment
                    binding.linearLayout.layoutParams = this
                    binding.linearLayoutSub.layoutParams = this
                }

                bind(binding, verse, subVerse)
            }
        }
    }

    private fun bind(binding: FragmentVerseBinding, verse: Verse, subVerse: Verse?) {
        binding.textViewWord.text = verse.word.hyphenated()
        binding.textViewBook.text = viewModel.bible.name(verse.book)
        binding.textViewChapter.text = "${verse.chapter}"
        binding.textViewVerse.text = "${verse.verse}"

        subVerse?.let {
            binding.textViewSubWord.show()
            binding.linearLayoutSub.show()

            binding.textViewSubWord.text = it.word.hyphenated()
            binding.textViewSubBook.text = viewModel.subBible?.name(it.book) ?: BLANK
            binding.textViewSubChapter.text = "${it.chapter}"
            binding.textViewSubVerse.text = "${it.verse}"
        } ?: run {
            binding.textViewSubWord.hide()
            binding.linearLayoutSub.hide()
        }

        binding.likeButton.isLiked = verse.favorite
        binding.likeButton.setOnLikeListener(object : OnLikeListener {
            override fun liked(likeButton: LikeButton?) {
                addToFavorites(verse.id)
            }

            override fun unLiked(likeButton: LikeButton?) {
                deleteFavorites(verse.id)
            }
        })

        binding.imageViewMoreVert.setOnClickListener {
            OptionChoiceDialogFragment.newInstance(options, verse.content).also {
                it.show(childFragmentManager, it.tag)
            }
        }

        with(binding.nestedScrollView) {
            if (isNotVisible) {
                if (onResumed.get()) {
                    delayOnLifecycle(Duration.Delay.SCROLL) {
                        fadeIn(Duration.Animation.FADE_IN)
                    }
                } else {
                    show()
                }
            }
        }
    }

    // 구절이 보이고 자리를 잡아, 광고를 붙일지 잴 수 있는지.
    val isReadyForAd: Boolean
        get() = view != null && ad == null && viewBinding.nestedScrollView.isVisible && viewBinding.nestedScrollView.height > 0

    // 구절 아래 빈자리에 광고가 들어갈 때만 붙인다. 구절이 길어 자리가 없으면 false 를 돌려 다음 카드로 미룬다.
    fun showAd(ad: CardAd): Boolean {
        if (this.ad != null || viewBinding.nestedScrollView.isNotVisible) return false

        val shown = when (ad) {
            is CardAd.Native -> showNativeAd(ad.ad)
            is CardAd.Banner -> showBanner(ad)
        }

        if (shown) {
            viewBinding.frameLayoutAd.show()
            this.ad = ad
        }

        return shown
    }

    // 구절 아래 빈 높이.
    private fun freeHeight(): Int {
        val content = viewBinding.nestedScrollView.getChildAt(0) as ViewGroup
        val contentHeight = content.children
            .filter { it.isVisible }
            .maxOfOrNull { it.bottom + (it.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin } ?: 0

        return viewBinding.nestedScrollView.height - contentHeight
    }

    private fun showNativeAd(ad: MaxAd): Boolean {
        val nativeAd = ad.nativeAd ?: return false
        val adView = NativeAds.createAdView(requireContext())

        // 자리를 재려고 글자를 먼저 채운다. 실제 그리기(render)는 들어갈 때만 한다(그리면 노출로 잡힌다).
        adView.titleTextView?.text = nativeAd.title ?: nativeAd.advertiser
        adView.bodyTextView?.text = nativeAd.body
        adView.callToActionButton?.text = nativeAd.callToAction
        adView.callToActionButton?.isVisible = nativeAd.callToAction.isNullOrBlank().not()
        adView.iconImageView?.setImageDrawable(nativeAd.icon?.drawable)

        val widthSpec = View.MeasureSpec.makeMeasureSpec(viewBinding.root.width, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val freeHeight = freeHeight()

        fun fits(): Boolean {
            adView.measure(widthSpec, heightSpec)

            return adView.measuredHeight <= freeHeight
        }

        // 미디어까지 들어가면 미디어를 붙이고, 모자라면 미디어 없이 한 줄로만 붙인다.
        if (fits().not()) {
            adView.mediaContentViewGroup?.isVisible = false

            if (fits().not()) return false
        }

        // 보이는 카드(열 때의 첫 카드)면 바로 그리고, 넘긴 방향의 다음 카드면 글자만 채운 틀을 붙여 두고 보일 때 그린다.
        // 사용자가 그 카드까지 넘기지 않으면 그리지 않은 채 돌려줘 다음 차례에 다시 쓴다.
        if (isResumed) {
            if (NativeAds.render(adView, ad).not()) return false
        } else {
            unrendered = adView to ad
        }

        viewBinding.frameLayoutAd.addView(adView)

        return true
    }

    private fun renderNativeAd() {
        val (adView, ad) = unrendered ?: return

        unrendered = null

        if (NativeAds.render(adView, ad)) return

        // 그리지 못했다(광고가 만료됐다 등). 틀을 떼고 광고를 돌려준다.
        viewBinding.frameLayoutAd.removeView(adView)
        viewBinding.frameLayoutAd.hide()
        this.ad?.let { NativeAds.giveBack(it) }
        this.ad = null
    }

    // 빈자리에 들어가면 배너(320x50)를 제 크기 그대로 가운데에 둔다.
    private fun showBanner(ad: CardAd.Banner): Boolean {
        val density = resources.displayMetrics.density
        val margin = resources.getDimensionPixelSize(R.dimen.margin_16dp)
        val height = (ad.owner.heightDp * density).toInt()

        if (height + margin > freeHeight()) return false

        val view = ad.owner.take() ?: return false

        (view.parent as? ViewGroup)?.removeView(view)
        viewBinding.frameLayoutAd.addView(
            view,
            FrameLayout.LayoutParams(
                (ad.owner.widthDp * density).toInt(),
                height,
                Gravity.CENTER_HORIZONTAL
            ).apply { topMargin = margin }
        )
        if (isResumed) view.startAutoRefresh()
        ad.view = view

        return true
    }

    override fun onDestroyView() {
        unrendered = null
        ad?.let { NativeAds.giveBack(it) }
        ad = null
        super.onDestroyView()
    }

    private fun addToFavorites(id: Int) {
        viewModel.updateFavorites(id, true)
    }

    private fun deleteFavorites(id: Int) {
        viewModel.updateFavorites(id, false)
    }

    override fun onOptionChoice(
        dialogFragment: DialogFragment,
        option: String,
        content: Content
    ) {
        when(option) {
            options[0] -> {
                copyToClipboard(requireContext(), viewModel.bible, content)
                dialogFragment.dismiss()
            }
            options[1] -> {
                share(requireContext(), viewModel.bible,  content)
                dialogFragment.dismiss()
            }
            options[2] -> {
                shareAsImage(requireContext(), viewModel.bible, content)
                dialogFragment.dismiss()
            }
        }
    }

    companion object {
        private const val PACKAGE_NAME = "${Application.PACKAGE_NAME}.bible.views"

        private object Key {
            const val ID = "$PACKAGE_NAME.ID"
        }

        fun newInstance(id: Int): VerseFragment {
            return VerseFragment().apply {
                arguments = Bundle().apply {
                    putInt(Key.ID, id)
                }
            }
        }
    }
}