package opsjp.roamfund.ui.common

import android.content.Context
import opsjp.roamfund.data.db.Expense
import opsjp.roamfund.data.db.ExpenseShare
import opsjp.roamfund.data.db.RoamfundDb
import opsjp.roamfund.data.deleteReceipt

/** A just-deleted expense, kept so the trip screen can offer Undo. Its receipt photo stays on disk until [forget]. */
data class RemovedExpense(val expense: Expense, val shares: List<ExpenseShare>) {
    suspend fun restore(db: RoamfundDb) {
        db.expenses().save(expense, shares.associate { it.travellerId to it.shareMinor })
    }

    fun forget(context: Context) = deleteReceipt(context, expense.receiptFile)
}

/** Deletes [expense] but keeps its receipt photo, returning what Undo needs. */
suspend fun removeExpense(db: RoamfundDb, expense: Expense): RemovedExpense {
    val removed = RemovedExpense(expense, db.expenses().shares(expense.id))
    db.expenses().delete(expense)
    return removed
}
