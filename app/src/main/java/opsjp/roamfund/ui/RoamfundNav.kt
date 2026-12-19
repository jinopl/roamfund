package opsjp.roamfund.ui

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import kotlinx.serialization.Serializable
import opsjp.roamfund.ui.expense.ExpenseEditScreen
import opsjp.roamfund.ui.split.SplitScreen
import opsjp.roamfund.ui.stats.StatsScreen
import opsjp.roamfund.ui.trips.TripEditScreen
import opsjp.roamfund.ui.trips.TripListScreen
import opsjp.roamfund.ui.trips.TripScreen

@Serializable data object TripsKey : NavKey
@Serializable data class TripKey(val tripId: Long) : NavKey
/** tripId null = new trip. */
@Serializable data class TripEditKey(val tripId: Long?) : NavKey
@Serializable data class SplitKey(val tripId: Long) : NavKey
@Serializable data class StatsKey(val tripId: Long) : NavKey
/** expenseId null = new expense. */
@Serializable data class ExpenseEditKey(val tripId: Long, val expenseId: Long?) : NavKey

@Composable
fun RoamfundNav() {
    val backStack = rememberNavBackStack(TripsKey)
    val back: () -> Unit = { backStack.removeLastOrNull() }

    NavDisplay(
        backStack = backStack,
        onBack = back,
        entryProvider = entryProvider {
            entry<TripsKey> {
                TripListScreen(
                    onOpen = { backStack.add(TripKey(it)) },
                    onNew = { backStack.add(TripEditKey(null)) },
                )
            }
            entry<TripKey> { key ->
                TripScreen(
                    tripId = key.tripId,
                    onBack = back,
                    onEdit = { backStack.add(TripEditKey(key.tripId)) },
                    onSplit = { backStack.add(SplitKey(key.tripId)) },
                    onStats = { backStack.add(StatsKey(key.tripId)) },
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
            entry<SplitKey> { key -> SplitScreen(tripId = key.tripId, onBack = back) }
            entry<StatsKey> { key -> StatsScreen(tripId = key.tripId, onBack = back) }
            entry<ExpenseEditKey> { key ->
                ExpenseEditScreen(tripId = key.tripId, expenseId = key.expenseId, onDone = back)
            }
        },
    )
}
