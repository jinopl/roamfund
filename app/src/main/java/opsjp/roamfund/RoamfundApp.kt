package opsjp.roamfund

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.io.File
import opsjp.roamfund.data.backup.Backups
import opsjp.roamfund.data.backup.DriveBackup
import opsjp.roamfund.data.db.RoamfundDb
import opsjp.roamfund.data.rates.Rates
import opsjp.roamfund.data.update.Updates

class RoamfundApp : Application() {
    val db by lazy { RoamfundDb.build(this) }
    val rates by lazy { Rates(File(filesDir, "rates")) }
    val backups by lazy { Backups(this, db) }
    val drive by lazy { DriveBackup(this, backups) }
    val updates by lazy { Updates(this) }
}

@Composable
fun db(): RoamfundDb = (LocalContext.current.applicationContext as RoamfundApp).db

@Composable
fun rates(): Rates = (LocalContext.current.applicationContext as RoamfundApp).rates

@Composable
fun backups(): Backups = (LocalContext.current.applicationContext as RoamfundApp).backups

@Composable
fun drive(): DriveBackup = (LocalContext.current.applicationContext as RoamfundApp).drive

@Composable
fun updates(): Updates = (LocalContext.current.applicationContext as RoamfundApp).updates
