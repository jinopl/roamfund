package opsjp.roamfund.data.export

import java.math.BigDecimal
import java.time.LocalDate
import opsjp.roamfund.data.db.Category
import opsjp.roamfund.data.db.Expense
import opsjp.roamfund.data.db.ExpenseShare
import opsjp.roamfund.data.db.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvTest {
    private val trip = Trip(1, "Japan", "INR", null, LocalDate.of(2027, 4, 1), null)
    private val categories = mapOf(1L to Category(1, "Food", "🍽️"))
    private val people = mapOf(10L to "Ann", 11L to "Bob")

    private fun expense(id: Long, day: Int, note: String = "", paidBy: Long? = null) = Expense(
        id = id, tripId = 1, amountMinor = 1500, currency = "JPY", rateToHome = BigDecimal("0.571592"),
        homeAmountMinor = 85739, date = LocalDate.of(2027, 4, day), categoryId = 1, note = note, paymentMethod = "Card", paidById = paidBy,
    )

    private fun lines(csv: String) = csv.removePrefix("﻿").split("\r\n").filter { it.isNotEmpty() }

    @Test fun headerNamesHomeCurrency() {
        assertEquals(
            "Date,Category,Note,Amount,Currency,Rate to INR,Amount (INR),Paid with,Paid by,Split (INR)",
            lines(tripCsv(trip, emptyList(), categories, people, emptyList()))[0],
        )
    }

    @Test fun startsWithBomAndUsesCrlf() {
        val csv = tripCsv(trip, listOf(expense(1, 2)), categories, people, emptyList())
        assertTrue(csv.startsWith("﻿Date,"))
        assertTrue(csv.endsWith("\r\n"))
    }

    @Test fun rowHasOriginalAndHomeAmounts() {
        assertEquals("2027-04-02,Food,Ramen,1500,JPY,0.571592,857.39,Card,,", lines(tripCsv(trip, listOf(expense(1, 2, "Ramen")), categories, people, emptyList()))[1])
    }

    @Test fun oldestFirst() {
        val rows = lines(tripCsv(trip, listOf(expense(1, 5, "b"), expense(2, 3, "a")), categories, people, emptyList()))
        assertTrue(rows[1].startsWith("2027-04-03"))
        assertTrue(rows[2].startsWith("2027-04-05"))
    }

    @Test fun quotesCommasQuotesAndNewlines() {
        val row = lines(tripCsv(trip, listOf(expense(1, 2, "Lunch, \"best\" ramen")), categories, people, emptyList()))[1]
        assertTrue(row.contains(",\"Lunch, \"\"best\"\" ramen\","))
        val multi = tripCsv(trip, listOf(expense(1, 2, "line1\nline2")), categories, people, emptyList())
        assertTrue(multi.contains("\"line1\nline2\""))
    }

    @Test fun formulasAreDefused() {
        val row = lines(tripCsv(trip, listOf(expense(1, 2, "=HYPERLINK(\"x\")")), categories, people, emptyList()))[1]
        assertTrue(row.contains(",\"'=HYPERLINK(\"\"x\"\")\","))
    }

    @Test fun splitShowsHomeShares() {
        val shares = listOf(ExpenseShare(1, 10, 500), ExpenseShare(1, 11, 1000))
        val row = lines(tripCsv(trip, listOf(expense(1, 2, paidBy = 10)), categories, people, shares))[1]
        // ₹857.39 split 1:2 → 285.80 / 571.59 (leftover paisa to the larger remainder)
        assertTrue(row, row.endsWith(",Card,Ann,Ann 285.80; Bob 571.59"))
    }

    @Test fun negativeAmountsAreNotMistakenForFormulas() {
        val refund = expense(1, 2).copy(amountMinor = -1500, homeAmountMinor = -85739)
        val row = lines(tripCsv(trip, listOf(refund), categories, people, emptyList()))[1]
        assertTrue(row.contains(",-1500,JPY,0.571592,-857.39,"))
    }
}
