package opsjp.roamfund.data.export

import opsjp.roamfund.data.db.Category
import opsjp.roamfund.data.db.Expense
import opsjp.roamfund.data.db.ExpenseShare
import opsjp.roamfund.data.db.Trip
import opsjp.roamfund.money.allocate
import opsjp.roamfund.money.toPlain

/** One row per expense, oldest first. RFC 4180 quoting, CRLF line ends, UTF-8 with BOM so Excel reads ₹ correctly. */
fun tripCsv(
    trip: Trip,
    expenses: List<Expense>,
    categories: Map<Long, Category>,
    travellers: Map<Long, String>,
    shares: List<ExpenseShare>,
): String {
    val home = trip.homeCurrency
    val sharesByExpense = shares.groupBy { it.expenseId }
    val header = listOf("Date", "Category", "Note", "Amount", "Currency", "Rate to $home", "Amount ($home)", "Paid with", "Paid by", "Split ($home)")
    val rows = expenses.sortedWith(compareBy({ it.date }, { it.id })).map { e ->
        val split = sharesByExpense[e.id].orEmpty().sortedBy { it.travellerId }
        val splitText = if (split.isEmpty()) "" else {
            allocate(e.homeAmountMinor, split.map { it.shareMinor }).zip(split)
                .joinToString("; ") { (part, s) -> "${travellers[s.travellerId] ?: "?"} ${toPlain(part, home)}" }
        }
        listOf(
            e.date.toString(),
            text(categories[e.categoryId]?.name ?: ""),
            text(e.note),
            toPlain(e.amountMinor, e.currency),
            e.currency,
            e.rateToHome.toPlainString(),
            toPlain(e.homeAmountMinor, home),
            text(e.paymentMethod ?: ""),
            text(e.paidById?.let { travellers[it] } ?: ""),
            text(splitText),
        )
    }
    return "﻿" + (listOf(header) + rows).joinToString("\r\n", postfix = "\r\n") { row -> row.joinToString(",") { quote(it) } }
}

/** Text typed by the user must not run as a spreadsheet formula. */
private fun text(value: String) = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value

private fun quote(value: String) =
    if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\"" else value
