package opsjp.roamfund.data.backup

import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import opsjp.roamfund.data.db.Trip
import opsjp.roamfund.ui.trips.DriveBadge
import opsjp.roamfund.ui.trips.driveBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveTest {
    private val file = DriveFile("abc", Instant.parse("2027-01-01T08:30:00Z"), "m1")

    private fun data(exportedAt: String, tripName: String) = BackupData(
        exportedAt = exportedAt,
        categories = emptyList(),
        trips = listOf(Trip(1, tripName, "INR", null, LocalDate.of(2027, 1, 1), null)),
        travellers = emptyList(),
        expenses = emptyList(),
        shares = emptyList(),
    )

    @Test fun readsDrivesAnswer() {
        val json = """{"id":"abc","modifiedTime":"2027-01-01T08:30:00.000Z","md5Checksum":"m1"}"""
        assertEquals(file, parseDriveFile(Json.parseToJsonElement(json).jsonObject))
        assertThrows(IOException::class.java) { parseDriveFile(Json.parseToJsonElement("{}").jsonObject) }
    }

    @Test fun onlyReplacesTheBackupThisPhoneWrote() {
        assertFalse(isUnknownBackup(null, null))
        assertFalse(isUnknownBackup(file, "m1"))
        assertTrue(isUnknownBackup(file, null)) // reinstalled
        assertTrue(isUnknownBackup(file, "m0")) // another phone backed up since
    }

    @Test fun contentHashIgnoresOnlyTheTime() {
        assertEquals(contentHash(data("a", "Goa")), contentHash(data("b", "Goa")))
        assertNotEquals(contentHash(data("a", "Goa")), contentHash(data("a", "Japan")))
    }

    @Test fun fullDriveIsExplained() {
        assertTrue(driveProblem(403, """{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}""").message!!.contains("full"))
        assertTrue(driveProblem(500, "").message!!.contains("500"))
    }

    @Test fun homeBadge() {
        val on = DriveState(email = "a", lastBackup = file.modified, hash = "h1", savedHash = "h1")
        assertEquals(DriveBadge.Invite, driveBadge(DriveState(), hasTrips = true))
        assertEquals(DriveBadge.Off, driveBadge(DriveState(), hasTrips = false))
        assertEquals(DriveBadge.Off, driveBadge(DriveState(seen = true), hasTrips = true))
        assertEquals(DriveBadge.NotYet, driveBadge(DriveState(email = "a"), hasTrips = true))
        assertEquals(DriveBadge.Saved, driveBadge(on, hasTrips = true))
        assertEquals(DriveBadge.Changed, driveBadge(on.copy(hash = "h2"), hasTrips = true))
        assertEquals(DriveBadge.Changed, driveBadge(on.copy(hash = null), hasTrips = true)) // not checked yet
        assertEquals(DriveBadge.Saving, driveBadge(on.copy(busy = true), hasTrips = true))
        assertEquals(DriveBadge.Attention, driveBadge(on.copy(found = file), hasTrips = true))
        assertEquals(DriveBadge.Attention, driveBadge(on.copy(needsSignIn = true), hasTrips = true))
        assertEquals(DriveBadge.Attention, driveBadge(on.copy(overdue = true), hasTrips = true))
    }
}
