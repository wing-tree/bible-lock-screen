package com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import java.util.Locale

object Translation {
    data class Model(
        val abbreviation: String,
        val fileName: String,
        val isSelected: Boolean,
        val language: String,
        val name: String,
    )

    object Abbreviation {
        const val AMERICAN_KING_JAMES_VERSION = "AKJV"
        const val AMERICAN_STANDARD_VERSION = "ASV"
        const val KING_JAMES_VERSION = "KJV"
        const val KOREAN_REVISED_VERSION = "KRV"
        const val LOUIS_SEGOND = "LSG"
        const val LUTHER_BIBLE = "LUT"
        const val NEW_KOREAN_REVISED_VERSION = "NKRV"
        const val UPDATED_KING_JAMES_VERSION = "UKJV"
        const val JAPANESE_KOUGO = "KOUGO"
        const val CHINESE_UNION_VERSION = "CUV"
        const val REINA_VALERA = "RV1909"
        const val ALMEIDA = "ARC1911"
        const val RUSSIAN_SYNODAL = "RST"
        const val RIVEDUTA = "RIV"
        const val VIETNAMESE_CADMAN = "VI1934"
        const val STATENVERTALING = "SV"
        const val ARABIC_VAN_DYCK = "SVD"
    }

    object FileName {
        const val AMERICAN_KING_JAMES_VERSION = "AmericanKingJamesVersion"
        const val AMERICAN_STANDARD_VERSION = "AmericanStandardVersion"
        const val KING_JAMES_VERSION = "KingJamesVersion"
        const val KOREAN_REVISED_VERSION = "KoreanRevisedVersion"
        const val LOUIS_SEGOND = "LouisSegond"
        const val LUTHER_BIBLE = "LutherBible"
        const val NEW_KOREAN_REVISED_VERSION = "NewKoreanRevisedVersion"
        const val UPDATED_KING_JAMES_VERSION = "UpdatedKingJamesVersion"

        // 저작권이 끝난 판본(tools/bibles/build.py 로 만든다).
        const val JAPANESE_KOUGO = "JapaneseKougo"
        const val CHINESE_UNION_VERSION = "ChineseUnionVersion1919"
        const val REINA_VALERA = "ReinaValera1909"
        const val ALMEIDA = "AlmeidaRevistaCorrigida1911"
        const val RUSSIAN_SYNODAL = "RussianSynodal"
        const val RIVEDUTA = "Riveduta"
        const val VIETNAMESE_CADMAN = "VietnameseCadman"
        const val STATENVERTALING = "Statenvertaling"
        const val ARABIC_VAN_DYCK = "ArabicVanDyck"
    }

    object Language {
        const val ARABIC = "ar"
        const val CHINESE = "zh"
        const val DUTCH = "nl"
        const val ENGLISH = "en"
        const val FILIPINO = "fil"
        const val FINNISH = "fi"
        const val FRENCH = "fr"
        const val GERMAN = "de"
        const val GREEK = "el"
        const val ITALIAN = "it"
        const val JAPANESE = "ja"
        const val KOREAN = "ko"
        const val PORTUGUESE = "pt"
        const val ROMANIAN = "ro"
        const val RUSSIAN = "ru"
        const val SPANISH = "es"
        const val VIETNAMESE = "vi"

        private object DisplayName {
            const val ARABIC = "العربية"
            const val CHINESE = "中文"
            const val DUTCH = "Nederlands"
            const val ENGLISH = "English"
            const val FRENCH = "Français"
            const val GERMAN = "Deutsch"
            const val ITALIAN = "Italiano"
            const val JAPANESE = "日本語"
            const val KOREAN = "한국어"
            const val PORTUGUESE = "Português"
            const val RUSSIAN = "Русский"
            const val SPANISH = "Español"
            const val VIETNAMESE = "Tiếng Việt"
        }

