package opsjp.roamfund.ui.trips

import java.time.LocalDate
import opsjp.roamfund.data.db.Trip
import org.junit.Assert.assertEquals
import org.junit.Test

class TripGroupsTest {
    private val today = LocalDate.of(2026, 12, 19)
    private fun trip(name: String, start: LocalDate, end: LocalDate?) = Trip(0, name, "INR", null, start, end)
    private fun names(trips: List<Trip>) = trips.map { it.name }

    @Test fun endedYesterdayIsCompleted() {
        val g = groupTrips(listOf(trip("Goa", today.minusDays(4), today.minusDays(1))), today)
        assertEquals(listOf("Goa"), names(g.completed))
        assertEquals(emptyList<String>(), names(g.open))
    }

    @Test fun endingTodayIsStillOpen() {
        assertEquals(listOf("Last day"), names(groupTrips(listOf(trip("Last day", today.minusDays(3), today)), today).open))
    }

    @Test fun noEndDateStaysOpen() {
        assertEquals(listOf("Open-ended"), names(groupTrips(listOf(trip("Open-ended", today.minusYears(1), null)), today).open))
    }

    @Test fun currentBeforeUpcomingThenByStart() {
        val g = groupTrips(
            listOf(
                trip("Next month", today.plusDays(30), today.plusDays(35)),
                trip("Manali", today.minusDays(7), today.plusDays(2)),
                trip("Next week", today.plusDays(7), today.plusDays(9)),
            ),
            today,
        )
        assertEquals(listOf("Manali", "Next week", "Next month"), names(g.open))
    }

    @Test fun completedNewestFirst() {
        val g = groupTrips(
            listOf(
                trip("Old", today.minusDays(400), today.minusDays(390)),
                trip("Goa", today.minusDays(4), today.minusDays(1)),
            ),
            today,
        )
        assertEquals(listOf("Goa", "Old"), names(g.completed))
    }

    @Test fun currentTripIsTheLatestStartedOneStillUnderWay() {
        val trips = listOf(
            trip("Ended", today.minusDays(10), today.minusDays(1)),
            trip("Long", today.minusDays(30), null),
            trip("Weekend", today.minusDays(1), today.plusDays(1)),
            trip("Next month", today.plusDays(30), today.plusDays(35)),
        )
        assertEquals("Weekend", currentTrip(trips, today)?.name)
        assertEquals(null, currentTrip(trips.take(1) + trips.last(), today))
    }
}
