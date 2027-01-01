package opsjp.roamfund.data.backup

import opsjp.roamfund.data.db.PaymentMethod
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import opsjp.roamfund.data.db.Category
import opsjp.roamfund.data.db.Expense
import opsjp.roamfund.data.db.ExpenseShare
import opsjp.roamfund.data.db.Traveller
import opsjp.roamfund.data.db.Trip

// A backup is a zip: roamfund.json (every table) plus receipts/<file>.jpg.

// 2: adds paymentMethods. 3: adds Expense.settlement.
const val BACKUP_FORMAT = 3
/** A backup or restore failure whose message is written for the user. */
class BackupProblem(message: String, cause: Throwable? = null) : IOException(message, cause)

private const val DATA_ENTRY = "roamfund.json"
private const val RECEIPTS_PREFIX = "receipts/"

@Serializable
data class BackupData(
    val format: Int = BACKUP_FORMAT,
    val exportedAt: String,
    val categories: List<Category>,
    val trips: List<Trip>,
    val travellers: List<Traveller>,
    val expenses: List<Expense>,
    val shares: List<ExpenseShare>,
    val paymentMethods: List<PaymentMethod> = emptyList(),
)

private val json = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }

/** The same for two snapshots with the same contents, whenever they were taken. */
fun contentHash(data: BackupData): String {
    val text = json.encodeToString(BackupData.serializer(), data.copy(exportedAt = ""))
    return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}

/** Writes [data] and the receipt files it refers to (from [receiptsDir]) as a zip. Missing photos are skipped. */
fun writeBackup(out: OutputStream, data: BackupData, receiptsDir: File) {
    ZipOutputStream(out).use { zip ->
        zip.putNextEntry(ZipEntry(DATA_ENTRY))
        zip.write(json.encodeToString(BackupData.serializer(), data).toByteArray())
        zip.closeEntry()
        data.expenses.mapNotNull { it.receiptFile }.distinct().forEach { name ->
            val file = File(receiptsDir, name)
            if (!file.isFile) return@forEach
            zip.putNextEntry(ZipEntry(RECEIPTS_PREFIX + name))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
}

/**
 * Reads a backup zip, unpacking receipt photos into [stagingDir] (emptied first).
 * Throws [IOException] if it isn't a Roamfund backup this version can read.
 */
fun readBackup(input: InputStream, stagingDir: File): BackupData {
    stagingDir.deleteRecursively()
    stagingDir.mkdirs()
    var data: BackupData? = null
    ZipInputStream(input).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            val name = entry.name
            when {
                name == DATA_ENTRY -> data = decode(zip.readBytes().decodeToString())
                name.startsWith(RECEIPTS_PREFIX) -> {
                    val file = name.removePrefix(RECEIPTS_PREFIX)
                    // Only plain file names: nothing may land outside the staging folder.
                    if (file.isEmpty() || file.contains('/') || file.contains('\\') || file.startsWith(".")) throw IOException("bad entry $name")
                    File(stagingDir, file).outputStream().use { zip.copyTo(it) }
                }
            }
        }
    }
    return data ?: throw BackupProblem("That file isn't a Roamfund backup. Pick the .zip saved with Back up to file.")
}

private fun decode(text: String): BackupData {
    val data = try {
        json.decodeFromString(BackupData.serializer(), text)
    } catch (e: IllegalArgumentException) {
        throw BackupProblem("That backup file is damaged and can't be read.", e)
    }
    if (data.format > BACKUP_FORMAT) throw BackupProblem("This backup is from a newer Roamfund. Update the app, then restore again.")
    return data
}
