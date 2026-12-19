package opsjp.roamfund.data.db

import androidx.room.migration.AutoMigrationSpec
import androidx.room.AutoMigration
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Trip::class, Category::class, Traveller::class, Expense::class, ExpenseShare::class, PaymentMethod::class],
    version = 3,
    autoMigrations = [AutoMigration(from = 1, to = 2, spec = AddPaymentMethods::class), AutoMigration(from = 2, to = 3)],
)
@TypeConverters(Converters::class)
abstract class RoamfundDb : RoomDatabase() {
    abstract fun trips(): TripDao
    abstract fun expenses(): ExpenseDao
    abstract fun categories(): CategoryDao
    abstract fun paymentMethods(): PaymentMethodDao
    abstract fun backup(): BackupDao

    companion object {
        fun build(context: Context, name: String? = "roamfund.db"): RoamfundDb {
            val builder = if (name == null) {
                Room.inMemoryDatabaseBuilder(context, RoamfundDb::class.java)
            } else {
                Room.databaseBuilder(context, RoamfundDb::class.java, name)
            }
            return builder.addCallback(SeedCategories).build()
        }
    }
}

private val DEFAULT_CATEGORIES = listOf(
    "Food" to "🍽️",
    "Accommodation" to "🏨",
    "Transport" to "🚌",
    "Flights" to "✈️",
    "Activities" to "🎟️",
    "Shopping" to "🛍️",
    "Groceries" to "🛒",
    "Health" to "💊",
    "Other" to "📦",
)

val DEFAULT_PAYMENT_METHODS = listOf("Cash", "Card", "UPI")

private object SeedCategories : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        DEFAULT_CATEGORIES.forEach { (name, emoji) ->
            db.execSQL("INSERT INTO categories (name, emoji) VALUES (?, ?)", arrayOf(name, emoji))
        }
        seedPaymentMethods(db)
    }
}

/** Version 2 adds payment_methods: the old fixed three, then any other name already used on an expense. */
class AddPaymentMethods : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) = seedPaymentMethods(db)
}

private fun seedPaymentMethods(db: SupportSQLiteDatabase) {
    DEFAULT_PAYMENT_METHODS.forEach { db.execSQL("INSERT OR IGNORE INTO payment_methods (name) VALUES (?)", arrayOf(it)) }
    db.execSQL(
        "INSERT OR IGNORE INTO payment_methods (name) SELECT paymentMethod FROM expenses " +
            "WHERE paymentMethod IS NOT NULL GROUP BY paymentMethod ORDER BY MIN(id)",
    )
}
