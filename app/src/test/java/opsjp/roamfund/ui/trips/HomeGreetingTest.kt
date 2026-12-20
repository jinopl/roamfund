package opsjp.roamfund.ui.trips

import java.time.LocalDate
import java.time.LocalDateTime
import opsjp.roamfund.data.db.Trip
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeGreetingTest {
    private fun trip(name: String, start: String, end: String?) =
        Trip(name = name, homeCurrency = "INR", budgetMinor = null, startDate = LocalDate.parse(start), endDate = end?.let(LocalDate::parse))

    private val manali = trip("Manali", "2026-12-12", "2026-12-21")
    private val ladakh = trip("Ladakh", "2027-01-01", "2027-01-08")
    private val goa = trip("Goa", "2027-02-01", null)
    private val done = trip("Kerala", "2026-10-01", "2026-10-05")

    @Test fun tripUnderWayComesFirst() {
        assertEquals("Good evening · Day 9 of 10 in Manali", homeGreeting(listOf(goa, manali, ladakh, done), LocalDateTime.parse("2026-12-20T19:30")))
    }

    @Test fun otherwiseTheNearestUpcomingTrip() {
        assertEquals("Good morning · Next trip: Ladakh in 12 days", homeGreeting(listOf(goa, ladakh, done), LocalDateTime.parse("2026-12-20T08:00")))
        assertEquals("Good afternoon · Next trip: Ladakh tomorrow", homeGreeting(listOf(ladakh), LocalDateTime.parse("2026-12-31T13:00")))
    }

    @Test fun noOpenTrips() {
        assertEquals("Good evening · Where to next?", homeGreeting(listOf(done), LocalDateTime.parse("2026-12-20T02:00")))
        assertEquals("Good evening · Where to next?", homeGreeting(emptyList(), LocalDateTime.parse("2026-12-20T23:59")))
    }

    @Test fun tripWithoutEndDateIsUnderWay() {
        assertEquals("Good morning · Day 3 in Goa", homeGreeting(listOf(goa), LocalDateTime.parse("2027-02-03T05:00")))
    }
}
