package com.duke.orca.android.kotlin.biblelockscreen.store

import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Mark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StoreTest {
    @Test
    fun trialPeriodsAreReadAsDays() {
        assertEquals(7, Catalog.daysOf("P7D"))
        assertEquals(7, Catalog.daysOf("P1W"))
        assertEquals(30, Catalog.daysOf("P1M"))
        assertEquals(0, Catalog.daysOf("?"))
    }

    @Test
    fun yearlySavingComesFromRealPrices() {
        val plans = mapOf(Plan.YEARLY to Offer("", 14_900), Plan.MONTHLY to Offer("", 1_900))

        assertEquals(35, Catalog(plans).yearlySaving)
        assertEquals(0, Catalog(plans - Plan.MONTHLY).yearlySaving)
        // 연간이 더 비싸면 싸다고 말하지 않는다.
        assertEquals(0, Catalog(plans + (Plan.YEARLY to Offer("", 30_000))).yearlySaving)
    }

    @Test
    fun backupKeepsFavoritesAndColors() {
        val marks = listOf(Mark(19, 23, 1, favorite = true, highlightColor = -2656), Mark(66, 22, 21, favorite = true))

        assertEquals(marks, Backup.decode(Backup.encode(marks)))
    }

    @Test
    fun backupRejectsOtherFilesAndDropsBadVerses() {
        assertNull(Backup.decode("hello"))
        assertNull(Backup.decode("{}"))
        assertNull(Backup.decode("""{"app":"bible-in-you","version":99,"marks":[]}"""))
        assertEquals(
            listOf(Mark(1, 1, 1, favorite = true)),
            Backup.decode("""{"app":"bible-in-you","version":1,"marks":[[1,1,1,1,0],[99,1,1,1,0],[1,1,2,0,0]]}""")
        )
    }
}
