package opsjp.roamfund.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitTest {
    private val a = 1L
    private val b = 2L
    private val c = 3L
    private val d = 4L

    @Test fun equalSplitGivesLeftoverToFirst() {
        assertEquals(listOf(334L, 333L, 333L), allocate(1000, listOf(1, 1, 1)))
        assertEquals(listOf(34L, 33L, 33L), allocate(100, listOf(1, 1, 1)))
    }

    @Test fun proportionalSplitAddsUpExactly() {
        // 1001 split 1:2:3 = 166.83, 333.67, 500.5 → floors leave 2 over, to the two largest remainders
        val parts = allocate(1001, listOf(1, 2, 3))
        assertEquals(1001L, parts.sum())
        assertEquals(listOf(167L, 334L, 500L), parts)
    }

    @Test fun zeroWeightGetsNothing() {
        assertEquals(listOf(500L, 0L, 500L), allocate(1000, listOf(1, 0, 1)))
    }

    @Test fun refundsSplitNegative() {
        assertEquals(listOf(-334L, -333L, -333L), allocate(-1000, listOf(1, 1, 1)))
    }

    @Test fun largeAmountsDoNotOverflow() {
        val parts = allocate(9_000_000_000_000L, listOf(3_000_000_000L, 6_000_000_000L))
        assertEquals(listOf(3_000_000_000_000L, 6_000_000_000_000L), parts)
    }

    @Test fun threePeopleUnevenSplits() {
        val expenses = listOf(
            SplitExpense(paidBy = a, homeAmount = 90_000, shares = mapOf(a to 1, b to 1, c to 1)),     // hotel, equal
            SplitExpense(paidBy = b, homeAmount = 30_000, shares = mapOf(a to 1, b to 1)),             // dinner for two
            SplitExpense(paidBy = c, homeAmount = 12_000, shares = mapOf(a to 2_000, b to 4_000, c to 6_000)), // custom amounts
        )
        val t = splitTotals(expenses)
        assertEquals(SplitTotals(paid = 90_000, share = 30_000 + 15_000 + 2_000), t[a])
        assertEquals(SplitTotals(paid = 30_000, share = 30_000 + 15_000 + 4_000), t[b])
        assertEquals(SplitTotals(paid = 12_000, share = 30_000 + 6_000), t[c])
        assertEquals(0L, t.values.sumOf { it.balance })
    }

    @Test fun foreignExpenseSharesUseHomeAmount() {
        // ¥3,000 split ¥1,000 / ¥2,000, worth ₹1,712.95 at home
        val t = splitTotals(listOf(SplitExpense(paidBy = a, homeAmount = 171_295, shares = mapOf(a to 1_000, b to 2_000))))
        assertEquals(57_098L, t[a]!!.share)
        assertEquals(114_197L, t[b]!!.share)
    }

    @Test fun unsharedExpensesAreIgnored() {
        assertTrue(splitTotals(listOf(SplitExpense(a, 5_000, emptyMap()))).isEmpty())
    }

    @Test fun settleThreePeople() {
        val balances = mapOf(a to 13_000L, b to -19_000L, c to 6_000L)
        assertEquals(listOf(Transfer(b, a, 13_000), Transfer(b, c, 6_000)), settle(balances))
    }

    @Test fun settleFourPeopleClearsEveryone() {
        val balances = mapOf(a to 50_000L, b to -20_000L, c to -45_000L, d to 15_000L)
        val transfers = settle(balances)
        val net = balances.toMutableMap()
        transfers.forEach { net.merge(it.from, it.amount, Long::plus); net.merge(it.to, -it.amount, Long::plus) }
        assertTrue(net.values.all { it == 0L })
        assertTrue(transfers.size <= 3)
        assertEquals(Transfer(c, a, 45_000), transfers.first())
    }

    @Test fun settledTripNeedsNoTransfers() {
        assertTrue(settle(mapOf(a to 0L, b to 0L)).isEmpty())
    }
}
