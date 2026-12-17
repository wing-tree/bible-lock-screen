package com.duke.orca.android.kotlin.biblelockscreen.store

import android.content.Context
import android.net.Uri
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Mark
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.Database
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.RecordDatabase
import com.google.gson.Gson
import com.google.gson.JsonParser
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate

// 형광펜과 즐겨찾기를 파일 하나로 저장하고 불러온다. 저장할 곳은 시스템 파일 창에서 고르므로(휴대전화·Google Drive) 로그인이 필요 없다.
// 저장은 프리미엄이고, 불러오기는 누구나 할 수 있다(프리미엄이 끝나도 자기 기록을 되찾게).
object Backup {
    const val MIME_TYPE = "application/json"

    private const val VERSION = 1
    private const val MAX_BYTES = 8 * 1024 * 1024

    fun fileName() = "bible-in-you-${LocalDate.now()}.json"

    // 파일 모양. 이름이 파일에 남으므로 바꾸지 않는다(표시마다 [책, 장, 절, 즐겨찾기, 색]).
    fun encode(marks: List<Mark>): String = Gson().toJson(mapOf(
        "app" to "bible-in-you",
        "version" to VERSION,
        "marks" to marks.map { listOf(it.book, it.chapter, it.verse, if (it.favorite) 1 else 0, it.highlightColor) }
    ))

    // 우리 파일이 아니거나 깨졌으면 null. 자리가 말이 안 되는 표시는 버린다.
    fun decode(text: String): List<Mark>? = try {
        val root = JsonParser.parseString(text).asJsonObject

        if (root["app"].asString != "bible-in-you" || root["version"].asInt > VERSION) {
            null
        } else {
            root["marks"].asJsonArray.map { it.asJsonArray }.map {
                Mark(
                    book = it[0].asInt,
                    chapter = it[1].asInt,
                    verse = it[2].asInt,
                    favorite = it[3].asInt != 0,
                    highlightColor = it[4].asInt
                )
            }.filter { it.book in 1..66 && it.chapter in 1..150 && it.verse in 1..176 && it.isEmpty.not() }
        }
    } catch (e: Exception) {
        null
    }

    // IO 스레드에서 부른다. 저장하지 못하면 false.
    fun save(context: Context, uri: Uri): Boolean = try {
        val bytes = encode(RecordDatabase.getInstance(context).markDao().getAll()).toByteArray()

        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
        true
    } catch (e: Exception) {
        Timber.e(e)
        false
    }

    // IO 스레드에서 부른다. 지금 기록에 더하고 불러온 구절 수를 돌려준다. 읽지 못하면 null.
    fun restore(context: Context, uri: Uri): Int? = try {
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readUpTo(MAX_BYTES) }

        decode(String(bytes))?.let { marks ->
            RecordDatabase.getInstance(context).markDao().merge(marks)
            // 열린 번역본에 다시 칠하고, 떠 있는 화면이 새로 읽게 알린다.
            Database.refresh(context)
            Database.getInstance(context).invalidationTracker.refreshVersionsAsync()
            marks.size
        }
    } catch (e: Exception) {
        Timber.e(e)
        null
    }

    private fun InputStream.readUpTo(limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)

        while (true) {
            val count = read(buffer)

            if (count < 0) return output.toByteArray()

            output.write(buffer, 0, count)
            require(output.size() <= limit) { "too large" }
        }
    }
}
