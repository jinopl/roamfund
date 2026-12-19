package opsjp.roamfund.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.ForeignKey.Companion.CASCADE
import androidx.room.ForeignKey.Companion.SET_NULL
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.serialization.Serializable

// Amounts are Longs in minor units (see money/Money.kt).
// Entities are also the backup format (data/backup), so field changes need a backup format bump.

@Entity(tableName = "trips")
@Serializable
data class Trip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val homeCurrency: String,
    val budgetMinor: Long?,
    @Serializable(with = LocalDateText::class) val startDate: LocalDate,
    @Serializable(with = LocalDateText::class) val endDate: LocalDate?,
)

@Entity(tableName = "categories")
@Serializable
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String,
)

/** A way of paying the user can pick on an expense. Expenses store the name itself, not this id. */
@Entity(tableName = "payment_methods", indices = [Index(value = ["name"], unique = true)])
@Serializable
data class PaymentMethod(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "travellers",
    foreignKeys = [ForeignKey(Trip::class, ["id"], ["tripId"], onDelete = CASCADE)],
    indices = [Index("tripId")],
)
@Serializable
data class Traveller(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val name: String,
)

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(Trip::class, ["id"], ["tripId"], onDelete = CASCADE),
        ForeignKey(Category::class, ["id"], ["categoryId"], onDelete = SET_NULL),
        ForeignKey(Traveller::class, ["id"], ["paidById"], onDelete = SET_NULL),
    ],
    indices = [Index("tripId"), Index("categoryId"), Index("paidById")],
)
@Serializable
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    /** In [currency], as paid. */
    val amountMinor: Long,
    val currency: String,
    /** What one unit of [currency] was worth in the trip's home currency when entered. */
    @Serializable(with = DecimalText::class) val rateToHome: BigDecimal,
    /** [amountMinor] converted with [rateToHome], stored so totals are exact sums. */
    val homeAmountMinor: Long,
    @Serializable(with = LocalDateText::class) val date: LocalDate,
    val categoryId: Long?,
    val note: String = "",
    val paymentMethod: String? = null,
    val paidById: Long? = null,
    /** File name inside the app's receipts folder. */
    val receiptFile: String? = null,
    /** A payment between travellers to settle up: moves balances, isn't spending. */
    @ColumnInfo(defaultValue = "0") val settlement: Boolean = false,
)

/**
 * One traveller's part of an expense, as a weight: normally their amount in the expense's own currency
 * (equal splits store equal amounts). Home-currency shares are worked out from these with money/Split.kt.
 */
@Entity(
    tableName = "expense_shares",
    primaryKeys = ["expenseId", "travellerId"],
    foreignKeys = [
        ForeignKey(Expense::class, ["id"], ["expenseId"], onDelete = CASCADE),
        ForeignKey(Traveller::class, ["id"], ["travellerId"], onDelete = CASCADE),
    ],
    indices = [Index("travellerId")],
)
@Serializable
data class ExpenseShare(
    val expenseId: Long,
    val travellerId: Long,
    val shareMinor: Long,
)
