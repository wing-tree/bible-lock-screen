package com.duke.orca.android.kotlin.biblelockscreen.plan

import com.duke.orca.android.kotlin.biblelockscreen.bible.models.BookToChapters
import kotlin.math.roundToInt

// 읽기 계획. 고른 책들의 장을 정경 순서대로 날마다 고르게 나눈다.
// 진행은 자기 속도다: "오늘의 읽기"는 달력 날짜가 아니라 아직 다 읽지 않은 첫째 날의 분량이다.
// 장은 book * 1000 + chapter 로 센다(Chapter.code). 안드로이드에 기대지 않아 단위 테스트로 확인한다(ReadingPlanTest).
// id 는 저장값이므로 바꾸지 않는다(항목은 추가만).
enum class ReadingPlan(val id: Int, val books: IntRange, val days: Int) {
    BIBLE_YEAR(1, 1..66, 365),
    NEW_TESTAMENT_90(2, 40..66, 90),
    GOSPELS_30(3, 40..43, 30);

    // 정경 순서로 늘어놓은 모든 장.
    val chapters: List<Int> by lazy {
        books.flatMap { book -> BookToChapters.findChaptersByBookId(book).map { Chapter.code(book, it) } }
    }

    // 하루 평균 장 수(반올림).
    val chaptersPerDay: Int
        get() = (chapters.size.toFloat() / days).roundToInt().coerceAtLeast(1)

    // day(0 부터)의 장들. 나머지는 고르게 흩어 앞뒤 날의 분량 차이가 1장을 넘지 않는다.
    fun day(day: Int): List<Int> {
        if (day !in 0 until days) return emptyList()

        val from = day * chapters.size / days
        val until = (day + 1) * chapters.size / days

        return chapters.subList(from, until)
    }

    // 장이 든 날(0 부터). 계획에 없는 장이면 -1.
    fun dayOf(code: Int): Int {
        val index = chapters.indexOf(code)

        if (index < 0) return -1

        return (0 until days).first { (it + 1) * chapters.size / days > index }
    }

    fun isDayDone(day: Int, read: Set<Int>) = day(day).let { it.isNotEmpty() && it.all { code -> code in read } }

    // 아직 다 읽지 않은 첫째 날(0 부터). 모두 읽었으면 days.
    fun currentDay(read: Set<Int>): Int = (0 until days).firstOrNull { day -> day(day).any { it !in read } } ?: days

    // 다 읽은 날 수.
    fun completedDays(read: Set<Int>): Int = (0 until days).count { day -> day(day).all { it in read } }

    // 읽은 장 비율(0~100, 내림). 모두 읽었을 때만 100.
    fun percent(read: Set<Int>): Int = chapters.count { it in read } * 100 / chapters.size

    fun isCompleted(read: Set<Int>) = currentDay(read) >= days

    fun contains(code: Int) = code in chapterSet

    private val chapterSet: Set<Int> by lazy { chapters.toHashSet() }

    companion object {
        fun of(id: Int): ReadingPlan? = entries.firstOrNull { it.id == id }
    }
}

object Chapter {
    fun code(book: Int, chapter: Int) = book * 1000 + chapter
    fun book(code: Int) = code / 1000
    fun chapter(code: Int) = code % 1000

    // 장들을 책마다 이어진 범위로 묶어 "창세기 1–4장, 출애굽기 1장"처럼 적는다.
    // range: 장 범위 글("1–4", "5")을 책 이름과 엮는 함수(언어마다 다르다).
    fun label(codes: List<Int>, name: (Int) -> String, range: (String, String) -> String): String {
        val parts = mutableListOf<String>()
        var index = 0

        while (index < codes.size) {
            val book = book(codes[index])
            val first = chapter(codes[index])
            var last = first

            while (index + 1 < codes.size && book(codes[index + 1]) == book && chapter(codes[index + 1]) == last + 1) {
                index++
                last = chapter(codes[index])
            }

            parts += range(name(book), if (first == last) "$first" else "$first–$last")
            index++
        }

        return parts.joinToString(", ")
    }
}
