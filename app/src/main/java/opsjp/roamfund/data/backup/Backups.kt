package opsjp.roamfund.data.backup

import android.content.Context
import android.net.Uri
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import opsjp.roamfund.data.db.RoamfundDb

/** Backup to / restore from a file the user picks. */
class Backups(private val context: Context, private val db: RoamfundDb) {
    private val receipts = File(context.filesDir, "receipts")

    suspend fun snapshot(): BackupData = with(db.backup()) {
        BackupData(
            exportedAt = Instant.now().toString(),
            categories = categories(),
            trips = trips(),
            travellers = travellers(),
            expenses = expenses(),
            shares = shares(),
            paymentMethods = paymentMethods(),
        )
    }

    suspend fun export(target: Uri) = withContext(Dispatchers.IO) {
        val data = snapshot()
        val out = context.contentResolver.openOutputStream(target, "wt") ?: throw BackupProblem("Couldn't write the backup there. Try another folder, like Downloads.")
        out.use { writeBackup(it, data, receipts) }
    }

    /** Replaces all data with the backup. Nothing changes if the file can't be read. Returns the number of trips restored. */
    suspend fun restore(source: Uri): Int = withContext(Dispatchers.IO) {
        val staging = File(context.filesDir, "receipts-restore")
        try {
            val input = context.contentResolver.openInputStream(source) ?: throw BackupProblem("Couldn't open that file.")
            val data = input.use { readBackup(it, staging) }
            db.backup().replaceAll(data)
            receipts.deleteRecursively()
            if (!staging.renameTo(receipts)) throw BackupProblem("Restored trips, but couldn't move the receipt photos.")
            data.trips.size
        } finally {
            staging.deleteRecursively()
        }
    }
}
