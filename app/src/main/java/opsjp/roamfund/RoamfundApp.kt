package opsjp.roamfund

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import opsjp.roamfund.data.db.RoamfundDb

class RoamfundApp : Application() {
    val db by lazy { RoamfundDb.build(this) }
}

@Composable
fun db(): RoamfundDb = (LocalContext.current.applicationContext as RoamfundApp).db
