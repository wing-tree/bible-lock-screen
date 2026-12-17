package com.duke.orca.android.kotlin.biblelockscreen.persistence.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Application
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Bible
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Position
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Verse
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.persistence.dao.BibleBookDao
import com.duke.orca.android.kotlin.biblelockscreen.persistence.dao.PositionDao
import com.duke.orca.android.kotlin.biblelockscreen.persistence.dao.VerseDao
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.migration.MIGRATION_1_2
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.migration.MIGRATION_2_3
import com.duke.orca.android.kotlin.biblelockscreen.persistence.database.migration.MIGRATION_3_4
import com.duke.orca.android.kotlin.biblelockscreen.persistence.typeconverters.TypeConverters

@androidx.room.Database(
    entities = [Bible::class, Position::class, Verse::class],
    exportSchema = true,
    version = 4
)
@androidx.room.TypeConverters(TypeConverters::class)
abstract class SubDatabase: RoomDatabase() {
    abstract fun bibleBookDao(): BibleBookDao
    abstract fun positionDao(): PositionDao
    abstract fun verseDao(): VerseDao

    companion object {
        private const val PACKAGE_NAME = "${Application.PACKAGE_NAME}.persistence.database"
        private const val CLASS_NAME = "SubDatabase"
        private const val NAME = "$PACKAGE_NAME.$CLASS_NAME"
        private const val VERSION = "2.0.1"

        @Volatile
        private var INSTANCE: SubDatabase? = null

        // 한 번 연 대역 DB 는 닫지 않고 다시 쓴다(Database 와 같은 이유).
        private val instances = HashMap<String, SubDatabase>()

        fun getInstance(context: Context): SubDatabase? {
            synchronized(this) {
                return INSTANCE ?: open(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }

        // 지금 고른 대역 DB 로 갈아 끼운다(대역을 끄면 null).
        fun refresh(context: Context) {
            synchronized(this) {
                INSTANCE = open(context.applicationContext)
            }
        }

        // 셋째 번역본(프리미엄). 고르지 않았으면 null.
        fun getThird(context: Context): SubDatabase? = synchronized(this) {
            open(context.applicationContext, DataStore.Translation.getThirdFileName(context))
        }

        private fun open(
            context: Context,
            subFileName: String = DataStore.Translation.getSubFileName(context)
        ): SubDatabase? {
            if (subFileName.isBlank()) return null

            return instances.getOrPut(subFileName) {
                Room.databaseBuilder(
                    context.applicationContext,
                    SubDatabase::class.java,
                    "$NAME.$subFileName:$VERSION"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .allowMainThreadQueries()
                    .createFromAsset("$subFileName.db")
                    .addCallback(BookNameFix(subFileName))
                    .build()
            }
        }
    }
}