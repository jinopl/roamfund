package opsjp.roamfund.ui.trips

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit.DAYS
import opsjp.roamfund.data.db.Trip
import opsjp.roamfund.ui.common.dateFormat

/** "Starts in 3 days", "Day 8 of 10", "Day 8" (no end date) or "Ended 21 Dec 2026". */
fun tripStatus(start: LocalDate, end: LocalDate?, today: LocalDate): String {
    if (today < start) {
        val days = DAYS.between(today, start)
        return if (days == 1L) "Starts tomorrow" else "Starts in $days days"
    }
    if (end != null && today > end) return "Ended " + end.format(dateFormat)
    val day = DAYS.between(start, today) + 1
    return if (end != null) "Day $day of ${DAYS.between(start, end) + 1}" else "Day $day"
}

/**
 * The trip list's greeting: "Good evening · Day 9 of 10 in Manali" while a trip is under way,
 * "Good morning · Next trip: Ladakh in 12 days" before one, otherwise "Good afternoon · Where to next?".
 */
fun homeGreeting(trips: List<Trip>, now: LocalDateTime): String {
    val hello = when (now.hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    val today = now.toLocalDate()
    val current = trips.filter { it.startDate <= today && (it.endDate == null || today <= it.endDate) }.maxByOrNull { it.startDate }
    if (current != null) return "$hello · ${tripStatus(current.startDate, current.endDate, today)} in ${current.name}"
    val next = trips.filter { it.startDate > today }.minByOrNull { it.startDate }
    if (next != null) {
        val days = DAYS.between(today, next.startDate)
        return "$hello · Next trip: ${next.name} " + if (days == 1L) "tomorrow" else "in $days days"
    }
    return "$hello · Where to next?"
}