        fun String.toDisplayName(): String {
            return when(this) {
                ARABIC -> DisplayName.ARABIC
                CHINESE -> DisplayName.CHINESE
                DUTCH -> DisplayName.DUTCH
                ENGLISH -> DisplayName.ENGLISH
                FRENCH -> DisplayName.FRENCH
                GERMAN -> DisplayName.GERMAN
                ITALIAN -> DisplayName.ITALIAN
                JAPANESE -> DisplayName.JAPANESE
                KOREAN -> DisplayName.KOREAN
                PORTUGUESE -> DisplayName.PORTUGUESE
                RUSSIAN -> DisplayName.RUSSIAN
                SPANISH -> DisplayName.SPANISH
                VIETNAMESE -> DisplayName.VIETNAMESE
                else -> DisplayName.ENGLISH
            }
        }
    }

    object Name {
        const val AMERICAN_KING_JAMES_VERSION = "American King James Version"
        const val AMERICAN_STANDARD_VERSION = "American Standard Version"
        const val KING_JAMES_VERSION = "King James Version"
        const val KOREAN_REVISED_VERSION = "개역한글"
        const val LOUIS_SEGOND = "Louis Segond"
        const val LUTHER_BIBLE = "Lutherbibel"
        const val NEW_KOREAN_REVISED_VERSION = "개역개정"
        const val UPDATED_KING_JAMES_VERSION = "Updated King James Version"
        const val JAPANESE_KOUGO = "口語訳"
        const val CHINESE_UNION_VERSION = "和合本（1919）"
        const val REINA_VALERA = "Reina-Valera 1909"
        const val ALMEIDA = "Almeida Revista e Corrigida (1911)"
        const val RUSSIAN_SYNODAL = "Синодальный перевод"
        const val RIVEDUTA = "Riveduta (Luzzi)"
        const val VIETNAMESE_CADMAN = "Kinh Thánh (1934)"
        const val STATENVERTALING = "Statenvertaling"
        const val ARABIC_VAN_DYCK = "الكتاب المقدس (فاندايك)"
    }

    fun getName(context: Context): String {
        return when (DataStore.Translation.getFileName(context)) {
            FileName.AMERICAN_KING_JAMES_VERSION -> Name.AMERICAN_KING_JAMES_VERSION
            FileName.AMERICAN_STANDARD_VERSION -> Name.AMERICAN_STANDARD_VERSION
            FileName.KING_JAMES_VERSION -> Name.KING_JAMES_VERSION
            FileName.KOREAN_REVISED_VERSION -> Name.KOREAN_REVISED_VERSION
            FileName.LOUIS_SEGOND -> Name.LOUIS_SEGOND
            FileName.LUTHER_BIBLE -> Name.LUTHER_BIBLE
            FileName.UPDATED_KING_JAMES_VERSION -> Name.UPDATED_KING_JAMES_VERSION
            FileName.NEW_KOREAN_REVISED_VERSION -> Name.NEW_KOREAN_REVISED_VERSION
            FileName.JAPANESE_KOUGO -> Name.JAPANESE_KOUGO
            FileName.CHINESE_UNION_VERSION -> Name.CHINESE_UNION_VERSION
            FileName.REINA_VALERA -> Name.REINA_VALERA
            FileName.ALMEIDA -> Name.ALMEIDA
            FileName.RUSSIAN_SYNODAL -> Name.RUSSIAN_SYNODAL
            FileName.RIVEDUTA -> Name.RIVEDUTA
            FileName.VIETNAMESE_CADMAN -> Name.VIETNAMESE_CADMAN
            FileName.STATENVERTALING -> Name.STATENVERTALING
            FileName.ARABIC_VAN_DYCK -> Name.ARABIC_VAN_DYCK
            else -> getDisplayNameInLanguage(context)
        }
    }

    fun getFileNameInLanguage(context: Context): String {
        val language = context.resources.configuration.locales.get(0).language

        return when (language) {
            Language.ENGLISH -> FileName.KING_JAMES_VERSION
            Language.FRENCH -> FileName.LOUIS_SEGOND
            Language.GERMAN -> FileName.LUTHER_BIBLE
            Language.KOREAN -> FileName.KOREAN_REVISED_VERSION
            Language.JAPANESE -> FileName.JAPANESE_KOUGO
            Language.CHINESE -> FileName.CHINESE_UNION_VERSION
            Language.SPANISH -> FileName.REINA_VALERA
            Language.PORTUGUESE -> FileName.ALMEIDA
            Language.RUSSIAN -> FileName.RUSSIAN_SYNODAL
            Language.ITALIAN -> FileName.RIVEDUTA
            Language.VIETNAMESE -> FileName.VIETNAMESE_CADMAN
            Language.DUTCH -> FileName.STATENVERTALING
            Language.ARABIC -> FileName.ARABIC_VAN_DYCK
            else -> FileName.KING_JAMES_VERSION
        }
    }

