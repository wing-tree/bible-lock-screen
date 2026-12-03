package com.duke.orca.android.kotlin.biblelockscreen.listen

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Application
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.BookToChapters
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Translation
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Verse
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.Database
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.Locale

// 기기 TTS 로 메인 성경을 구절 하나씩 읽는 미디어 재생 포그라운드 서비스.
// 화면을 끄거나 다른 앱으로 가도 읽고, 알림에서 일시정지·정지한다. 다른 앱이 소리를 가져가면 멈춘다.
class ReadingService : Service() {
    object Action {
        private const val PREFIX = "${Application.PACKAGE_NAME}.listen.ReadingService"
        const val START = "$PREFIX.START"
        const val PAUSE = "$PREFIX.PAUSE"
        const val RESUME = "$PREFIX.RESUME"
        const val STOP = "$PREFIX.STOP"
    }

    object Extra {
        private const val PREFIX = "${Application.PACKAGE_NAME}.listen.ReadingService"
        const val BOOK = "$PREFIX.BOOK"
        const val CHAPTER = "$PREFIX.CHAPTER"
        const val VERSE = "$PREFIX.VERSE"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loadJob: Job? = null

    private lateinit var audioManager: AudioManager
    private var focusRequest: AudioFocusRequest? = null

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    private var bookName = ""
    private var book = 1
    private var chapter = 1
    private var verses: List<Verse> = emptyList()
    private var index = 0
    private var isPaused = false

    // 듣기 시간을 다 썼다. 읽던 구절을 마치면 멈춘다.
    private var isLimitReached = false
    private var tickJob: Job? = null

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val onFocusChange = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> pause()
        }
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            scope.launch { if (utteranceId == currentUtteranceId()) next() }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            scope.launch { if (utteranceId == currentUtteranceId()) next() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            Action.START -> {
                // startForegroundService 뒤에는 바로 startForeground 를 불러야 한다(5초 제한).
                startForeground()
                start(
                    intent.getIntExtra(Extra.BOOK, 1),
                    intent.getIntExtra(Extra.CHAPTER, 1),
                    intent.getIntExtra(Extra.VERSE, 1)
                )
            }
            Action.PAUSE -> pause()
            Action.RESUME -> resume()
            Action.STOP -> stopSelf()
            else -> stopSelf()
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        tickJob?.cancel()
        BibleReader.update(null)
        abandonFocus()
        tts?.stop()
        tts?.shutdown()
        tts = null
        scope.cancel()
        super.onDestroy()
    }

    private fun start(book: Int, chapter: Int, verse: Int) {
        isPaused = false
        isLimitReached = false
        startTicking()

        // 이미 켜져 있으면 그사이 바뀐 목소리·속도를 다시 건다.
        tts?.takeIf { isTtsReady }?.let { Voices.apply(this, it, Voices.locale(this)) }

        if (tts == null) {
            tts = TextToSpeech(applicationContext) { status ->
                scope.launch { onTtsInit(status) }
            }.apply {
                setAudioAttributes(audioAttributes)
                setOnUtteranceProgressListener(progressListener)
            }
        }

        load(book, chapter, verse)
    }

    private fun onTtsInit(status: Int) {
        val tts = tts ?: return

        if (status != TextToSpeech.SUCCESS) {
            Timber.w("tts init failed: $status")
            Toast.makeText(this, R.string.listen_unavailable, Toast.LENGTH_LONG).show()
            stopSelf()
            return
        }

        // 메인 성경의 언어로 읽는다. 기기에 그 언어 음성이 없으면 설치 화면으로 보낸다.
        val language = Translation.getLanguage(DataStore.Translation.getFileName(this))
        val result = tts.setLanguage(Locale.forLanguageTag(language))

        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            Timber.w("tts language unavailable: $language $result")
            Toast.makeText(this, R.string.listen_install_voice, Toast.LENGTH_LONG).show()

            try {
                startActivity(
                    Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: Exception) {
                Timber.w(e)
            }

            stopSelf()
            return
        }

        // 고른 목소리(없으면 깔린 것 중 가장 좋은 것)와 속도로 읽는다.
        Voices.apply(this, tts, Locale.forLanguageTag(language))

        isTtsReady = true
        speak()
    }

    // 장을 읽어 와 verse 부터 읽는다.
    private fun load(book: Int, chapter: Int, verse: Int) {
        loadJob?.cancel()
        tts?.stop()

        loadJob = scope.launch {
            val (name, verses) = withContext(Dispatchers.IO) {
                val database = Database.getInstance(this@ReadingService)
                val name = database.bibleBookDao().get().name(book)
                val verses = database.verseDao().get(book, chapter).first()

                name to verses
            }

            if (verses.isEmpty()) {
                stopSelf()
                return@launch
            }

            this@ReadingService.book = book
            this@ReadingService.chapter = chapter
            this@ReadingService.bookName = name
            this@ReadingService.verses = verses
            index = verses.indexOfFirst { it.verse >= verse }.coerceAtLeast(0)

            speak()
        }
    }

