package opsjp.roamfund.money

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsTest {
    private fun d(day: Int) = LocalDate.of(2027, 4, day)

    @Test fun totalsLargestFirst() {
        val t = totalsBy(listOf("Food" to 100L, "Hotel" to 500L, "Food" to 450L, "Taxi" to 50L))
        assertEquals(listOf("Food" to 550L, "Hotel" to 500L, "Taxi" to 50L), t)
    }

    @Test fun nullKeysGroupTogether() {
        assertEquals(listOf(null to 30L, 1L to 5L), totalsBy(listOf<Pair<Long?, Long>>(null to 10L, 1L to 5L, null to 20L)))
    }

    @Test fun dailyFillsGapsUpToToday() {
        val t = dailyTotals(listOf(d(1) to 100L, d(3) to 50L, d(3) to 25L), start = d(1), end = d(10), today = d(4))
        assertEquals(listOf(d(1) to 100L, d(2) to 0L, d(3) to 75L, d(4) to 0L), t)
    }

    @Test fun dailyStopsAtEndDate() {
        val t = dailyTotals(listOf(d(2) to 10L), start = d(1), end = d(3), today = d(20))
        assertEquals(listOf(d(1), d(2), d(3)), t.map { it.first })
    }

    @Test fun dailyIncludesSpendBeforeStart() {
        // Flight booked on the 1st for a trip starting on the 3rd
        val t = dailyTotals(listOf(d(1) to 900L), start = d(3), end = d(4), today = d(2))
        assertEquals(listOf(d(1) to 900L, d(2) to 0L, d(3) to 0L), t)
    }

    @Test fun futureTripWithNoSpendShowsStartDay() {
        assertEquals(listOf(d(10) to 0L), dailyTotals(emptyList(), start = d(10), end = d(12), today = d(1)))
    }

    @Test fun percentagesAreRounded() {
        val categories = listOf(3_170_000L, 290_500L, 69_500L, 8_000L)
        assertEquals(listOf("90%", "8%", "2%", "<1%"), categories.map { percentOf(it, categories.sum()) })
        assertEquals("100%", percentOf(5, 5))
        assertEquals("0%", percentOf(0, 5))
        assertEquals("0%", percentOf(-5, 5)) // refunds outweigh spending
    }
}
