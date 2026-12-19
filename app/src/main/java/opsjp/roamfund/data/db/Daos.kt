package opsjp.roamfund.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import java.math.BigDecimal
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
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE tripId = :tripId ORDER BY date DESC, id DESC")
    fun observeForTrip(tripId: Long): Flow<List<Expense>>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun get(id: Long): Expense?

    @Query("SELECT tripId, SUM(homeAmountMinor) AS total FROM expenses GROUP BY tripId")
    fun observeTotals(): Flow<List<TripTotal>>

    @Query("SELECT COUNT(*) FROM expenses WHERE tripId = :tripId")
    suspend fun countForTrip(tripId: Long): Int

    @Query("SELECT receiptFile FROM expenses WHERE tripId = :tripId AND receiptFile IS NOT NULL")
    suspend fun receiptsForTrip(tripId: Long): List<String>

    /** Currency of the most recently added expense, to prefill the next one. */
    @Query("SELECT currency FROM expenses WHERE tripId = :tripId ORDER BY id DESC LIMIT 1")
    suspend fun lastCurrency(tripId: Long): String?

    @Query("SELECT rateToHome FROM expenses WHERE tripId = :tripId AND currency = :currency ORDER BY date DESC, id DESC LIMIT 1")
    suspend fun lastRate(tripId: Long, currency: String): BigDecimal?

    @Upsert
    suspend fun upsert(expense: Expense): Long

    @Delete
    suspend fun delete(expense: Expense)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY id")
    fun observeAll(): Flow<List<Category>>
}

data class TripTotal(val tripId: Long, val total: Long)
