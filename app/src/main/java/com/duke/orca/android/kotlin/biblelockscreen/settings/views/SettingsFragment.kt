package com.duke.orca.android.kotlin.biblelockscreen.settings.views

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.*
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.BLANK
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.COMMA
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Duration
import com.duke.orca.android.kotlin.biblelockscreen.application.getVersionName
import com.duke.orca.android.kotlin.biblelockscreen.application.shareApplication
import com.duke.orca.android.kotlin.biblelockscreen.base.LinearLayoutManagerWrapper
import com.duke.orca.android.kotlin.biblelockscreen.base.viewmodels.FragmentContainerViewModel
import com.duke.orca.android.kotlin.biblelockscreen.base.views.PreferenceFragment
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Translation
import com.duke.orca.android.kotlin.biblelockscreen.dailyverse.DailyVerseNotice
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.SubDatabase
import com.duke.orca.android.kotlin.biblelockscreen.review.Review
import com.duke.orca.android.kotlin.biblelockscreen.settings.adapters.PreferenceAdapter.AdapterItem
import com.duke.orca.android.kotlin.biblelockscreen.store.Backup
import com.duke.orca.android.kotlin.biblelockscreen.store.Billing
import com.duke.orca.android.kotlin.biblelockscreen.store.StoreFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.StringBuilder

