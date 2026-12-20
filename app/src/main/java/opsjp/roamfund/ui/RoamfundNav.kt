package opsjp.roamfund.ui

import opsjp.roamfund.updates
import opsjp.roamfund.data.update.Release
import androidx.core.net.toUri
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import android.content.Intent
import opsjp.roamfund.ui.trips.currentTrip
import opsjp.roamfund.ui.common.RemovedExpense
import opsjp.roamfund.db
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import opsjp.roamfund.ui.payment.PaymentMethodsScreen
import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import kotlinx.serialization.Serializable
import opsjp.roamfund.ui.expense.ExpenseEditScreen
import opsjp.roamfund.ui.trips.TripEditScreen
import opsjp.roamfund.ui.trips.TripListScreen
import opsjp.roamfund.ui.trips.TripScreen

@Serializable data object TripsKey : NavKey
@Serializable data class TripKey(val tripId: Long) : NavKey
/** tripId null = new trip. */
@Serializable data class TripEditKey(val tripId: Long?) : NavKey
@Serializable data object PaymentMethodsKey : NavKey
/** expenseId null = new expense, copied from [copyOf] when given. */
@Serializable data class ExpenseEditKey(val tripId: Long, val expenseId: Long?, val copyOf: Long? = null) : NavKey

@Composable
fun RoamfundNav() {
    val db = db()
    val backStack = rememberNavBackStack(TripsKey)
    val back: () -> Unit = { backStack.removeLastOrNull() }
    // The last deleted expense, until the trip screen has offered Undo for it.
    var removed by remember { mutableStateOf<RemovedExpense?>(null) }

    // On launch, open the trip under way (if any) on top of the trip list.
    var routed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (routed) return@LaunchedEffect
        currentTrip(db.trips().observeAll().first(), LocalDate.now())?.let { backStack.add(TripKey(it.id)) }
        routed = true
    }
    if (!routed) return

    // A newer release on GitHub shows as a bar under every screen until downloaded or put off.
    val updates = updates()
    var release by remember { mutableStateOf<Release?>(null) }
    LaunchedEffect(Unit) { release = updates.available() }

    Column {
        NavDisplay(
            modifier = Modifier.weight(1f).then(if (release != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
            backStack = backStack,
            onBack = back,
            entryProvider = entryProvider {
                entry<TripsKey> {
                    TripListScreen(
                        onOpen = { backStack.add(TripKey(it)) },
                        onNew = { backStack.add(TripEditKey(null)) },
                        onPaymentMethods = { backStack.add(PaymentMethodsKey) },
                    )
                }
                entry<TripKey> { key ->
                    TripScreen(
                        tripId = key.tripId,
                        onBack = back,
                        onSwitchTrip = { id ->
                            back()
                            backStack.add(TripKey(id))
                        },
                        removed = removed,
                        onRemovedShown = { removed = null },
                        onEdit = { backStack.add(TripEditKey(key.tripId)) },
                        onAddExpense = { backStack.add(ExpenseEditKey(key.tripId, null)) },
                        onOpenExpense = { backStack.add(ExpenseEditKey(key.tripId, it)) },
                    )
                }
                entry<TripEditKey> { key ->
                    TripEditScreen(
                        tripId = key.tripId,
                        onBack = back,
                        onSaved = { id ->
                            back()
                            if (key.tripId == null) backStack.add(TripKey(id))
                        },
                        onDeleted = {
                            backStack.clear()
                            backStack.add(TripsKey)
                        },
                    )
                }
                entry<PaymentMethodsKey> { PaymentMethodsScreen(onBack = back) }
                entry<ExpenseEditKey> { key ->
                    ExpenseEditScreen(
                        tripId = key.tripId,
                        expenseId = key.expenseId,
                        copyOf = key.copyOf,
                        onDone = back,
                        onDuplicate = { id ->
                            back()
                            backStack.add(ExpenseEditKey(key.tripId, null, copyOf = id))
                        },
                        onDeleted = {
                            removed = it
                            back()
                        },
                    )
                }
            },
        )
        release?.let { r ->
            UpdateBar(r, onLater = { updates.later(); release = null })
        }
    }
}

@Composable
private fun UpdateBar(release: Release, onLater: () -> Unit) {
    val context = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Roamfund ${release.version} is available", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onLater) { Text("Later") }
            TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, release.url.toUri())) }) { Text("Download") }
        }
    }
}
