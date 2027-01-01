package opsjp.roamfund.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import java.math.BigDecimal
import opsjp.roamfund.data.backup.BackupData
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY startDate DESC, id DESC")
    fun observeAll(): Flow<List<Trip>>

    @Query("SELECT * FROM trips WHERE id = :id")
    fun observe(id: Long): Flow<Trip?>

    @Upsert
    suspend fun upsert(trip: Trip): Long

    @Delete
    suspend fun delete(trip: Trip)

    @Query("SELECT * FROM travellers WHERE tripId = :tripId ORDER BY id")
    fun observeTravellers(tripId: Long): Flow<List<Traveller>>

    @Query("SELECT * FROM travellers WHERE tripId = :tripId ORDER BY id")
    suspend fun travellers(tripId: Long): List<Traveller>

    @Upsert
    suspend fun upsertTraveller(traveller: Traveller): Long

    @Delete
    suspend fun deleteTraveller(traveller: Traveller)

    /** Expenses this traveller paid for or has a share in. */
    @Query("SELECT (SELECT COUNT(*) FROM expenses WHERE paidById = :id) + (SELECT COUNT(*) FROM expense_shares WHERE travellerId = :id)")
    suspend fun travellerUses(id: Long): Int
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE tripId = :tripId ORDER BY date DESC, id DESC")
    fun observeForTrip(tripId: Long): Flow<List<Expense>>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun get(id: Long): Expense?

    @Query("SELECT tripId, SUM(homeAmountMinor) AS total FROM expenses WHERE settlement = 0 GROUP BY tripId")
    fun observeTotals(): Flow<List<TripTotal>>

    @Query("SELECT COUNT(*) FROM expenses WHERE tripId = :tripId")
    suspend fun countForTrip(tripId: Long): Int

    @Query("SELECT receiptFile FROM expenses WHERE tripId = :tripId AND receiptFile IS NOT NULL")
    suspend fun receiptsForTrip(tripId: Long): List<String>

    /** The most recently added expense (not a settle-up payment), to prefill the next one. */
    @Query("SELECT * FROM expenses WHERE tripId = :tripId AND settlement = 0 ORDER BY id DESC LIMIT 1")
    suspend fun lastForTrip(tripId: Long): Expense?

    @Query("SELECT rateToHome FROM expenses WHERE tripId = :tripId AND currency = :currency ORDER BY date DESC, id DESC LIMIT 1")
    suspend fun lastRate(tripId: Long, currency: String): BigDecimal?

    @Upsert
    suspend fun upsert(expense: Expense): Long

    @Delete
    suspend fun delete(expense: Expense)

    @Query("SELECT s.* FROM expense_shares s JOIN expenses e ON e.id = s.expenseId WHERE e.tripId = :tripId")
    fun observeSharesForTrip(tripId: Long): Flow<List<ExpenseShare>>

    @Query("SELECT * FROM expense_shares WHERE expenseId = :expenseId")
    suspend fun shares(expenseId: Long): List<ExpenseShare>

    @Query("DELETE FROM expense_shares WHERE expenseId = :expenseId")
    suspend fun deleteShares(expenseId: Long)

    @Insert
    suspend fun insertShares(shares: List<ExpenseShare>)

    /** Saves the expense and replaces its shares (traveller id → weight in the expense's currency). Returns its id. */
    @Transaction
    suspend fun save(expense: Expense, shares: Map<Long, Long>): Long {
        val id = upsert(expense).takeIf { expense.id == 0L } ?: expense.id
        deleteShares(id)
        insertShares(shares.map { (traveller, weight) -> ExpenseShare(id, traveller, weight) })
        return id
    }
}

@Dao
interface BackupDao {
    @Query("SELECT * FROM categories ORDER BY id") suspend fun categories(): List<Category>
    @Query("SELECT * FROM trips ORDER BY id") suspend fun trips(): List<Trip>
    @Query("SELECT * FROM travellers ORDER BY id") suspend fun travellers(): List<Traveller>
    @Query("SELECT * FROM expenses ORDER BY id") suspend fun expenses(): List<Expense>
    @Query("SELECT * FROM expense_shares ORDER BY expenseId, travellerId") suspend fun shares(): List<ExpenseShare>
    @Query("SELECT * FROM payment_methods ORDER BY id") suspend fun paymentMethods(): List<PaymentMethod>

    /** Everything at one moment, so an expense saved meanwhile can't end up half in the backup. */
    @Transaction
    suspend fun snapshot(exportedAt: String) = BackupData(
        exportedAt = exportedAt,
        categories = categories(),
        trips = trips(),
        travellers = travellers(),
        expenses = expenses(),
        shares = shares(),
        paymentMethods = paymentMethods(),
    )

    // Deleting trips cascades to their travellers, expenses and shares.
    @Query("DELETE FROM trips") suspend fun clearTrips()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM payment_methods") suspend fun clearPaymentMethods()

    @Insert suspend fun insertCategories(items: List<Category>)
    @Insert suspend fun insertTrips(items: List<Trip>)
    @Insert suspend fun insertTravellers(items: List<Traveller>)
    @Insert suspend fun insertExpenses(items: List<Expense>)
    @Insert suspend fun insertShares(items: List<ExpenseShare>)
    @Insert suspend fun insertPaymentMethods(items: List<PaymentMethod>)

    /** Replaces everything with a backup's contents, keeping its ids. All or nothing. */
    @Transaction
    suspend fun replaceAll(data: BackupData) {
        clearTrips()
        clearCategories()
        insertCategories(data.categories)
        insertTrips(data.trips)
        insertTravellers(data.travellers)
        insertExpenses(data.expenses)
        insertShares(data.shares)
        clearPaymentMethods()
        // Format 1 backups have no list: rebuild it the way the version 2 migration does.
        val methods = data.paymentMethods.ifEmpty {
            (DEFAULT_PAYMENT_METHODS + data.expenses.mapNotNull { it.paymentMethod }).distinct().map { PaymentMethod(name = it) }
        }
        insertPaymentMethods(methods)
    }
}

@Dao
interface PaymentMethodDao {
    @Query("SELECT * FROM payment_methods ORDER BY id")
    fun observeAll(): Flow<List<PaymentMethod>>

    /** The stored spelling of [name], matched ignoring case. */
    @Query("SELECT name FROM payment_methods WHERE name = :name COLLATE NOCASE AND id != :exceptId LIMIT 1")
    suspend fun findNamed(name: String, exceptId: Long = 0): String?

    @Insert suspend fun insert(method: PaymentMethod): Long
    @Delete suspend fun delete(method: PaymentMethod)

    @Query("UPDATE payment_methods SET name = :name WHERE id = :id") suspend fun setName(id: Long, name: String)
    @Query("UPDATE expenses SET paymentMethod = :new WHERE paymentMethod = :old") suspend fun renameOnExpenses(old: String, new: String)

    /** Renames the method and every expense paid with it. */
    @Transaction
    suspend fun rename(method: PaymentMethod, name: String) {
        setName(method.id, name)
        renameOnExpenses(method.name, name)
    }
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY id")
    fun observeAll(): Flow<List<Category>>
}

data class TripTotal(val tripId: Long, val total: Long)
