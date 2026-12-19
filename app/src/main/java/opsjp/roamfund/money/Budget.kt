package opsjp.roamfund.money

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS

/** All amounts in minor units of the trip's home currency. */
data class BudgetSummary(
    val spent: Long,
    /** Null when the trip has no budget. Negative when over budget. */
    val remaining: Long?,
    /** Spent divided by trip days so far, today included. Null before the trip starts. */
    val dailyAverage: Long?,
    /** Remaining divided by trip days left, today included. Null without a budget or end date, or once the trip is over. */
    val remainingPerDay: Long?,
    /** Budget divided by all trip days. Null without a budget or end date. */
    val dailyBudget: Long?,
)

/**
 * [spends] are expense amounts already converted to the home currency.
 * Spending dated outside the trip (a flight booked weeks before) still counts as spent.
 */
fun summarize(
    budget: Long?,
    start: LocalDate,
    end: LocalDate?,
    today: LocalDate,
    spends: List<Long>,
): BudgetSummary {
    val spent = spends.sum()
    val remaining = budget?.let { it - spent }

    val lastCounted = if (end != null && today > end) end else today
    val daysSoFar = (DAYS.between(start, lastCounted) + 1).coerceAtLeast(0)

    val daysLeft = end?.let {
        val from = if (today < start) start else today
        (DAYS.between(from, it) + 1).coerceAtLeast(0)
    }

    return BudgetSummary(
        spent = spent,
        remaining = remaining,
        dailyAverage = if (daysSoFar > 0) divideRounded(spent, daysSoFar) else null,
        remainingPerDay = if (remaining != null && daysLeft != null && daysLeft > 0) divideRounded(remaining, daysLeft) else null,
        dailyBudget = if (budget != null && end != null && end >= start) divideRounded(budget, DAYS.between(start, end) + 1) else null,
    )
}

private fun divideRounded(amount: Long, days: Long): Long =
    BigDecimal.valueOf(amount).divide(BigDecimal.valueOf(days), 0, RoundingMode.HALF_UP).longValueExact()
