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
import com.duke.orca.android.kotlin.biblelockscreen.databinding.NativeAdVerseBinding
import com.ironsource.mediationsdk.ads.nativead.LevelPlayNativeAd
import com.unity3d.mediation.banner.LevelPlayBannerAdView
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

    override fun onResume() {
        super.onResume()
        onResumed.set(true)
    }

    override fun onPause() {
        onResumed.set(false)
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
            is CardAd.Native -> showNativeAd(ad.nativeAd)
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

    private fun showNativeAd(nativeAd: LevelPlayNativeAd): Boolean {
        val binding = viewBinding
        val adBinding = NativeAdVerseBinding.inflate(layoutInflater, binding.frameLayoutAd, false)

        adBinding.textViewAdTitle.text = nativeAd.title ?: nativeAd.advertiser
        adBinding.textViewAdBody.text = nativeAd.body
        adBinding.textViewAdCallToAction.text = nativeAd.callToAction
        adBinding.textViewAdCallToAction.isVisible = nativeAd.callToAction.isNullOrBlank().not()
        adBinding.imageViewAdIcon.setImageDrawable(nativeAd.icon?.drawable)
        adBinding.imageViewAdIcon.isVisible = nativeAd.icon?.drawable != null

        val widthSpec = View.MeasureSpec.makeMeasureSpec(binding.root.width, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val freeHeight = freeHeight()

        fun fits(): Boolean {
            adBinding.root.measure(widthSpec, heightSpec)

            val adHeight = adBinding.root.measuredHeight +
                    (adBinding.root.layoutParams as ViewGroup.MarginLayoutParams).topMargin

            return adHeight <= freeHeight
        }

        // 미디어까지 들어가면 미디어를 붙이고, 모자라면 미디어 없이 한 줄로만 붙인다.
        if (fits().not()) {
            adBinding.mediaViewAd.isVisible = false

            if (fits().not()) return false
        }

        with(adBinding.root) {
            setTitleView(adBinding.textViewAdTitle)
            setBodyView(adBinding.textViewAdBody)
            setCallToActionView(adBinding.textViewAdCallToAction)
            setIconView(adBinding.imageViewAdIcon)
            if (adBinding.mediaViewAd.isVisible) setMediaView(adBinding.mediaViewAd)
            registerNativeAdViews(nativeAd)
        }

        binding.frameLayoutAd.addView(adBinding.root)

        return true
    }

    // 빈자리에 들어가는 배너(320x90 또는 320x50)를 제 크기 그대로 가운데에 둔다.
    private fun showBanner(ad: CardAd.Banner): Boolean {
        val density = resources.displayMetrics.density
        val margin = resources.getDimensionPixelSize(R.dimen.margin_16dp)
        val view = ad.owner.take(((freeHeight() - margin) / density).toInt()) ?: return false
        val size = view.adSize ?: return false.also { ad.owner.giveBack(view) }

        (view.parent as? ViewGroup)?.removeView(view)
        viewBinding.frameLayoutAd.addView(
            view,
            FrameLayout.LayoutParams(
                (size.width * density).toInt(),
                (size.height * density).toInt(),
                Gravity.CENTER_HORIZONTAL
            ).apply { topMargin = margin }
        )
        view.resumeAutoRefresh()
        ad.view = view

        return true
    }

    override fun onDestroyView() {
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