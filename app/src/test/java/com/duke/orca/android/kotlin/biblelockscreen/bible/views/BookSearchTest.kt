package com.duke.orca.android.kotlin.biblelockscreen.bible.views

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 책 선택 창 검색(BookSearch). 이름은 앱에 든 개역한글·KJV DB 의 bible_book 그대로.
class BookSearchTest {
    private val korean = listOf(
        "창세기", "출애굽기", "레위기", "민수기", "신명기", "여호수아", "사사기", "롯기", "사무엘상", "사무엘하", "열왕기상", "열왕기하",
        "역대상", "역대하", "에스라", "느헤미야", "에스더", "욥기", "시편", "잠언", "전도서", "아가", "이사야", "예레미야", "예레미야애가",
        "에스겔", "다니엘", "호세아", "요엘", "아모스", "오바댜", "요나", "미가", "나훔", "하박국", "스바냐", "학개", "스가랴", "말라기",
        "마태복음", "마가복음", "누가복음", "요한복음", "사도행전", "로마서", "고린도전서", "고린도후서", "갈라디아서", "에베소서", "빌립보서",
        "골로새서", "데살로니가전서", "데살로니가후서", "디모데전서", "디모데후서", "디도서", "빌레몬서", "히브리서", "야고보서", "베드로전서",
        "베드로후서", "요한일서", "요한이서", "요한삼서", "유다서", "요한계시록"
    )

    private val english = listOf(
        "Genesis", "Exodus", "Leviticus", "Numbers", "Deuteronomy", "Joshua", "Judges", "Ruth", "1 Samuel", "2 Samuel", "1 Kings",
        "2 Kings", "1 Chronicles", "2 Chronicles", "Ezra", "Nehemiah", "Esther", "Job", "Psalms", "Proverbs", "Ecclesiastes",
        "Song of Solomon", "Isaiah", "Jeremiah", "Lamentations", "Ezekiel", "Daniel", "Hosea", "Joel", "Amos", "Obadiah", "Jonah",
        "Micah", "Nahum", "Habakkuk", "Zephaniah", "Haggai", "Zechariah", "Malachi", "Matthew", "Mark", "Luke", "John", "Acts",
        "Romans", "1 Corinthians", "2 Corinthians", "Galatians", "Ephesians", "Philippians", "Colossians", "1 Thessalonians",
        "2 Thessalonians", "1 Timothy", "2 Timothy", "Titus", "Philemon", "Hebrews", "James", "1 Peter", "2 Peter", "1 John",
        "2 John", "3 John", "Jude", "Revelation"
    )

    private fun names(query: String, books: List<String> = korean) = BookSearch.search(books, query).map { books[it.index] }

    private fun first(query: String, books: List<String> = korean) = BookSearch.search(books, query).first()

    @Test
    fun emptyQueryKeepsEveryBookInOrder() {
        assertEquals(korean, names(""))
        assertEquals(korean, names("  "))
    }

    @Test
    fun plainNameMatchesAndHighlights() {
        val match = first("로마")

        assertEquals("로마서", korean[match.index])
        assertEquals(0..1, match.highlight)
    }

    @Test
    fun prefixMatchesComeBeforeInnerOnes() {
        // 요한복음·요한일서… 가 이름 가운데에 '요한'이 든 책보다 앞에 온다(여기선 모두 첫머리).
        assertEquals(listOf("요한복음", "요한일서", "요한이서", "요한삼서", "요한계시록"), names("요한"))
        // '서' 는 이름 가운데·끝에만 있다. 정경 순서를 지킨다.
        assertEquals("전도서", names("서").first())
    }

    @Test
    fun typingSyllableInProgressStillMatches() {
        // '롬' 은 약어로, '로ㅁ' 은 치는 중인 글자로 로마서를 찾는다.
        assertEquals("로마서", korean[first("롬").index])
        assertEquals("로마서", korean[first("로ㅁ").index])
        assertEquals(0..1, first("로ㅁ").highlight)
        // 받침을 치는 중: '요하' → 요한…
        assertEquals("요한복음", korean[first("요하").index])
    }

    @Test
    fun initialsMatchFirstSounds() {
        assertEquals("로마서", korean[first("ㄹㅁㅅ").index])
        assertEquals(0..2, first("ㄹㅁㅅ").highlight)
        // 첫머리가 ㅇㅎ 인 책은 정경 순서로(여호수아도 ㅇㅎ 로 시작한다).
        assertEquals(listOf("여호수아", "요한복음", "요한일서", "요한이서", "요한삼서", "요한계시록"), names("ㅇㅎ").take(6))
        // 자음만 치면 받침으로는 걸리지 않는다('ㅁ' → 첫소리가 ㅁ 인 책만).
        assertTrue("로마서" in names("ㅁ"))
        assertTrue("마태복음" in names("ㅁ"))
        assertTrue("시편" !in names("ㅁ"))
    }

    @Test
    fun englishKeyboardTypingFindsKoreanNames() {
        // fhaktj = 로마서, dygks = 요한, fa = ㄹㅁ
        assertEquals("로마서", korean[first("fhaktj").index])
        assertEquals("요한복음", korean[first("dygks").index])
        assertEquals("로마서", korean[first("fa").index])
    }

    @Test
    fun koreanAbbreviationsComeFirst() {
        assertEquals("고린도전서", korean[first("고전").index])
        assertEquals("요한복음", korean[first("요").index])
        assertEquals("요한일서", korean[first("요일").index])
        // 약어로 맞으면 이름 안에서 강조할 곳이 없다.
        assertEquals(null, first("고전").highlight)
    }

    @Test
    fun englishNamesWorkOnKoreanTranslation() {
        assertEquals("로마서", korean[first("rom").index])
        assertEquals("고린도전서", korean[first("1 cor").index])
    }

    @Test
    fun englishTranslationIgnoresCaseSpacesAndDots() {
        assertEquals("1 Corinthians", english[first("1cor", english).index])
        assertEquals("1 Corinthians", english[first("1 COR.", english).index])
        assertEquals(0..4, first("1 cor", english).highlight)
        assertEquals("Song of Solomon", english[first("songof", english).index])
    }

    @Test
    fun nothingMatches() {
        assertTrue(BookSearch.search(korean, "zzzq").isEmpty())
        assertTrue(BookSearch.search(english, "ㄹㅁ").isEmpty())
    }
}
