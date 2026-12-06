package com.duke.orca.android.kotlin.biblelockscreen.bible.views

// 책 선택 창 검색. 안드로이드에 기대지 않는 순수 함수라 단위 테스트로 확인한다(BookSearchTest).
//
// 책 이름(지금 번역본의 언어)에서 이렇게 찾는다. 공백·점·대소문자는 따지지 않는다.
// - 그대로: "1 cor" → 1 Corinthians, "요한" → 요한복음
// - 한글 자모: 글자를 자모로 풀어 견주므로 치는 중인 글자도 맞는다("로ㅁ"·"롬" → 로마서)
// - 초성: 자음만 치면 글자마다 첫소리로 견준다("ㄹㅁㅅ" → 로마서)
// - 한영 오타: 한글 이름을 영문 자판으로 친 경우("fhaktj" → 로마서)
// - 한국어 약어: 같을 때만("롬" → 로마서, "고전" → 고린도전서)
// - 영어 이름: 다른 언어 번역본에서도 영어로 찾는다("rom" → 로마서)
// 약어가 같은 책 → 이름이 검색어로 시작하는 책 → 그 밖에 맞는 책 순서이고, 같으면 정경 순서다.
object BookSearch {
    // index: 0 부터 센 책 자리. highlight: 화면 이름에서 강조할 글자 범위(이름 밖에서 맞았으면 null).
    data class Match(val index: Int, val highlight: IntRange?)

    fun search(names: List<String>, query: String): List<Match> {
        val normalized = normalize(query)

        if (normalized.isEmpty()) return names.indices.map { Match(it, null) }

        // 영문 자판으로 친 한글(대문자는 쌍자음·ㅒ·ㅖ). 영문자만 쳤을 때만 바꿔 본다.
        val typedJamo = query.filterNot { it.isWhitespace() }
            .takeIf { it.isNotEmpty() && it.all { char -> char in DUBEOLSIK } }
            ?.map { DUBEOLSIK.getValue(it) }
            ?.joinToString("")
            ?.let { jamo(it).joinToString("") }

        return names.mapIndexedNotNull { index, name ->
            rank(index, name, normalized, typedJamo)?.let { (rank, highlight) -> Triple(rank, index, highlight) }
        }
            .sortedWith(compareBy({ it.first }, { it.second }))
            .map { Match(it.second, it.third) }
    }

    fun normalize(text: String) = text.lowercase().filterNot { it.isWhitespace() || it == '.' }

    // 맞으면 (순위, 강조 범위). 순위가 작을수록 앞에 둔다.
    private fun rank(index: Int, name: String, query: String, typedJamo: String?): Pair<Int, IntRange?>? {
        if (KOREAN_ABBREVIATIONS.getOrNull(index) == query) return 0 to null

        val text = Text(name)

        // 이름 그대로.
        text.plain.indexOf(query).takeIf { it >= 0 }?.let { start ->
            return order(start) to text.range(start, start + query.length)
        }

        // 한글 자모·초성·한영 오타.
        if (text.hasHangul) {
            // 자음만 쳤으면 첫소리로만 본다(자모로 보면 받침까지 걸려 너무 많이 나온다).
            listOfNotNull(jamo(query).joinToString(""), typedJamo).forEach { jamoQuery ->
                val found = if (jamoQuery.all { it in CONSONANTS }) text.findInitials(jamoQuery) else text.findJamo(jamoQuery)

                found?.let { (start, range) -> return order(start) to range }
            }
        }

        // 영어 이름(화면 이름이 아니므로 강조하지 않는다).
        ENGLISH.getOrNull(index)?.let { normalize(it).indexOf(query) }?.takeIf { it >= 0 }?.let { start ->
            return order(start) to null
        }

        return null
    }

    // 이름 첫머리에서 맞으면 앞에 둔다.
    private fun order(start: Int) = if (start == 0) 1 else 2

    // 공백·점을 뺀 이름과, 그 글자마다 원래 이름에서의 자리.
    private class Text(name: String) {
        private val kept = name.indices.filterNot { name[it].isWhitespace() || name[it] == '.' }

        val plain = kept.map { name[it].lowercaseChar() }.joinToString("")
        val hasHangul = plain.any { it in SYLLABLES }

        // 자모로 푼 이름과, 자모마다 plain 에서의 자리.
        private val jamoText: String
        private val jamoOwner = mutableListOf<Int>()

        // 글자마다 첫소리(한글이 아니면 그 글자).
        private val initials = plain.map { initial(it) }.joinToString("")