    private fun speak() {
        val verse = verses.getOrNull(index) ?: return

        publish()

        if (isTtsReady.not() || isPaused) return
        if (requestFocus().not()) {
            pause()
            return
        }

        tts?.speak(verse.word, TextToSpeech.QUEUE_FLUSH, null, currentUtteranceId())
    }

    private fun currentUtteranceId(): String {
        val verse = verses.getOrNull(index)?.verse ?: 0
        return "$book:$chapter:$verse"
    }

    // 읽는 동안 TICK 마다 듣기 시간을 깎는다(일시정지·불러오는 중엔 세지 않는다).
    private fun startTicking() {
        if (tickJob != null) return

        tickJob = scope.launch {
            while (true) {
                delay(TICK)

                if (isPaused || isTtsReady.not() || verses.isEmpty() || isLimitReached) continue

                ListenQuota.consume(this@ReadingService, TICK)

                if (ListenQuota.hasTime(this@ReadingService).not()) isLimitReached = true
            }
        }
    }

    // 다음 구절. 장이 끝나면 다음 장, 책이 끝나면 멈춘다.
    private fun next() {
        if (isPaused) return

        if (isLimitReached) {
            stopForLimit()
            return
        }

        if (index < verses.lastIndex) {
            index++
            speak()
            return
        }

        if (chapter < BookToChapters.findChaptersByBookId(book).size) {
            load(book, chapter.inc(), 1)
        } else {
            stopSelf()
        }
    }

    // 듣기 시간을 다 썼다. 다음에 읽을 자리를 남기고 멈춘다. 앱이 화면에 없을 수도 있으니 알림으로도 알린다.
    private fun stopForLimit() {
        val nextReading = when {
            index < verses.lastIndex -> BibleReader.Reading(book, chapter, verses[index.inc()].verse)
            chapter < BookToChapters.findChaptersByBookId(book).size -> BibleReader.Reading(book, chapter.inc(), 1)
            else -> null
        }

        if (nextReading != null) {
            // 알림을 먼저 올린다. 화면이 limit 을 받아 창을 띄우면서 이 알림을 지운다.
            notifyLimit()
            BibleReader.reachLimit(nextReading)
        }

        stopSelf()
    }

    private fun notifyLimit() {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_holy_bible_100px)
            .setColor(ContextCompat.getColor(this, R.color.notification))
            .setContentTitle(getString(R.string.listen_limit_title))
            .setContentText(getString(R.string.listen_limit_notice))
            .setAutoCancel(true)
            .setShowWhen(false)

        packageManager.getLaunchIntentForPackage(packageName)?.let {
            builder.setContentIntent(PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }

        getSystemService(NotificationManager::class.java).notify(LIMIT_NOTIFICATION_ID, builder.build())
    }

    private fun pause() {
        if (isPaused || verses.isEmpty()) return

        isPaused = true
        tts?.stop()
        abandonFocus()
        publish()
    }

    private fun resume() {
        if (isPaused.not()) return

        isPaused = false
        speak()
    }

    private fun requestFocus(): Boolean {
        val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(audioAttributes)
            .setOnAudioFocusChangeListener(onFocusChange)
            .build()
            .also { focusRequest = it }

        return audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
    }

    // 화면과 알림에 지금 자리를 알린다.
    private fun publish() {
        val verse = verses.getOrNull(index)?.verse ?: return

        BibleReader.update(BibleReader.Reading(book, chapter, verse, isPaused))
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification().build())
    }

    private fun startForeground() {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification().build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
    }

    private fun notification(): NotificationCompat.Builder {
        val notificationManager = getSystemService(NotificationManager::class.java)

        notificationManager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.listen_channel), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )

        val verse = verses.getOrNull(index)?.verse
        val title = if (verse == null) getString(R.string.listen) else getString(R.string.listen_position, bookName, chapter, verse)

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_holy_bible_100px)
            .setColor(ContextCompat.getColor(this, R.color.notification))
            .setContentTitle(title)
            .setContentText(verses.getOrNull(index)?.word)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        // 듣기 시간 한도가 있으면 남은 시간을 함께 보인다.
        if (ListenQuota.isUnlimited.not()) {
            builder.setSubText(getString(R.string.listen_remaining, ListenQuota.remainingMinutes(this)))
        }

        packageManager.getLaunchIntentForPackage(packageName)?.let {
            builder.setContentIntent(PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }

        if (isPaused) {
            builder.addAction(R.drawable.ic_round_play_arrow_24, getString(R.string.listen_resume), action(Action.RESUME))
        } else {
            builder.addAction(R.drawable.ic_round_pause_24, getString(R.string.listen_pause), action(Action.PAUSE))
        }

        builder.addAction(R.drawable.ic_round_stop_24, getString(R.string.listen_stop), action(Action.STOP))

        return builder
    }

    private fun action(action: String): PendingIntent {
        return PendingIntent.getService(
            this,
            action.hashCode(),
            Intent(this, ReadingService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    companion object {
        private const val NOTIFICATION_ID = 21522225
        const val LIMIT_NOTIFICATION_ID = 21522226
        private const val TICK = 5_000L
        private const val CHANNEL_ID = "${Application.PACKAGE_NAME}.listen.ReadingService.CHANNEL_ID"
    }
}
