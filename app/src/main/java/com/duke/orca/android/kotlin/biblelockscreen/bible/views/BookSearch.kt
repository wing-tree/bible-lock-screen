package com.duke.orca.android.kotlin.biblelockscreen.bible.views

// 책 선택 창 검색. 번역본의 책 이름, 영어 이름, 한국어 약어(롬·고전 등) 중 하나에 맞으면 보인다.
// 공백·점·대소문자는 따지지 않는다("1 cor" → 1 Corinthians, "롬" → 로마서). 책 순서는 66권 정경 순서.
object BookSearch {
    private val ENGLISH = listOf(
        "Genesis", "Exodus", "Leviticus", "Numbers", "Deuteronomy", "Joshua", "Judges", "Ruth",
        "1 Samuel", "2 Samuel", "1 Kings", "2 Kings", "1 Chronicles", "2 Chronicles", "Ezra", "Nehemiah",
        "Esther", "Job", "Psalms", "Proverbs", "Ecclesiastes", "Song of Solomon", "Isaiah", "Jeremiah",
        "Lamentations", "Ezekiel", "Daniel", "Hosea", "Joel", "Amos", "Obadiah", "Jonah",
        "Micah", "Nahum", "Habakkuk", "Zephaniah", "Haggai", "Zechariah", "Malachi",
        "Matthew", "Mark", "Luke", "John", "Acts", "Romans", "1 Corinthians", "2 Corinthians",
        "Galatians", "Ephesians", "Philippians", "Colossians", "1 Thessalonians", "2 Thessalonians",
        "1 Timothy", "2 Timothy", "Titus", "Philemon", "Hebrews", "James", "1 Peter", "2 Peter",
        "1 John", "2 John", "3 John", "Jude", "Revelation"
    )

    private val KOREAN_ABBREVIATIONS = listOf(
        "창", "출", "레", "민", "신", "수", "삿", "룻", "삼상", "삼하", "왕상", "왕하", "대상", "대하", "스", "느",
        "에", "욥", "시", "잠", "전", "아", "사", "렘", "애", "겔", "단", "호", "욜", "암", "옵", "욘",
        "미", "나", "합", "습", "학", "슥", "말",
        "마", "막", "눅", "요", "행", "롬", "고전", "고후", "갈", "엡", "빌", "골", "살전", "살후",
        "딤전", "딤후", "딛", "몬", "히", "약", "벧전", "벧후", "요일", "요이", "요삼", "유", "계"
    )

    fun normalize(text: String) = text.lowercase().filterNot { it.isWhitespace() || it == '.' }

    // index: 0 부터 센 책 자리. query 는 normalize 한 값.
    fun matches(index: Int, name: String, query: String): Boolean {
        if (query.isEmpty()) return true
        if (normalize(name).contains(query)) return true
        if (ENGLISH.getOrNull(index)?.let { normalize(it).contains(query) } == true) return true

        // 약어는 한두 글자라 포함으로 보면 너무 많이 걸린다. 같을 때만 본다.
        return KOREAN_ABBREVIATIONS.getOrNull(index) == query
    }
}
