package opsjp.roamfund.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BudgetTest {
    private val start = LocalDate.of(2027, 1, 1)
    private val end = LocalDate.of(2027, 1, 10) // 10-day trip
    private val budget = 1_000_000L // 10,000.00

    @Test fun midTrip() {
        val s = summarize(budget, start, end, today = LocalDate.of(2027, 1, 4), spends = listOf(100_000, 200_000))
        assertEquals(300_000L, s.spent)
        assertEquals(700_000L, s.remaining)
        assertEquals(75_000L, s.dailyAverage)        // 3,000 over 4 days (1st–4th)
        assertEquals(100_000L, s.remainingPerDay)    // 7,000 over 7 days (4th–10th)
        assertEquals(100_000L, s.dailyBudget)        // 10,000 over all 10 days
    }

    @Test fun beforeStartCountsPreBookedSpendAndSpreadsOverWholeTrip() {
        val s = summarize(budget, start, end, today = LocalDate.of(2026, 12, 20), spends = listOf(50_000))
        assertEquals(50_000L, s.spent)
        assertNull(s.dailyAverage)
        assertEquals(95_000L, s.remainingPerDay)     // 9,500 over all 10 days
    }

    @Test fun firstDayCountsAsOneDay() {
        val s = summarize(budget, start, end, today = start, spends = listOf(40_000))
        assertEquals(40_000L, s.dailyAverage)
        assertEquals(96_000L, s.remainingPerDay)     // 9,600 over 10 days
    }

    @Test fun lastDayLeavesOneDay() {
        val s = summarize(budget, start, end, today = end, spends = listOf(900_000))
        assertEquals(90_000L, s.dailyAverage)
        assertEquals(100_000L, s.remainingPerDay)
    }

    @Test fun afterEndAveragesOverTripLengthAndHasNoPerDay() {
        val s = summarize(budget, start, end, today = LocalDate.of(2027, 2, 1), spends = listOf(500_000))
        assertEquals(50_000L, s.dailyAverage)
        assertNull(s.remainingPerDay)
    }

    @Test fun overBudgetGoesNegative() {
        val s = summarize(budget, start, end, today = LocalDate.of(2027, 1, 6), spends = listOf(1_100_000))
        assertEquals(-100_000L, s.remaining)
        assertEquals(-20_000L, s.remainingPerDay)    // -1,000 over 5 days
    }

    @Test fun noBudget() {
        val s = summarize(null, start, end, today = LocalDate.of(2027, 1, 2), spends = listOf(1000))
        assertNull(s.remaining)
        assertNull(s.remainingPerDay)
        assertNull(s.dailyBudget)
        assertEquals(500L, s.dailyAverage)
    }

    @Test fun openEndedTrip() {
        val s = summarize(budget, start, null, today = LocalDate.of(2027, 1, 20), spends = listOf(200_000))
        assertEquals(800_000L, s.remaining)
        assertEquals(10_000L, s.dailyAverage)        // 2,000 over 20 days
        assertNull(s.remainingPerDay)
        assertNull(s.dailyBudget)
    }

    @Test fun averagesRoundHalfUp() {
        assertEquals(501L, summarize(null, start, end, start.plusDays(1), listOf(1001)).dailyAverage) // 500.5
        assertEquals(333L, summarize(null, start, end, start.plusDays(2), listOf(1000)).dailyAverage) // 333.3
    }

    @Test fun noExpenses() {
        val s = summarize(budget, start, end, today = start, spends = emptyList())
        assertEquals(0L, s.spent)
        assertEquals(0L, s.dailyAverage)
    }
}
