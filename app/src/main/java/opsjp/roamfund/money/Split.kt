package opsjp.roamfund.money

import java.math.BigInteger

/**
 * Splits [total] in proportion to [weights] so the parts add up to exactly [total].
 * Leftover smallest units go to the largest remainders; ties go to the earlier entry.
 */
fun allocate(total: Long, weights: List<Long>): List<Long> {
    require(weights.isNotEmpty() && weights.all { it >= 0 } && weights.sum() > 0) { "need positive weights" }
    if (total < 0) return allocate(-total, weights).map { -it }
    val sum = BigInteger.valueOf(weights.sum())
    val divided = weights.map { BigInteger.valueOf(total).multiply(BigInteger.valueOf(it)).divideAndRemainder(sum) }
    val parts = divided.map { it[0].toLong() }.toMutableList()
    val leftover = (total - parts.sum()).toInt()
    divided.indices.sortedWith(compareByDescending<Int> { divided[it][1] }.thenBy { it })
        .take(leftover)
        .forEach { parts[it]++ }
    return parts
}

/** One expense paid by [paidBy] and shared by the keys of [shares]. Shares are weights, normally amounts in the expense's own currency. */
data class SplitExpense(val paidBy: Long, val homeAmount: Long, val shares: Map<Long, Long>)

data class SplitTotals(val paid: Long, val share: Long) {
    /** Positive: the others owe this traveller. */
    val balance get() = paid - share
}

/** What each traveller paid and what their share was, in home currency minor units. */
fun splitTotals(expenses: List<SplitExpense>): Map<Long, SplitTotals> {
    val paid = mutableMapOf<Long, Long>()
    val share = mutableMapOf<Long, Long>()
    for (e in expenses) {
        if (e.shares.values.sum() <= 0) continue
        val ids = e.shares.keys.sorted()
        paid.merge(e.paidBy, e.homeAmount, Long::plus)
        allocate(e.homeAmount, ids.map { e.shares.getValue(it) }).zip(ids).forEach { (part, id) -> share.merge(id, part, Long::plus) }
    }
    return (paid.keys + share.keys).associateWith { SplitTotals(paid[it] ?: 0, share[it] ?: 0) }
}

data class Transfer(val from: Long, val to: Long, val amount: Long)

/** Payments that settle all [balances] (which sum to zero): the biggest debtor pays the biggest creditor, repeatedly. */
fun settle(balances: Map<Long, Long>): List<Transfer> {
    val owe = balances.filterValues { it < 0 }.mapValues { -it.value }.toMutableMap()
    val owed = balances.filterValues { it > 0 }.toMutableMap()
    val transfers = mutableListOf<Transfer>()
    while (owe.isNotEmpty() && owed.isNotEmpty()) {
        val from = owe.maxWith(compareBy<Map.Entry<Long, Long>> { it.value }.thenByDescending { it.key }).key
        val to = owed.maxWith(compareBy<Map.Entry<Long, Long>> { it.value }.thenByDescending { it.key }).key
        val amount = minOf(owe.getValue(from), owed.getValue(to))
        transfers += Transfer(from, to, amount)
        if (owe.merge(from, -amount, Long::plus) == 0L) owe.remove(from)
        if (owed.merge(to, -amount, Long::plus) == 0L) owed.remove(to)
    }
    return transfers
}