    private fun getAbbreviation(fileName: String): String {
        return when (fileName) {
            FileName.AMERICAN_KING_JAMES_VERSION -> Abbreviation.AMERICAN_KING_JAMES_VERSION
            FileName.AMERICAN_STANDARD_VERSION -> Abbreviation.AMERICAN_STANDARD_VERSION
            FileName.KING_JAMES_VERSION -> Abbreviation.KING_JAMES_VERSION
            FileName.KOREAN_REVISED_VERSION -> Abbreviation.KOREAN_REVISED_VERSION
            FileName.LOUIS_SEGOND -> Abbreviation.LOUIS_SEGOND
            FileName.LUTHER_BIBLE -> Abbreviation.LUTHER_BIBLE
            FileName.UPDATED_KING_JAMES_VERSION -> Abbreviation.UPDATED_KING_JAMES_VERSION
            FileName.NEW_KOREAN_REVISED_VERSION -> Abbreviation.NEW_KOREAN_REVISED_VERSION
            FileName.JAPANESE_KOUGO -> Abbreviation.JAPANESE_KOUGO
            FileName.CHINESE_UNION_VERSION -> Abbreviation.CHINESE_UNION_VERSION
            FileName.REINA_VALERA -> Abbreviation.REINA_VALERA
            FileName.ALMEIDA -> Abbreviation.ALMEIDA
            FileName.RUSSIAN_SYNODAL -> Abbreviation.RUSSIAN_SYNODAL
            FileName.RIVEDUTA -> Abbreviation.RIVEDUTA
            FileName.VIETNAMESE_CADMAN -> Abbreviation.VIETNAMESE_CADMAN
            FileName.STATENVERTALING -> Abbreviation.STATENVERTALING
            FileName.ARABIC_VAN_DYCK -> Abbreviation.ARABIC_VAN_DYCK
            else -> fileName // 모르는 파일 이름이어도 죽지 않고 이름 그대로 보인다.
        }
    }

    fun findNameByFileName(fileName: String): String {
        return when (fileName) {
            FileName.AMERICAN_KING_JAMES_VERSION -> Name.AMERICAN_KING_JAMES_VERSION
            FileName.AMERICAN_STANDARD_VERSION -> Name.AMERICAN_STANDARD_VERSION
            FileName.KING_JAMES_VERSION -> Name.KING_JAMES_VERSION
            FileName.KOREAN_REVISED_VERSION -> Name.KOREAN_REVISED_VERSION
            FileName.LOUIS_SEGOND -> Name.LOUIS_SEGOND
            FileName.LUTHER_BIBLE -> Name.LUTHER_BIBLE
            FileName.UPDATED_KING_JAMES_VERSION -> Name.UPDATED_KING_JAMES_VERSION
            FileName.NEW_KOREAN_REVISED_VERSION -> Name.NEW_KOREAN_REVISED_VERSION
            FileName.JAPANESE_KOUGO -> Name.JAPANESE_KOUGO
            FileName.CHINESE_UNION_VERSION -> Name.CHINESE_UNION_VERSION
            FileName.REINA_VALERA -> Name.REINA_VALERA
            FileName.ALMEIDA -> Name.ALMEIDA
            FileName.RUSSIAN_SYNODAL -> Name.RUSSIAN_SYNODAL
            FileName.RIVEDUTA -> Name.RIVEDUTA
            FileName.VIETNAMESE_CADMAN -> Name.VIETNAMESE_CADMAN
            FileName.STATENVERTALING -> Name.STATENVERTALING
            FileName.ARABIC_VAN_DYCK -> Name.ARABIC_VAN_DYCK
            else -> fileName
        }
    }

