package opsjp.roamfund.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Trip::class, Category::class, Traveller::class, Expense::class, ExpenseShare::class],
    version = 1,
)
@TypeConverters(Converters::class)
abstract class RoamfundDb : RoomDatabase() {
    abstract fun trips(): TripDao
    abstract fun expenses(): ExpenseDao
    abstract fun categories(): CategoryDao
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

private object SeedCategories : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        DEFAULT_CATEGORIES.forEach { (name, emoji) ->
            db.execSQL("INSERT INTO categories (name, emoji) VALUES (?, ?)", arrayOf(name, emoji))
        }
    }
}
