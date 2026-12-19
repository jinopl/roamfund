package opsjp.roamfund.ui.trips

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class TripStatusTest {
    private val start = LocalDate.of(2026, 12, 12)
    private val end = LocalDate.of(2026, 12, 21)

    @Test fun beforeStart() {
        assertEquals("Starts in 3 days", tripStatus(start, end, LocalDate.of(2026, 12, 9)))
        assertEquals("Starts tomorrow", tripStatus(start, end, LocalDate.of(2026, 12, 11)))
    }

    @Test fun during() {
        assertEquals("Day 1 of 10", tripStatus(start, end, start))
        assertEquals("Day 8 of 10", tripStatus(start, end, LocalDate.of(2026, 12, 19)))
        assertEquals("Day 10 of 10", tripStatus(start, end, end))
    }

    @Test fun noEndDate() = assertEquals("Day 8", tripStatus(start, null, LocalDate.of(2026, 12, 19)))

    @Test fun ended() = assertEquals("Ended 21 Dec 2026", tripStatus(start, end, LocalDate.of(2026, 12, 22)))
}