        init {
            val builder = StringBuilder()

            plain.forEachIndexed { at, char ->
                jamo(char.toString()).forEach {
                    builder.append(it)
                    jamoOwner += at
                }
            }

            jamoText = builder.toString()
        }

        // plain 의 [start, end) 를 원래 이름의 범위로.
        fun range(start: Int, end: Int) = kept[start]..kept[end - 1]

        fun findJamo(query: String): Pair<Int, IntRange>? {
            if (query.isEmpty()) return null

            val start = jamoText.indexOf(query).takeIf { it >= 0 } ?: return null
            val first = jamoOwner[start]
            val last = jamoOwner[start + query.length - 1]

            return first to range(first, last + 1)
        }

        // 검색어가 모두 홑자음일 때만 첫소리로 견준다.
        fun findInitials(query: String): Pair<Int, IntRange>? {
            if (query.isEmpty() || query.any { it !in CONSONANTS }) return null

            val start = initials.indexOf(query).takeIf { it >= 0 } ?: return null

            return start to range(start, start + query.length)
        }
    }

    // 한글 음절·호환 자모를 홑자모로 푼다(겹받침·겹모음도 나눈다. 자판으로 칠 때처럼).
    private fun jamo(text: String): List<Char> = text.flatMap { char ->
        when (char) {
            in SYLLABLES -> {
                val code = char - SYLLABLES.first

                (LEADS[code / 588] + VOWELS[code % 588 / 28] + TAILS[code % 28]).toList()
            }

            in COMPOUNDS -> COMPOUNDS.getValue(char).toList()
            else -> listOf(char)
        }
    }

    private fun initial(char: Char): Char = if (char in SYLLABLES) LEADS[(char - SYLLABLES.first) / 588] else char

    private val SYLLABLES = '가'..'힣'

    private const val LEADS = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
    private val VOWELS = listOf(
        "ㅏ", "ㅐ", "ㅑ", "ㅒ", "ㅓ", "ㅔ", "ㅕ", "ㅖ", "ㅗ", "ㅗㅏ", "ㅗㅐ", "ㅗㅣ", "ㅛ", "ㅜ", "ㅜㅓ", "ㅜㅔ", "ㅜㅣ", "ㅠ", "ㅡ", "ㅡㅣ", "ㅣ"
    )
    private val TAILS = listOf(
        "", "ㄱ", "ㄲ", "ㄱㅅ", "ㄴ", "ㄴㅈ", "ㄴㅎ", "ㄷ", "ㄹ", "ㄹㄱ", "ㄹㅁ", "ㄹㅂ", "ㄹㅅ", "ㄹㅌ", "ㄹㅍ", "ㄹㅎ",
        "ㅁ", "ㅂ", "ㅂㅅ", "ㅅ", "ㅆ", "ㅇ", "ㅈ", "ㅊ", "ㅋ", "ㅌ", "ㅍ", "ㅎ"
    )

    // 겹자모(호환 자모)를 홑자모로.
    private val COMPOUNDS = mapOf(
        'ㄳ' to "ㄱㅅ", 'ㄵ' to "ㄴㅈ", 'ㄶ' to "ㄴㅎ", 'ㄺ' to "ㄹㄱ", 'ㄻ' to "ㄹㅁ", 'ㄼ' to "ㄹㅂ", 'ㄽ' to "ㄹㅅ",
        'ㄾ' to "ㄹㅌ", 'ㄿ' to "ㄹㅍ", 'ㅀ' to "ㄹㅎ", 'ㅄ' to "ㅂㅅ",
        'ㅘ' to "ㅗㅏ", 'ㅙ' to "ㅗㅐ", 'ㅚ' to "ㅗㅣ", 'ㅝ' to "ㅜㅓ", 'ㅞ' to "ㅜㅔ", 'ㅟ' to "ㅜㅣ", 'ㅢ' to "ㅡㅣ"
    )

    private val CONSONANTS = LEADS.toSet()

    // 두벌식 자판. 소문자는 기본, 대문자는 쌍자음·ㅒ·ㅖ(나머지 대문자는 소문자와 같다).
    private val DUBEOLSIK: Map<Char, Char> = run {
        val lower = "qwertyuiopasdfghjklzxcvbnm".zip("ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔㅁㄴㅇㄹㅎㅗㅓㅏㅣㅋㅌㅊㅍㅠㅜㅡ").toMap()
        val upper = lower.mapKeys { it.key.uppercaseChar() } + "QWERTOP".zip("ㅃㅉㄸㄲㅆㅒㅖ").toMap()

        lower + upper
    }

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
}
