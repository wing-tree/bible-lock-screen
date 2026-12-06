package com.duke.orca.android.kotlin.biblelockscreen.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingPlanTest {
    @Test
    fun chapterCounts() {
        assertEquals(1189, ReadingPlan.BIBLE_YEAR.chapters.size)
        assertEquals(260, ReadingPlan.NEW_TESTAMENT_90.chapters.size)
        assertEquals(89, ReadingPlan.GOSPELS_30.chapters.size)
        assertEquals(3, ReadingPlan.BIBLE_YEAR.chaptersPerDay)
    }

    @Test
    fun daysCoverEveryChapterOnceAndStayEven() {
        ReadingPlan.entries.forEach { plan ->
            val days = (0 until plan.days).map { plan.day(it) }

            assertEquals(plan.chapters, days.flatten())

            val sizes = days.map { it.size }

            assertTrue(plan.name, sizes.max() - sizes.min() <= 1)
            assertTrue(plan.name, sizes.min() >= 1)
        }
    }

    @Test
    fun firstDayOfTheYearPlanStartsWithGenesis() {
        assertEquals(listOf(1001, 1002, 1003), ReadingPlan.BIBLE_YEAR.day(0))
        assertEquals(66022, ReadingPlan.BIBLE_YEAR.day(364).last())
        assertTrue(ReadingPlan.BIBLE_YEAR.day(365).isEmpty())
    }

    @Test
    fun currentDayIsFirstUnfinishedDay() {
        val plan = ReadingPlan.GOSPELS_30
        val read = mutableSetOf<Int>()

        assertEquals(0, plan.currentDay(read))

        read += plan.day(0)
        assertEquals(1, plan.currentDay(read))
        assertEquals(1, plan.completedDays(read))

        // 둘째 날을 건너뛰고 셋째 날을 읽어도 오늘의 읽기는 둘째 날이다.
        read += plan.day(2)
        assertEquals(1, plan.currentDay(read))
        assertEquals(2, plan.completedDays(read))

        read += plan.chapters
        assertEquals(plan.days, plan.currentDay(read))
        assertTrue(plan.isCompleted(read))
        assertEquals(100, plan.percent(read))
    }

    @Test
    fun percentRoundsDown() {
        val plan = ReadingPlan.BIBLE_YEAR
        val almost = plan.chapters.dropLast(1).toSet()

        assertEquals(99, plan.percent(almost))
        assertFalse(plan.isCompleted(almost))
    }

    @Test
    fun labelGroupsRunsByBook() {
        val names = mapOf(1 to "창세기", 2 to "출애굽기")
        val label = Chapter.label(listOf(1049, 1050, 2001, 2003), { names.getValue(it) }) { name, range -> "$name ${range}장" }

        assertEquals("창세기 49–50장, 출애굽기 1장, 출애굽기 3장", label)
    }

    @Test
    fun dayOfMatchesDays() {
        ReadingPlan.entries.forEach { plan ->
            (0 until plan.days).forEach { day ->
                plan.day(day).forEach { assertEquals(plan.name, day, plan.dayOf(it)) }
            }
        }

        assertEquals(-1, ReadingPlan.GOSPELS_30.dayOf(Chapter.code(1, 1)))
    }

    @Test
    fun containsOnlyPlanChapters() {
        assertTrue(ReadingPlan.GOSPELS_30.contains(Chapter.code(43, 21)))
        assertFalse(ReadingPlan.GOSPELS_30.contains(Chapter.code(44, 1)))
        assertEquals(ReadingPlan.NEW_TESTAMENT_90, ReadingPlan.of(2))
    }
}
