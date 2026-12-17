package com.duke.orca.android.kotlin.biblelockscreen.datastore

import androidx.datastore.preferences.core.*
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Application

object PreferencesKeys {
    private const val PACKAGE_NAME = "${Application.PACKAGE_NAME}.datastore"
    private const val OBJECT_NAME = "PreferencesKeys"

    val isFirstTime = booleanPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.isFirstTime")

    object Chapter {
        private const val OBJECT_NAME = "Chapter"
        val currentChapter = intPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.currentChapter")
    }

    object Verse {
        private const val OBJECT_NAME = "Verse"
        val currentVerse = intPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.currentVerse")
        val verseDay = longPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.verseDay")
    }

    object Font {
        private const val OBJECT_NAME = "Font"
        val size = floatPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.size")
        val bold = booleanPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.bold")
        val textAlignment = intPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.textAlignment")

        object Bible {
            private const val OBJECT_NAME = "Bible"
            val size = floatPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.size")
            val textAlignment = intPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.textAlignment")
            val lineSpacing = floatPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.lineSpacing")
        }
    }

    object Display {
        private const val OBJECT_NAME = "Display"
        val isDarkMode = booleanPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.isDarkMode") // 옛 켜기·끄기 값. nightMode 가 없을 때만 읽는다.
        val nightMode = intPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.nightMode")
    }

    object Listen {
        private const val OBJECT_NAME = "Listen"
        val day = longPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.day")
        val usedMs = longPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.usedMs")
        val bonusMs = longPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.bonusMs")
        val speechRate = floatPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.speechRate")

        // 언어마다 고른 목소리 이름. 비어 있으면 자동.
        fun voice(language: String) = stringPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.voice.$language")
    }

    object Ad {
        private const val OBJECT_NAME = "Ad"
        val opens = intPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.opens")
        val isAdFree = booleanPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.isAdFree")
    }

    object Notice {
        private const val OBJECT_NAME = "Notice"
        val isDailyVerseOn = booleanPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.isDailyVerseOn")
        val dailyVerseHour = intPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.dailyVerseHour")
    }

    object Widget {
        private const val OBJECT_NAME = "Widget"
        val offset = intPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.offset")
        val day = longPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.day")
    }

    object Record {
        private const val OBJECT_NAME = "Record"
        val isMerged = booleanPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.isMerged")
        val isBookmarkMoved = booleanPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.isBookmarkMoved")
    }

    object LockScreen {
        private const val OBJECT_NAME = "LockScreen"
        val displayAfterUnlocking = booleanPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.displayAfterUnlocking")
        val showOnLockScreen = booleanPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.showOnLockScreen")
        val unlockWithBackKey = booleanPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.unlockWithBackKey")
        val verseOrder = intPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.verseOrder")
    }

    object Plan {
        private const val OBJECT_NAME = "Plan"
        val id = intPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.id")
        val read = stringSetPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.read")
        val doneOn = longPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.doneOn")
        val doneDay = intPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.doneDay")
    }

    object Translation {
        private const val OBJECT_NAME = "Translation"
        val fileName = stringPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.fileName")
        val subFileName = stringPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.subFileName")
        val thirdFileName = stringPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.thirdFileName")
    }

    object Premium {
        private const val OBJECT_NAME = "Premium"
        val isSupporter = booleanPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.isSupporter")
        val scene = stringPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.scene")
        val shareStyle = stringPreferencesKey("$PACKAGE_NAME.$OBJECT_NAME.shareStyle")
    }
}