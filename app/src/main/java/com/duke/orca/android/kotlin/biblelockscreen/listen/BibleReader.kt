package com.duke.orca.android.kotlin.biblelockscreen.listen

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// 성경 듣기(기기 TTS). 메인 성경만 구절 하나씩 읽고, 장이 끝나면 다음 장으로 이어 가다 그 책 끝에서 멈춘다.
// 읽는 일은 ReadingService(미디어 재생 포그라운드 서비스)가 하고, 화면은 state 를 보고 따라간다.
object BibleReader {
    // 지금 읽는(또는 멈춘) 자리. 듣지 않을 땐 null.
    data class Reading(
        val book: Int,
        val chapter: Int,
        val verse: Int,
        val isPaused: Boolean = false
    )

    private val _state = MutableStateFlow<Reading?>(null)
    val state: StateFlow<Reading?> = _state.asStateFlow()

    // 듣기 시간을 다 써서 멈춘 자리(이어 들을 곳). 화면이 보고 "광고 보고 더 듣기" 창을 띄운다.
    private val _limit = MutableStateFlow<Reading?>(null)
    val limit: StateFlow<Reading?> = _limit.asStateFlow()

    internal fun update(reading: Reading?) {
        _state.value = reading
    }

    internal fun reachLimit(reading: Reading) {
        _limit.value = reading
    }

    fun clearLimit() {
        _limit.value = null
    }

    // 듣기 시간이 남았으면 읽기 시작하고, 없으면 그 자리를 limit 에 남긴다.
    fun start(context: Context, book: Int, chapter: Int, verse: Int) {
        if (ListenQuota.hasTime(context).not()) {
            reachLimit(Reading(book, chapter, verse))
            return
        }

        clearLimit()

        val intent = Intent(context, ReadingService::class.java)
            .setAction(ReadingService.Action.START)
            .putExtra(ReadingService.Extra.BOOK, book)
            .putExtra(ReadingService.Extra.CHAPTER, chapter)
            .putExtra(ReadingService.Extra.VERSE, verse)

        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        if (_state.value == null) return

        context.startService(Intent(context, ReadingService::class.java).setAction(ReadingService.Action.STOP))
    }
}
