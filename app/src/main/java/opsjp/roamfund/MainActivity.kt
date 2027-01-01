package opsjp.roamfund

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import opsjp.roamfund.ui.RoamfundNav
import opsjp.roamfund.ui.theme.RoamfundTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RoamfundTheme { RoamfundNav() }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as RoamfundApp).drive.backUpIfDue()
    }
}
