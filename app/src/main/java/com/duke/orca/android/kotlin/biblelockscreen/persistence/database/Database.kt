package com.duke.orca.android.kotlin.biblelockscreen.persistence.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Application
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Bible
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Position
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Translation
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Verse
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.persistence.dao.BibleBookDao
import com.duke.orca.android.kotlin.biblelockscreen.persistence.dao.PositionDao
import com.duke.orca.android.kotlin.biblelockscreen.persistence.dao.VerseDao
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.migration.MIGRATION_1_2
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.migration.MIGRATION_2_3
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.migration.MIGRATION_3_4
import com.duke.orca.android.kotlin.biblelockscreen.persistence.typeconverters.TypeConverters
import timber.log.Timber

@androidx.room.Database(
    entities = [Bible::class, Position::class, Verse::class],
    exportSchema = true,
    version = 4
)
@androidx.room.TypeConverters(TypeConverters::class)
abstract class Database: RoomDatabase() {
    abstract fun bibleBookDao(): BibleBookDao
    abstract fun positionDao(): PositionDao
    abstract fun verseDao(): VerseDao

    companion object {
        private const val PACKAGE_NAME = "${Application.PACKAGE_NAME}.persistence.database"
        private const val CLASS_NAME = "Database"
        private const val NAME = "$PACKAGE_NAME.$CLASS_NAME"
        private const val VERSION = "2.0.1"

        @Volatile
        private var INSTANCE: Database? = null

        // 한 번 연 번역본 DB. 닫지 않고 들고 있다가 그 번역본을 다시 고르면 그대로 쓴다.
        // 바꾸기 전 DB 를 닫으면, 그 DB 로 돌던 조회가 닫힌 DB 를 다시 열려다 앱이 죽는다(번역본을 빠르게 바꿀 때).
        // 번역본은 몇 개뿐이고 DB 하나는 읽은 만큼만 캐시하므로 메모리 부담은 작다.
        private val instances = HashMap<String, Database>()

        fun getInstance(context: Context): Database {
            synchronized(this) {
                return INSTANCE ?: open(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }

        // 지금 고른 번역본 DB 로 갈아 끼운다.
        fun refresh(context: Context) {
            synchronized(this) {
                INSTANCE = open(context.applicationContext)
            }
        }

        private fun open(context: Context): Database {
            val fileName = fileName(context)

            instances[fileName]?.let {
                // 다른 번역본을 보는 동안 바꾼 표시(즐겨찾기·형광펜)를 다시 칠한다.
                try {
                    MarkSync(context, fileName).paint(it.openHelper.writableDatabase)
                } catch (e: Exception) {
                    Timber.e(e)
                }

                return it
            }

            return getBuilder(context, fileName).build().also {
                instances[fileName] = it
            }
        }

        private fun fileName(context: Context): String = DataStore.Translation.getFileName(context).ifBlank {
            Translation.getFileNameInLanguage(context).also {
                DataStore.Translation.putFileName(context, it)
            }
        }

        private fun getBuilder(context: Context, fileName: String): Builder<Database> {
            return Room.databaseBuilder(
                context.applicationContext,
                Database::class.java,
                "$NAME.$fileName:$VERSION"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .allowMainThreadQueries()
                .createFromAsset("$fileName.db")
                .addCallback(BookNameFix(fileName))
                .addCallback(MarkSync(context, fileName))
        }
    }
}