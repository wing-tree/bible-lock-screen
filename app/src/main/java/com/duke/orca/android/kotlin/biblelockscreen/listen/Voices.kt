package com.duke.orca.android.kotlin.biblelockscreen.listen

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Translation
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import java.util.Locale

// 듣기 목소리와 속도. 사용자가 고른 목소리가 없으면 기기에 깔린 목소리 가운데 품질이 가장 높은 것을 쓴다.
// 인터넷이 필요한 목소리는 사용자가 직접 골랐고 연결돼 있을 때만 쓴다(끊기면 읽다 멈추기 때문이다).
object Voices {
    val RATES = floatArrayOf(0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f)

    // 메인 성경의 언어.
    fun language(context: Context) = Translation.getLanguage(DataStore.Translation.getFileName(context))

    fun locale(context: Context): Locale = Locale.forLanguageTag(language(context))

    // 그 언어로 쓸 수 있는 목소리. 기기에 깔린 것 먼저, 자주 쓰는 나라 먼저, 품질 높은 순.
    fun list(tts: TextToSpeech, locale: Locale): List<Voice> {
        val voices = try {
            tts.voices.orEmpty()
        } catch (e: Exception) {
            emptySet()
        }

        val country = locale.country.ifBlank { tts.defaultVoice?.locale?.country.orEmpty() }

        return voices
            .filter { it.locale.language == locale.language }
            .filter { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
            .sortedWith(
                compareBy<Voice>(
                    { it.isNetworkConnectionRequired },
                    { it.locale.country != country },
                    { it.locale.country },
                    { -it.quality },
                    { it.name }
                )
            )
    }

    // 쓸 목소리. 고른 게 없거나 지금 쓸 수 없으면 자동(깔린 목소리 중 품질이 가장 높은 것).
    fun choose(context: Context, tts: TextToSpeech, locale: Locale): Voice? {
        val voices = list(tts, locale)
        val saved = DataStore.Listen.getVoice(context, locale.language)

        voices.find { it.name == saved }?.let {
            if (it.isNetworkConnectionRequired.not() || isOnline(context)) return it
        }

        return auto(voices)
    }

    fun auto(voices: List<Voice>): Voice? = voices
        .filter { it.isNetworkConnectionRequired.not() }
        .maxByOrNull { it.quality }

    // 고른 목소리와 속도를 TTS 에 건다. setLanguage 뒤에 부른다.
    fun apply(context: Context, tts: TextToSpeech, locale: Locale) {
        choose(context, tts, locale)?.let { tts.voice = it }
        tts.setSpeechRate(DataStore.Listen.getSpeechRate(context))
    }

    // 목록에 보일 이름. 엔진의 이름은 알아보기 어려워 순번으로 부르고, 나라가 섞이면 나라를, 온라인이면 표시를 붙인다.
    fun label(context: Context, voices: List<Voice>, voice: Voice): String {
        val builder = StringBuilder(context.getString(R.string.listen_voice_item, voices.indexOf(voice).inc()))

        if (voices.map { it.locale.country }.distinct().size > 1 && voice.locale.country.isNotBlank()) {
            builder.append(" · ").append(voice.locale.displayCountry)
        }

        if (voice.isNetworkConnectionRequired) {
            builder.append(" · ").append(context.getString(R.string.listen_voice_online))
        }

        return builder.toString()
    }

    fun rateLabel(rate: Float): String = if (rate == rate.toInt().toFloat()) "${rate.toInt()}×" else "$rate×"

    private fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false

        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
