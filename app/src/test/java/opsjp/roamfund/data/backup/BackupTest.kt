package opsjp.roamfund.data.backup

import opsjp.roamfund.data.db.PaymentMethod
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.math.BigDecimal
import java.nio.file.Files
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import opsjp.roamfund.data.db.Category
import opsjp.roamfund.data.db.Expense
import opsjp.roamfund.data.db.ExpenseShare
import opsjp.roamfund.data.db.Traveller
import opsjp.roamfund.data.db.Trip
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val tmp: File = Files.createTempDirectory("backup-test").toFile()
    private val receipts = File(tmp, "receipts").apply { mkdirs() }
    private val staging = File(tmp, "staging")

    @After fun cleanUp() { tmp.deleteRecursively() }

    private val data = BackupData(
        exportedAt = "2026-12-19T10:00:00Z",
        categories = listOf(Category(1, "Food", "🍽️"), Category(2, "Hotel", "🏨")),
        trips = listOf(
            Trip(7, "Japan", "INR", 10_000_000, LocalDate.of(2027, 4, 1), LocalDate.of(2027, 4, 14)),
            Trip(8, "Goa", "INR", null, LocalDate.of(2027, 6, 1), null),
        ),
        travellers = listOf(Traveller(3, 7, "Ann"), Traveller(4, 7, "Bob")),
        expenses = listOf(
            Expense(11, 7, 1500, "JPY", BigDecimal("0.571592"), 85739, LocalDate.of(2027, 4, 2), 1, "Ramen \"Ichiran\"", "Card", 3, "a.jpg"),
            Expense(12, 8, 50000, "INR", BigDecimal.ONE, 50000, LocalDate.of(2027, 6, 1), null),
        ),
        shares = listOf(ExpenseShare(11, 3, 750), ExpenseShare(11, 4, 750)),
        paymentMethods = listOf(PaymentMethod(1, "Cash"), PaymentMethod(2, "CC SBI")),
    )

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip -> entries.forEach { (n, b) -> zip.putNextEntry(ZipEntry(n)); zip.write(b); zip.closeEntry() } }
        return bytes.toByteArray()
    }

    @Test fun roundTripKeepsEverything() {
        val photo = byteArrayOf(1, 2, 3, 4)
        File(receipts, "a.jpg").writeBytes(photo)
        val bytes = ByteArrayOutputStream().also { writeBackup(it, data, receipts) }.toByteArray()

        val back = readBackup(ByteArrayInputStream(bytes), staging)
        assertEquals(data, back)
        assertArrayEquals(photo, File(staging, "a.jpg").readBytes())
    }

    @Test fun rateKeepsExactDigits() {
        val bytes = ByteArrayOutputStream().also { writeBackup(it, data, receipts) }.toByteArray()
        assertEquals(BigDecimal("0.571592"), readBackup(ByteArrayInputStream(bytes), staging).expenses[0].rateToHome)
    }

    @Test fun missingPhotoIsSkipped() {
        val bytes = ByteArrayOutputStream().also { writeBackup(it, data, receipts) }.toByteArray()
        readBackup(ByteArrayInputStream(bytes), staging)
        assertFalse(File(staging, "a.jpg").exists())
    }

    @Test fun stagingIsEmptiedFirst() {
        staging.mkdirs()
        File(staging, "old.jpg").writeText("x")
        val bytes = ByteArrayOutputStream().also { writeBackup(it, data, receipts) }.toByteArray()
        readBackup(ByteArrayInputStream(bytes), staging)
        assertFalse(File(staging, "old.jpg").exists())
    }

    @Test(expected = IOException::class)
    fun pathTraversalIsRejected() {
        readBackup(ByteArrayInputStream(zipOf("receipts/../../evil.jpg" to byteArrayOf(1))), staging)
    }

    @Test fun otherZipIsRejected() {
        val e = runCatching { readBackup(ByteArrayInputStream(zipOf("photo.jpg" to byteArrayOf(1))), staging) }.exceptionOrNull()
        assertTrue(e is IOException)
    }

    @Test fun newerFormatIsRejected() {
        val json = """{"format":99,"exportedAt":"x","categories":[],"trips":[],"travellers":[],"expenses":[],"shares":[]}"""
        val e = runCatching { readBackup(ByteArrayInputStream(zipOf("roamfund.json" to json.toByteArray())), staging) }.exceptionOrNull()
        assertTrue(e is IOException && e.message!!.contains("newer"))
    }

    @Test fun format1BackupReadsWithNoPaymentMethods() {
        val json = """{"format":1,"exportedAt":"x","categories":[],"trips":[],"travellers":[],"expenses":[],"shares":[]}"""
        val back = readBackup(ByteArrayInputStream(zipOf("roamfund.json" to json.toByteArray())), staging)
        assertEquals(emptyList<PaymentMethod>(), back.paymentMethods)
    }

    @Test fun garbageJsonIsRejected() {
        val e = runCatching { readBackup(ByteArrayInputStream(zipOf("roamfund.json" to "{oops".toByteArray())), staging) }.exceptionOrNull()
        assertTrue(e is IOException)
    }
}
