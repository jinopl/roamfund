package opsjp.roamfund.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), RoamfundDb::class.java)

    @Test fun version1To2KeepsExpensesAndCollectsUsedMethods() {
        helper.createDatabase("migration-test", 1).use { db ->
            db.execSQL("INSERT INTO trips (id, name, homeCurrency, budgetMinor, startDate, endDate) VALUES (1, 'Ladakh', 'INR', NULL, 20700, NULL)")
            listOf("CC SBI", "Cash", "HDFC ACC", "CC SBI", null).forEachIndexed { i, method ->
                db.execSQL(
                    "INSERT INTO expenses (tripId, amountMinor, currency, rateToHome, homeAmountMinor, date, categoryId, note, paymentMethod, paidById, receiptFile) " +
                        "VALUES (1, 100, 'INR', '1', 100, 20700, NULL, 'e$i', ?, NULL, NULL)",
                    arrayOf(method),
                )
            }
        }
        helper.runMigrationsAndValidate("migration-test", 2, true).use { db ->
            val names = db.query("SELECT name FROM payment_methods ORDER BY id").use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
            assertEquals(listOf("Cash", "Card", "UPI", "CC SBI", "HDFC ACC"), names)
            assertEquals(5, db.query("SELECT COUNT(*) FROM expenses").use { it.moveToFirst(); it.getInt(0) })
        }
    }

    @Test fun version2To3MarksExistingExpensesAsSpending() {
        helper.createDatabase("migration-test-3", 2).use { db ->
            db.execSQL("INSERT INTO trips (id, name, homeCurrency, budgetMinor, startDate, endDate) VALUES (1, 'Ladakh', 'INR', NULL, 20700, NULL)")
            db.execSQL(
                "INSERT INTO expenses (tripId, amountMinor, currency, rateToHome, homeAmountMinor, date, categoryId, note, paymentMethod, paidById, receiptFile) " +
                    "VALUES (1, 100, 'INR', '1', 100, 20700, NULL, 'taxi', NULL, NULL, NULL)",
            )
        }
        helper.runMigrationsAndValidate("migration-test-3", 3, true).use { db ->
            assertEquals(0, db.query("SELECT settlement FROM expenses").use { it.moveToFirst(); it.getInt(0) })
        }
    }
}
