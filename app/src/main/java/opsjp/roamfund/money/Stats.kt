package opsjp.roamfund.money

import java.time.LocalDate
import kotlin.math.roundToInt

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

/** [value]'s share of [total], rounded: "90%". Anything too small to round up to 1% is "<1%", never "0%". */
fun percentOf(value: Long, total: Long): String {
    if (value <= 0 || total <= 0) return "0%"
    val percent = (value * 100.0 / total).roundToInt()
    return if (percent == 0) "<1%" else "$percent%"
}
