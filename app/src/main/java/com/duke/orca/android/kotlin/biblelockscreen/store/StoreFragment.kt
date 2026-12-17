package com.duke.orca.android.kotlin.biblelockscreen.store

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.duke.orca.android.kotlin.biblelockscreen.BuildConfig
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.EXTRA_SIMPLE_NAME
import com.duke.orca.android.kotlin.biblelockscreen.base.views.BaseFragment
import com.duke.orca.android.kotlin.biblelockscreen.base.views.FragmentContainerActivity
import com.duke.orca.android.kotlin.biblelockscreen.bible.ShareStyle
import com.duke.orca.android.kotlin.biblelockscreen.databinding.ComparisonRowBinding
import com.duke.orca.android.kotlin.biblelockscreen.databinding.FragmentStoreBinding
import com.duke.orca.android.kotlin.biblelockscreen.databinding.PlanItemBinding
import com.duke.orca.android.kotlin.biblelockscreen.lockscreen.LockScene
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

// 프리미엄 화면. 무료와 프리미엄을 견주고, 구독·평생·후원을 판다.
class StoreFragment : BaseFragment<FragmentStoreBinding>() {
    override val toolbar by lazy { viewBinding.toolbar }

    private val source: String
        get() = arguments?.getString(EXTRA_SOURCE) ?: Source.MENU

    private var catalog = Catalog()
    private var selected = Plan.YEARLY

    override fun inflate(inflater: LayoutInflater, container: ViewGroup?): FragmentStoreBinding =
        FragmentStoreBinding.inflate(inflater, container, false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) Analytics.storeView(requireContext(), source)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        super.onCreateView(inflater, container, savedInstanceState)
        bindComparison(inflater)
        bind()

