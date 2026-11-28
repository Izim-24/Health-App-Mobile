package com.healthapp.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class HabitCalendarTest {
    private val nov = YearMonth.of(2026, 11)
    private val today = LocalDate.of(2026, 11, 28)
    private fun day(d: Int) = LocalDate.of(2026, 11, d)

    @Test fun oneCellPerDayOfTheMonth() {
        val cells = HabitCalendar.month(nov, emptyList(), today)
        assertEquals(30, cells.size)
        assertEquals(day(1), cells.first().date)
        assertEquals(day(30), cells.last().date)
    }

    @Test fun possibleCountsOnlyHabitsThatExistedThatDay() {
        val walk = HabitHistory(createdOn = day(1), completedOn = setOf(day(10), day(20)))
        val read = HabitHistory(createdOn = day(15), completedOn = setOf(day(20)))
        val cells = HabitCalendar.month(nov, listOf(walk, read), today).associateBy { it.date }
        assertEquals(DayCell(day(10), done = 1, possible = 1, future = false), cells[day(10)])
        assertEquals(DayCell(day(20), done = 2, possible = 2, future = false), cells[day(20)])
        assertEquals(0, cells[day(14)]!!.done)
        assertEquals(1, cells[day(14)]!!.possible)
    }

    @Test fun daysAfterToday_areFuture_withNothingDone() {
        val walk = HabitHistory(createdOn = day(1), completedOn = emptySet())
        val cells = HabitCalendar.month(nov, listOf(walk), today).associateBy { it.date }
        assertTrue(cells[day(29)]!!.future)
        assertFalse(cells[day(28)]!!.future)
    }

    @Test fun completionsOutsideTheMonth_ignored() {
        val walk = HabitHistory(createdOn = LocalDate.of(2026, 10, 1), completedOn = setOf(LocalDate.of(2026, 10, 31), LocalDate.of(2026, 12, 1)))
        assertEquals(0, HabitCalendar.month(nov, listOf(walk), today).sumOf { it.done })
    }

    @Test fun leadingBlanks_mondayFirst() {
        // 1 Nov 2026 is a Sunday: six blank cells before it in a Monday-first grid.
        assertEquals(6, HabitCalendar.leadingBlanks(nov))
        assertEquals(0, HabitCalendar.leadingBlanks(YearMonth.of(2026, 6)))   // 1 Jun 2026 is a Monday
    }
}
