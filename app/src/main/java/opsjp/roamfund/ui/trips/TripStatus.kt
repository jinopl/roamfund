package opsjp.roamfund.ui.trips

import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS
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
