package com.duke.orca.android.kotlin.biblelockscreen.settings.views

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.base.LinearLayoutManagerWrapper
import com.duke.orca.android.kotlin.biblelockscreen.base.views.PreferenceFragment
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.listen.ListenQuota
import com.duke.orca.android.kotlin.biblelockscreen.listen.Voices
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.Database
import com.duke.orca.android.kotlin.biblelockscreen.settings.adapters.PreferenceAdapter.AdapterItem
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 성경 듣기 설정: 목소리(메인 성경 언어의 목소리 가운데 고르고 미리 듣기), 읽는 속도, 남은 듣기 시간.
class ListenSettingsFragment : PreferenceFragment() {
    private object Id {
        const val VOICE = 0L
        const val SPEED = 1L
        const val REMAINING = 2L
    }

    override val toolbar by lazy { viewBinding.toolbar }
    override val toolbarTitleResId: Int = R.string.listen_settings

    private var tts: TextToSpeech? = null
    private var voices: List<Voice> = emptyList()
    private var dialog: AlertDialog? = null

    // 미리 듣기 문장. 메인 성경의 창세기 1:1.
    private var sample = ""

    private val language by lazy { Voices.language(requireContext()) }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        super.onCreateView(inflater, container, savedInstanceState)
        bind()
        initTts()

        return viewBinding.root
    }

    override fun onResume() {
        super.onResume()
        preferenceAdapter.updateSummary(Id.REMAINING, remainingSummary())
    }

    override fun onDestroyView() {
        dialog?.dismiss()
        dialog = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroyView()
    }

    private fun bind() {
        viewBinding.recyclerView.apply {
            adapter = preferenceAdapter
            layoutManager = LinearLayoutManagerWrapper(requireContext())
            setHasFixedSize(true)
        }

        preferenceAdapter.submitList(
            listOf(
                AdapterItem.Preference(
                    id = Id.VOICE,
                    drawable = ContextCompat.getDrawable(requireContext(), R.drawable.ic_round_headphones_24),
                    onClick = { showVoiceDialog() },
                    body = getString(R.string.listen_voice),
                    summary = getString(R.string.listen_voice_auto)
                ),
                AdapterItem.Preference(
                    id = Id.SPEED,
                    drawable = ContextCompat.getDrawable(requireContext(), R.drawable.round_schedule_24),
                    onClick = { showSpeedDialog() },
                    body = getString(R.string.listen_speed),
                    summary = Voices.rateLabel(DataStore.Listen.getSpeechRate(requireContext()))
                ),
                AdapterItem.Space(),
                AdapterItem.Preference(
                    id = Id.REMAINING,
                    isClickable = false,
                    drawable = ContextCompat.getDrawable(requireContext(), R.drawable.ic_round_info_24),
                    onClick = {},
                    body = getString(R.string.listen_time),
                    summary = remainingSummary()
                )
            )
        )

        viewLifecycleOwner.lifecycleScope.launch {
            sample = withContext(Dispatchers.IO) {
                try {
                    Database.getInstance(requireContext()).verseDao().get(1, 1).first().firstOrNull()?.word.orEmpty()
                } catch (e: Exception) {
                    ""
                }
            }
        }
    }

    private fun remainingSummary(): String = if (ListenQuota.isUnlimited) {
        getString(R.string.listen_unlimited)
    } else {
        getString(R.string.listen_remaining_today, ListenQuota.remainingMinutes(requireContext()))
    }

    private fun initTts() {
        val context = requireContext().applicationContext

        tts = TextToSpeech(context) { status ->
            lifecycleScope.launch {
                val tts = tts ?: return@launch

                if (status != TextToSpeech.SUCCESS) return@launch

                val locale = Voices.locale(context)

                tts.language = locale
                voices = Voices.list(tts, locale)
                preferenceAdapter.updateSummary(Id.VOICE, voiceSummary())
            }
        }
    }

    private fun voiceSummary(): String {
        val saved = DataStore.Listen.getVoice(requireContext(), language)
        val voice = voices.find { it.name == saved } ?: return getString(R.string.listen_voice_auto)

        return Voices.label(requireContext(), voices, voice)
    }

    // 목록에서 누르면 그 목소리로 미리 읽어 준다. 확인을 누르면 닫는다.
    private fun showVoiceDialog() {
        if (voices.isEmpty()) return

        val saved = DataStore.Listen.getVoice(requireContext(), language)
        val names = listOf(getString(R.string.listen_voice_auto)) + voices.map { Voices.label(requireContext(), voices, it) }
        val checked = voices.indexOfFirst { it.name == saved }.inc()

        dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.listen_voice)
            .setSingleChoiceItems(names.toTypedArray(), checked) { _, which ->
                val voice = voices.getOrNull(which.dec())

                DataStore.Listen.putVoice(requireContext(), language, voice?.name.orEmpty())
                preferenceAdapter.updateSummary(Id.VOICE, voiceSummary())
                preview(voice ?: Voices.auto(voices))
            }
            .setPositiveButton(R.string.ok, null)
            .setOnDismissListener { tts?.stop() }
            .show()
    }

    private fun showSpeedDialog() {
        val rate = DataStore.Listen.getSpeechRate(requireContext())
        val names = Voices.RATES.map { Voices.rateLabel(it) }
        val checked = Voices.RATES.indexOfFirst { it == rate }

        dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.listen_speed)
            .setSingleChoiceItems(names.toTypedArray(), checked) { _, which ->
                DataStore.Listen.putSpeechRate(requireContext(), Voices.RATES[which])
                preferenceAdapter.updateSummary(Id.SPEED, names[which])

                val saved = DataStore.Listen.getVoice(requireContext(), language)
                preview(voices.find { it.name == saved } ?: Voices.auto(voices))
            }
            .setPositiveButton(R.string.ok, null)
            .setOnDismissListener { tts?.stop() }
            .show()
    }

    private fun preview(voice: Voice?) {
        val tts = tts ?: return

        if (sample.isBlank()) return

        voice?.let { tts.voice = it }
        tts.setSpeechRate(DataStore.Listen.getSpeechRate(requireContext()))
        tts.speak(sample, TextToSpeech.QUEUE_FLUSH, null, "preview")
    }
}