    private fun getDisplayNameInLanguage(context: Context): String {
        val language = context.resources.configuration.locales.get(0).language

        return when (language) {
            Language.ENGLISH -> Name.KING_JAMES_VERSION
            Language.FRENCH -> Name.LOUIS_SEGOND
            Language.GERMAN -> Name.LUTHER_BIBLE
            Language.KOREAN -> Name.KOREAN_REVISED_VERSION
            Language.JAPANESE -> Name.JAPANESE_KOUGO
            Language.CHINESE -> Name.CHINESE_UNION_VERSION
            Language.SPANISH -> Name.REINA_VALERA
            Language.PORTUGUESE -> Name.ALMEIDA
            Language.RUSSIAN -> Name.RUSSIAN_SYNODAL
            Language.ITALIAN -> Name.RIVEDUTA
            Language.VIETNAMESE -> Name.VIETNAMESE_CADMAN
            Language.DUTCH -> Name.STATENVERTALING
            Language.ARABIC -> Name.ARABIC_VAN_DYCK
            else -> Name.KING_JAMES_VERSION
        }
    }

    fun getLanguage(fileName: String): String {
        return when (fileName) {
            FileName.AMERICAN_KING_JAMES_VERSION -> Language.ENGLISH
            FileName.AMERICAN_STANDARD_VERSION -> Language.ENGLISH
            FileName.KING_JAMES_VERSION -> Language.ENGLISH
            FileName.KOREAN_REVISED_VERSION -> Language.KOREAN
            FileName.LOUIS_SEGOND -> Language.FRENCH
            FileName.LUTHER_BIBLE -> Language.GERMAN
            FileName.UPDATED_KING_JAMES_VERSION -> Language.ENGLISH
            FileName.NEW_KOREAN_REVISED_VERSION -> Language.KOREAN
            FileName.JAPANESE_KOUGO -> Language.JAPANESE
            FileName.CHINESE_UNION_VERSION -> Language.CHINESE
            FileName.REINA_VALERA -> Language.SPANISH
            FileName.ALMEIDA -> Language.PORTUGUESE
            FileName.RUSSIAN_SYNODAL -> Language.RUSSIAN
            FileName.RIVEDUTA -> Language.ITALIAN
            FileName.VIETNAMESE_CADMAN -> Language.VIETNAMESE
            FileName.STATENVERTALING -> Language.DUTCH
            FileName.ARABIC_VAN_DYCK -> Language.ARABIC
            else -> Language.ENGLISH
        }
    }

    // 앱 글꼴(나눔명조)이 다 그리는 언어(스페인어·포르투갈어 글자는 tools/fonts/fill_latin.py 로 채웠다).
    // 나머지(베트남어·러시아어·일본어·중국어·아랍어)는 글자마다 글꼴이 섞이지 않게 시스템 세리프로 그린다.
    fun usesBundledFont(fileName: String) = getLanguage(fileName) in setOf(
        Language.KOREAN, Language.ENGLISH, Language.GERMAN, Language.FRENCH,
        Language.SPANISH, Language.PORTUGUESE, Language.ITALIAN, Language.DUTCH
    )

    // 한자는 언어마다 글자꼴이 달라(한·중·일) 그 번역본 언어로 그리게 한다. 그 밖은 null(기기 언어 그대로).
    fun textLocale(fileName: String): Locale? = when (getLanguage(fileName)) {
        Language.JAPANESE -> Locale.JAPANESE
        Language.CHINESE -> Locale.TRADITIONAL_CHINESE
        else -> null
    }

    // 본문 글꼴. null 이면 레이아웃의 앱 글꼴 그대로 쓴다.
    fun bodyTypeface(fileName: String): Typeface? =
        if (fileName.isBlank() || usesBundledFont(fileName)) null else Typeface.SERIF

    fun createFromFileName(fileName: String, isSelected: Boolean): Model {
        return Model(
            abbreviation = getAbbreviation(fileName),
            fileName = fileName,
            isSelected = isSelected,
            language = getLanguage(fileName),
            name = findNameByFileName(fileName)
        )
    }
}