class SettingsFragment : PreferenceFragment(),
    TranslationSelectionDialogFragment.OnClickListener,
    HourChoiceDialogFragment.OnItemClickListener {
    override val toolbar by lazy { viewBinding.toolbar }
    override val toolbarTitleResId: Int = R.string.settings

    private object Id {
        const val TRANSLATION = 0L
        const val DAILY_VERSE_TIME = 1L
    }

    private val activityViewModel by activityViewModels<FragmentContainerViewModel>()

    override fun onNegativeButtonClick(dialogFragment: DialogFragment) {
        delayOnLifecycle(Duration.Delay.DISMISS) {
            dialogFragment.dismiss()
        }
    }

    override fun onHourClick(dialogFragment: DialogFragment, item: Int) {
        DataStore.Notice.putDailyVerseHour(requireContext(), item)
        DailyVerseNotice.schedule(requireContext())
        preferenceAdapter.updateSummary(Id.DAILY_VERSE_TIME, DailyVerseNotice.format(item))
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

            SubDatabase.refresh(requireContext())
        }

        if (isTranslationChanged || isSubTranslationChanged) {
            val stringBuilder = StringBuilder()

            stringBuilder.append(translation.name)

            subTranslation?.let {
                stringBuilder.append("$COMMA ")
                stringBuilder.append(it.name)
            }

            appendThird(stringBuilder)

            val summary = stringBuilder.toString()

            activityViewModel.setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_RECREATE, true))
            preferenceAdapter.updateSummary(Id.TRANSLATION, summary)
        }

        delayOnLifecycle(Duration.Delay.DISMISS) {
            dialogFragment.dismiss()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        super.onCreateView(inflater, container, savedInstanceState)
        initData()
        bind()

        return viewBinding.root
    }

    private fun appendThird(stringBuilder: StringBuilder) {
        val third = DataStore.Translation.getThirdFileName(requireContext())

        if (third.isNotBlank()) {
            stringBuilder.append("$COMMA ")
            stringBuilder.append(Translation.findNameByFileName(third))
        }
    }

    // 저장할 자리와 불러올 파일은 시스템 파일 창에서 고른다(저장소 권한이 필요 없다).
    private val createBackup = registerForActivityResult(ActivityResultContracts.CreateDocument(Backup.MIME_TYPE)) { uri ->
        uri ?: return@registerForActivityResult

        val context = requireContext().applicationContext

        lifecycleScope.launch {
            val isSaved = withContext(Dispatchers.IO) { Backup.save(context, uri) }

            Toast.makeText(context, if (isSaved) R.string.backup_created else R.string.backup_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult

        val context = requireContext().applicationContext

        lifecycleScope.launch {
            val count = withContext(Dispatchers.IO) { Backup.restore(context, uri) }
            val message = count?.let { getString(R.string.backup_restored, it) } ?: getString(R.string.backup_failed)

            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun initData() {
        val stringBuilder = StringBuilder()
        val subFileName = DataStore.Translation.getSubFileName(requireContext())

        stringBuilder.append(Translation.getName(requireContext()))

        if (subFileName.isNotBlank()) {
            stringBuilder.append("$COMMA ")
            stringBuilder.append(Translation.findNameByFileName(subFileName))
        }

        appendThird(stringBuilder)

        val translationSummary = stringBuilder.toString()

        preferenceAdapter.submitList(
            arrayListOf(
                AdapterItem.Preference(
                    drawable = ContextCompat.getDrawable(
                        requireContext(),
                        R.drawable.round_shopping_bag_24
                    ),
                    summary = getString(R.string.premium_summary),
                    onClick = {
                        addFragment(StoreFragment.newInstance(StoreFragment.Source.SETTINGS))
                    },
                    body = getString(R.string.premium)
                ),
                AdapterItem.Space(),
                AdapterItem.Preference(
                    drawable = ContextCompat.getDrawable(
                        requireContext(),
                        R.drawable.ic_round_stay_primary_portrait_24
                    ),
                    summary = getString(R.string.dark_mode),
                    onClick = {
                        addFragment(DisplaySettingsFragment())
                    },
                    body = getString(R.string.display)
                ),
                AdapterItem.Preference(
                    drawable = ContextCompat.getDrawable(
                        requireContext(),
                        R.drawable.ic_round_screen_lock_portrait_24
                    ),
                    summary = "${getString(R.string.lock_setting)}, ${getString(R.string.lock_type)}",
                    onClick = {
                        addFragment(LockScreenSettingsFragment())
                    },
                    body = getString(R.string.lock_screen)
                ),
                AdapterItem.Preference(
                    drawable = ContextCompat.getDrawable(
                        requireContext(),
                        R.drawable.ic_round_text_format_24
                    ),
                    onClick = {
                        addFragment(FontSettingsFragment())
                    },
                    summary = "${getString(R.string.bold)}," +
                            " ${getString(R.string.font_size)}," +
                            " ${getString(R.string.text_alignment)}"
                    ,
                    body = getString(R.string.font)
                ),
                // 성경 듣기 설정(ListenSettingsFragment)은 목소리 품질 문제로 듣기 기능과 함께 잠시 숨겨 둔다.
                AdapterItem.Space(),
                AdapterItem.SwitchPreference(
                    drawable = ContextCompat.getDrawable(
                        requireContext(),
                        R.drawable.round_notifications_24
                    ),
                    isChecked = DataStore.Notice.isDailyVerseOn(requireContext()),
                    onCheckedChange = { isChecked ->
                        DataStore.Notice.putDailyVerseOn(requireContext(), isChecked)
                        DailyVerseNotice.schedule(requireContext())
                    },
                    body = getString(R.string.daily_verse_notice)
                ),
                AdapterItem.Preference(
                    id = Id.DAILY_VERSE_TIME,
                    drawable = ContextCompat.getDrawable(
                        requireContext(),
                        R.drawable.round_schedule_24
                    ),
                    onClick = {
                        HourChoiceDialogFragment().also {
                            it.show(childFragmentManager, it.tag)
                        }
                    },
                    summary = DailyVerseNotice.format(DataStore.Notice.getDailyVerseHour(requireContext())),
                    body = getString(R.string.daily_verse_time)
                ),
                AdapterItem.Space(),
                AdapterItem.Preference(
                    id = Id.TRANSLATION,
                    drawable = ContextCompat.getDrawable(
                        requireContext(),
                        R.drawable.ic_round_translate_24
                    ),
                    onClick = {
                        TranslationSelectionDialogFragment().also {
                            it.show(childFragmentManager, it.tag)
                        }
                    },
                    summary = translationSummary,
                    body = getString(R.string.translations)
                ),
                AdapterItem.Space(),
                AdapterItem.Preference(
                    drawable = ContextCompat.getDrawable(requireContext(), R.drawable.ic_round_save_24),
                    onClick = {
                        if (Billing.isPremium.value) {
                            createBackup.launch(Backup.fileName())
                        } else {
                            addFragment(StoreFragment.newInstance(StoreFragment.Source.BACKUP))
                        }
                    },
                    summary = getString(R.string.backup_create_summary),
                    body = getString(R.string.backup_create)
                ),
                AdapterItem.Preference(
                    drawable = ContextCompat.getDrawable(requireContext(), R.drawable.ic_round_restore_24),
                    // 저장소 앱마다 JSON 형식을 다르게 알려 주어 모든 파일에서 고르게 한다.
                    onClick = { openBackup.launch(arrayOf("*/*")) },
                    summary = getString(R.string.backup_restore_summary),
                    body = getString(R.string.backup_restore)
                ),
                AdapterItem.Space(),
                AdapterItem.Preference(
                    drawable = ContextCompat.getDrawable(
                        requireContext(),
                        R.drawable.ic_round_share_24
                    ),
                    onClick = {
                        shareApplication(requireContext())
                    },
                    body = getString(R.string.share_the_app),
                    summary = BLANK
                ),
                AdapterItem.Preference(
                    drawable = ContextCompat.getDrawable(
                        requireContext(),
                        R.drawable.ic_round_rate_review_24
                    ),
                    onClick = {
                        Review.launchReviewFlow(requireActivity())
                    },
                    body = getString(R.string.write_review),
                    summary = BLANK
                ),
                AdapterItem.Preference(
                    drawable = ContextCompat.getDrawable(
                        requireContext(),
                        R.drawable.ic_round_info_24
                    ),
                    isClickable = false,
                    onClick = {
                    },
                    summary = getVersionName(requireContext()),
                    body = getString(R.string.version)
                )
            )
        )
    }

    private fun bind() {
        viewBinding.recyclerView.apply {
            adapter = preferenceAdapter
            layoutManager = LinearLayoutManagerWrapper(requireContext())
            setHasFixedSize(true)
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
            .add(R.id.fragment_container_view, fragment, fragment.tag)
            .addToBackStack(null)
            .commit()
    }
}