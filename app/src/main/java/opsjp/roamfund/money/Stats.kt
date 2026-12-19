package opsjp.roamfund.money

import java.time.LocalDate

/** Sums [amounts] per key, largest total first. */
fun <K> totalsBy(items: List<Pair<K, Long>>): List<Pair<K, Long>> =
    items.groupBy({ it.first }, { it.second }).map { (k, v) -> k to v.sum() }.sortedByDescending { it.second }

/**
 * Spend per day with empty days included, so gaps show as zero.
 * Covers the trip start through today (or the end date, if earlier), widened to include any expense outside that range.
 */
fun dailyTotals(spends: List<Pair<LocalDate, Long>>, start: LocalDate, end: LocalDate?, today: LocalDate): List<Pair<LocalDate, Long>> {
    val byDay = spends.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
    val last = if (end != null && end < today) end else today
    val from = (byDay.keys + start).min()
    val to = (byDay.keys + maxOf(start, last)).max()
    return generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map { it to (byDay[it] ?: 0L) }.toList()
}