        return viewBinding.root
    }

    private fun bindComparison(inflater: LayoutInflater) {
        val rows = listOf(
            Row(BLANK_NAME, getString(R.string.premium_free), getString(R.string.premium)),
            Row(R.string.premium_row_bible, CHECK, CHECK),
            Row(R.string.premium_row_marks, CHECK, CHECK),
            Row(R.string.premium_row_photo, CHECK, CHECK),
            Row(R.string.premium_row_ads, DASH, CHECK),
            Row(R.string.premium_row_scenes, LockScene.entries.count { it.isFree }.toString(), LockScene.entries.size.toString()),
            Row(R.string.premium_row_cards, ShareStyle.entries.count { it.isFree }.toString(), ShareStyle.entries.size.toString()),
            Row(R.string.premium_row_parallel, FREE_TRANSLATIONS.toString(), PREMIUM_TRANSLATIONS.toString()),
            Row(R.string.premium_row_backup, DASH, CHECK)
        )

        rows.forEach { row ->
            with(ComparisonRowBinding.inflate(inflater, viewBinding.linearLayoutComparison, true)) {
                if (row.nameResId != BLANK_NAME) textViewName.setText(row.nameResId)

                textViewFree.text = row.free
                textViewPremium.text = row.premium
                // 화면 읽어주기가 기호 대신 포함·미포함으로 읽게 한다.
                textViewFree.contentDescription = spoken(row.free)
                textViewPremium.contentDescription = spoken(row.premium)
            }
        }
    }

    private fun spoken(value: String) = when (value) {
        CHECK -> getString(R.string.premium_included)
        DASH -> getString(R.string.premium_not_included)
        else -> value
    }

    private fun bind() {
        with(viewBinding) {
            planYearly.root.setOnClickListener { select(Plan.YEARLY) }
            planMonthly.root.setOnClickListener { select(Plan.MONTHLY) }
            planLifetime.root.setOnClickListener { select(Plan.LIFETIME) }

            buttonPurchase.setOnClickListener {
                Analytics.purchaseTap(requireContext(), selected.name.lowercase(), source)

                if (Billing.purchase(requireActivity(), selected).not()) showToast(R.string.store_unavailable)
            }

            textViewManage.setOnClickListener { openSubscriptions() }
            textViewRestore.setOnClickListener { restore() }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(Billing.catalog, Billing.isPremium, Billing.isSubscribed, Billing.isSupporter) { catalog, isPremium, isSubscribed, isSupporter ->
                    render(catalog.orSample(), isPremium, isSubscribed, isSupporter)
                }.collect {}
            }
        }
    }

    private fun render(catalog: Catalog, isPremium: Boolean, isSubscribed: Boolean, isSupporter: Boolean) {
        this.catalog = catalog

        with(viewBinding) {
            textViewSubtitle.setText(if (isPremium) R.string.premium_active else R.string.premium_subtitle)
            linearLayoutPurchase.isVisible = isPremium.not() && catalog.plans.isNotEmpty()
            textViewUnavailable.isVisible = isPremium.not() && catalog.plans.isEmpty()
            textViewManage.isVisible = isSubscribed
            textViewRestore.isVisible = isPremium.not()
            linearLayoutSupport.isVisible = catalog.supports.isNotEmpty()
            textViewSupportSummary.setText(if (isSupporter) R.string.support_thanks else R.string.support_summary)

            bindPlan(planYearly, Plan.YEARLY, R.string.plan_yearly)
            bindPlan(planMonthly, Plan.MONTHLY, R.string.plan_monthly)
            bindPlan(planLifetime, Plan.LIFETIME, R.string.plan_lifetime)
            bindSupports()
        }

        if (catalog.plans.isNotEmpty()) select(if (selected in catalog.plans) selected else Plan.entries.first { it in catalog.plans })
    }

    private fun bindPlan(binding: PlanItemBinding, plan: Plan, @StringRes nameResId: Int) {
        val offer = catalog.plans[plan]

        binding.root.isVisible = offer != null

        if (offer == null) return

        val notes = listOfNotNull(
            getString(R.string.plan_trial, offer.trialDays).takeIf { offer.trialDays > 0 },
            getString(R.string.plan_saving, catalog.yearlySaving).takeIf { plan == Plan.YEARLY && catalog.yearlySaving > 0 },
            getString(R.string.plan_lifetime_note).takeIf { plan == Plan.LIFETIME }
        )

        binding.textViewName.setText(nameResId)
        binding.textViewPrice.text = priceOf(plan, offer)
        binding.textViewNote.text = notes.joinToString(" · ")
        binding.textViewNote.isVisible = notes.isNotEmpty()
    }

    private fun priceOf(plan: Plan, offer: Offer) = when (plan) {
        Plan.YEARLY -> getString(R.string.plan_yearly_price, offer.price)
        Plan.MONTHLY -> getString(R.string.plan_monthly_price, offer.price)
        Plan.LIFETIME -> offer.price
    }

    private fun select(plan: Plan) {
        val offer = catalog.plans[plan] ?: return

        selected = plan

        with(viewBinding) {
            mapOf(Plan.YEARLY to planYearly, Plan.MONTHLY to planMonthly, Plan.LIFETIME to planLifetime).forEach { (each, binding) ->
                val isSelected = each == plan

                binding.root.isSelected = isSelected
                binding.root.strokeColor = requireContext().getColor(if (isSelected) R.color.premium_text else R.color.divider)
                binding.root.strokeWidth = resources.getDimensionPixelSize(if (isSelected) R.dimen.margin_2dp else R.dimen.height_1dp)
            }

            buttonPurchase.setText(when {
                plan == Plan.LIFETIME -> R.string.plan_buy
                offer.trialDays > 0 -> R.string.plan_start_trial
                else -> R.string.plan_subscribe
            })
            // 얼마가 언제부터 자동으로 빠지는지 단추 바로 아래에 밝힌다.
            textViewTerms.text = when {
                plan == Plan.LIFETIME -> getString(R.string.plan_lifetime_note)
                offer.trialDays > 0 -> getString(R.string.plan_trial_note, offer.trialDays, priceOf(plan, offer))
                else -> getString(R.string.plan_renewal_note, priceOf(plan, offer))
            }
        }
    }

    private fun bindSupports() {
        val layout = viewBinding.linearLayoutSupportButtons

        layout.removeAllViews()
        catalog.supports.forEach { (id, price) ->
            layout.addView(
                MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    text = price
                    isAllCaps = false
                    maxLines = 1
                    setPadding(0, 0, 0, 0)
                    setTextColor(requireContext().getColor(R.color.premium_text))
                    setOnClickListener {
                        Analytics.purchaseTap(requireContext(), id, source)

                        if (Billing.support(requireActivity(), id).not()) showToast(R.string.store_unavailable)
                    }
                },
                LinearLayout.LayoutParams(0, resources.getDimensionPixelSize(R.dimen.height_48dp), 1f).apply {
                    marginEnd = if (layout.childCount < catalog.supports.size - 1) resources.getDimensionPixelSize(R.dimen.margin_8dp) else 0
                }
            )
        }
    }

    private fun restore() {
        viewLifecycleOwner.lifecycleScope.launch {
            showToast(when (Billing.restore()) {
                true -> R.string.purchases_restored
                false -> R.string.nothing_to_restore
                null -> R.string.store_unavailable
            })
        }
    }

    private fun openSubscriptions() {
        val uri = Uri.parse("https://play.google.com/store/account/subscriptions?sku=${Billing.SUBSCRIPTION}&package=${requireContext().packageName}")

        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (e: Exception) {
            showToast(R.string.store_unavailable)
        }
    }

    private fun showToast(@StringRes resId: Int) {
        Toast.makeText(requireContext(), resId, Toast.LENGTH_SHORT).show()
    }

    // 스토어에 상품이 아직 없거나 에뮬레이터일 때, 디버그 빌드에서만 화면을 보려고 예시 가격을 채운다(결제는 되지 않는다).
    private fun Catalog.orSample() = if (BuildConfig.DEBUG && plans.isEmpty()) {
        Catalog(
            mapOf(
                Plan.YEARLY to Offer("₩14,900", 14_900_000_000, 7),
                Plan.MONTHLY to Offer("₩1,900", 1_900_000_000),
                Plan.LIFETIME to Offer("₩29,900", 29_900_000_000)
            ),
            Billing.SUPPORTS.zip(listOf("₩1,000", "₩5,000", "₩10,000")).toMap()
        )
    } else {
        this
    }

    private class Row(@StringRes val nameResId: Int, val free: String, val premium: String)

    // 어디서 열었는지(구매 이벤트에 남긴다).
    object Source {
        const val MENU = "menu"
        const val SETTINGS = "settings"
        const val SHARE = "share_card"
        const val BACKGROUND = "lock_background"
        const val TRANSLATION = "third_translation"
        const val BACKUP = "backup"
    }

    companion object {
        const val EXTRA_SOURCE = "store_source"

        // 나란히 볼 수 있는 번역본 수.
        const val FREE_TRANSLATIONS = 2
        const val PREMIUM_TRANSLATIONS = 3

        private const val BLANK_NAME = 0
        private const val CHECK = "✓"
        private const val DASH = "–"

        fun newInstance(source: String?) = StoreFragment().apply {
            arguments = Bundle().apply { putString(EXTRA_SOURCE, source) }
        }

        // 잠긴 것을 눌렀을 때 어느 화면에서든 연다.
        fun open(context: Context, source: String) {
            context.startActivity(
                Intent(context, FragmentContainerActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    .putExtra(EXTRA_SIMPLE_NAME, StoreFragment::class.java.simpleName)
                    .putExtra(EXTRA_SOURCE, source)
            )
        }
    }
}
