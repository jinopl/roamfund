package opsjp.roamfund.ui.trips

import java.time.LocalDate
import opsjp.roamfund.data.db.Trip

/** Trips still to come or under way, and trips whose end date has passed. */
data class TripGroups(val open: List<Trip>, val completed: List<Trip>)

/**
 * A trip is completed once its end date is before [today]; trips without an end date stay open.
 * Open: trips under way first, then upcoming ones, each by start date. Completed: most recent end first.
 */
fun groupTrips(trips: List<Trip>, today: LocalDate): TripGroups {
    val (completed, open) = trips.partition { it.endDate != null && it.endDate < today }
    return TripGroups(
        open = open.sortedWith(compareBy<Trip> { it.startDate > today }.thenBy { it.startDate }),
        completed = completed.sortedByDescending { it.endDate },
    )
}

/** The trip under way today: started, not yet ended (or open-ended), latest start first. */
fun currentTrip(trips: List<Trip>, today: LocalDate): Trip? =
    trips.filter { it.startDate <= today && (it.endDate == null || it.endDate >= today) }.maxByOrNull { it.startDate }
