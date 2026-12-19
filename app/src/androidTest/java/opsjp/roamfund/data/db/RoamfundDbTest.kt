package opsjp.roamfund.data.db

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoamfundDbTest {
    private lateinit var db: RoamfundDb

    @Before fun open() {
        db = RoamfundDb.build(ApplicationProvider.getApplicationContext(), name = null)
    }

    @After fun close() = db.close()

    private suspend fun newTrip() = db.trips().upsert(
        Trip(name = "Japan", homeCurrency = "INR", budgetMinor = 10_000_000, startDate = LocalDate.of(2027, 4, 1), endDate = LocalDate.of(2027, 4, 14)),
    )

    private fun expense(tripId: Long, categoryId: Long?) = Expense(
        tripId = tripId, amountMinor = 1500, currency = "JPY", rateToHome = BigDecimal("0.5612"),
        homeAmountMinor = 84180, date = LocalDate.of(2027, 4, 2), categoryId = categoryId,
    )

    @Test fun seedsDefaultCategories() = runBlocking {
        val names = db.categories().observeAll().first().map { it.name }
        assertEquals("Food", names.first())
        assertEquals(9, names.size)
    }

    @Test fun expenseRoundTripsDatesAndExactRate() = runBlocking {
        val tripId = newTrip()
        val id = db.expenses().upsert(expense(tripId, categoryId = 1))
        val saved = db.expenses().get(id)!!
        assertEquals(LocalDate.of(2027, 4, 2), saved.date)
        assertEquals(BigDecimal("0.5612"), saved.rateToHome)
        assertEquals(84180L, saved.homeAmountMinor)
    }

    @Test fun deletingTripDeletesItsExpenses() = runBlocking {
        val tripId = newTrip()
        val id = db.expenses().upsert(expense(tripId, categoryId = 1))
        db.trips().delete(db.trips().observe(tripId).first()!!)
        assertNull(db.expenses().get(id))
    }

    @Test fun tripsNewestFirst() = runBlocking {
        newTrip()
        db.trips().upsert(Trip(name = "Goa", homeCurrency = "INR", budgetMinor = null, startDate = LocalDate.of(2027, 6, 1), endDate = null))
        assertEquals(listOf("Goa", "Japan"), db.trips().observeAll().first().map { it.name })
    }

    @Test fun saveReplacesSharesAndBlocksNothingElse() = runBlocking {
        val tripId = newTrip()
        val ann = db.trips().upsertTraveller(Traveller(tripId = tripId, name = "Ann"))
        val bob = db.trips().upsertTraveller(Traveller(tripId = tripId, name = "Bob"))
        val id = db.expenses().save(expense(tripId, 1).copy(paidById = ann), mapOf(ann to 750L, bob to 750L))
        assertEquals(2, db.expenses().shares(id).size)

        // Editing keeps the same id and replaces the shares.
        val again = db.expenses().save(db.expenses().get(id)!!, mapOf(bob to 1500L))
        assertEquals(id, again)
        assertEquals(listOf(ExpenseShare(id, bob, 1500)), db.expenses().shares(id))
        assertEquals(1, db.trips().travellerUses(bob))
        assertEquals(1, db.trips().travellerUses(ann)) // still the payer
        assertEquals(listOf(ExpenseShare(id, bob, 1500)), db.expenses().observeSharesForTrip(tripId).first())
    }

    @Test fun backupRestoresIntoFreshDatabaseUnchanged() = runBlocking {
        val tripId = newTrip()
        val ann = db.trips().upsertTraveller(Traveller(tripId = tripId, name = "Ann"))
        val bob = db.trips().upsertTraveller(Traveller(tripId = tripId, name = "Bob"))
        db.expenses().save(expense(tripId, 2).copy(paidById = ann, receiptFile = "r.jpg"), mapOf(ann to 500L, bob to 1000L))
        db.expenses().save(expense(tripId, null), emptyMap())
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val original = opsjp.roamfund.data.backup.Backups(context, db).snapshot()

        val fresh = RoamfundDb.build(context, name = null)
        try {
            fresh.trips().upsert(Trip(name = "Will be replaced", homeCurrency = "EUR", budgetMinor = null, startDate = LocalDate.of(2020, 1, 1), endDate = null))
            fresh.backup().replaceAll(original)
            val restored = opsjp.roamfund.data.backup.Backups(context, fresh).snapshot()
            assertEquals(original.copy(exportedAt = ""), restored.copy(exportedAt = ""))
            // New rows continue after restored ids.
            val next = fresh.trips().upsert(Trip(name = "Next", homeCurrency = "INR", budgetMinor = null, startDate = LocalDate.of(2027, 1, 1), endDate = null))
            assertEquals(original.trips.maxOf { it.id } + 1, next)
        } finally {
            fresh.close()
        }
    }

    @Test fun settleUpPaymentsAreNotSpendingOrDefaults() = runBlocking {
        val tripId = newTrip()
        db.expenses().upsert(expense(tripId, categoryId = 1).copy(paymentMethod = "UPI"))
        db.expenses().upsert(expense(tripId, categoryId = null).copy(settlement = true))
        assertEquals(1L, db.expenses().lastForTrip(tripId)!!.categoryId)
        assertEquals(expense(tripId, categoryId = 1).homeAmountMinor, db.expenses().observeTotals().first().single().total)
    }

    @Test fun seedsDefaultPaymentMethods() = runBlocking {
        assertEquals(listOf("Cash", "Card", "UPI"), db.paymentMethods().observeAll().first().map { it.name })
    }

    @Test fun renamingMethodRenamesItsExpenses() = runBlocking {
        val tripId = newTrip()
        val id = db.paymentMethods().insert(PaymentMethod(name = "CC SBI"))
        val e = db.expenses().upsert(expense(tripId, categoryId = 1).copy(paymentMethod = "CC SBI"))
        val other = db.expenses().upsert(expense(tripId, categoryId = 1).copy(paymentMethod = "Cash"))
        db.paymentMethods().rename(PaymentMethod(id, "CC SBI"), "SBI credit")
        assertEquals("SBI credit", db.expenses().get(e)!!.paymentMethod)
        assertEquals("Cash", db.expenses().get(other)!!.paymentMethod)
        assertEquals("SBI credit", db.paymentMethods().findNamed("sbi CREDIT"))
    }

    @Test fun format1BackupRebuildsPaymentMethods() = runBlocking {
        val tripId = newTrip()
        db.expenses().upsert(expense(tripId, categoryId = 1).copy(paymentMethod = "HDFC ACC"))
        db.expenses().upsert(expense(tripId, categoryId = 1).copy(paymentMethod = "Cash"))
        val old = db.backup().let { b ->
            opsjp.roamfund.data.backup.BackupData(
                format = 1, exportedAt = "x", categories = b.categories(), trips = b.trips(),
                travellers = b.travellers(), expenses = b.expenses(), shares = b.shares(),
            )
        }
        db.backup().replaceAll(old)
        assertEquals(listOf("Cash", "Card", "UPI", "HDFC ACC"), db.paymentMethods().observeAll().first().map { it.name })
    }
}
