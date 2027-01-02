package opsjp.roamfund.ui

import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ContentTransform
import opsjp.roamfund.updates
import opsjp.roamfund.data.update.UpdateState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.collectAsState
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

    // A newer release on GitHub shows as a bar under every screen until installed or put off.
    val updates = updates()
    val update by updates.state.collectAsState()
    val offerUpdate = update.newer != null && !update.later

    Column {
        NavDisplay(
            modifier = Modifier.weight(1f).then(if (offerUpdate) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
            backStack = backStack,
            onBack = back,
            // Short transitions instead of the 700 ms crossfade; Back (and the back gesture) shrinks and fades the page away.
            transitionSpec = { (slideInHorizontally(tween(300)) { it / 5 } + fadeIn(tween(300))) togetherWith fadeOut(tween(150)) },
            popTransitionSpec = { popTransform() },
            predictivePopTransitionSpec = { popTransform() },
            entryProvider = entryProvider {
                entry<TripsKey> {
                    Page {
                        TripListScreen(
                            onOpen = { backStack.add(TripKey(it)) },
                            onNew = { backStack.add(TripEditKey(null)) },
                            onPaymentMethods = { backStack.add(PaymentMethodsKey) },
                        )
                    }
                }
                entry<TripKey> { key ->
                    Page {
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
                }
                entry<TripEditKey> { key ->
                    Page {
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
                }
                entry<PaymentMethodsKey> { Page { PaymentMethodsScreen(onBack = back) } }
                entry<ExpenseEditKey> { key ->
                    Page {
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
                }
            },
        )
        if (offerUpdate) UpdateBar(update, onLater = updates::later, onInstall = updates::install)
    }
}

@Composable
private fun UpdateBar(update: UpdateState, onLater: () -> Unit, onInstall: () -> Unit) {
    val version = update.newer?.version
    val percent = update.percent
    val notes = update.newer?.notes.orEmpty()
    val hasNotes = notes.isNotEmpty() && percent == null && !update.downloadFailed
    var notesOpen by rememberSaveable { mutableStateOf(false) }
    if (notesOpen) {
        AlertDialog(
            onDismissRequest = { notesOpen = false },
            title = { Text("What's new in $version") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    notes.forEach { Row { Text("•  "); Text(it) } }
                }
            },
            confirmButton = { TextButton(onClick = { notesOpen = false; onInstall() }) { Text("Install") } },
            dismissButton = { TextButton(onClick = { notesOpen = false; onLater() }) { Text("Later") } },
        )
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).then(if (hasNotes) Modifier.clickable { notesOpen = true } else Modifier).padding(vertical = 6.dp)) {
                    Text(
                        when {
                            percent != null -> "Downloading Roamfund $version · $percent%"
                            update.downloadFailed -> "Couldn't download the update. Check your internet connection."
                            else -> "Roamfund $version is available"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (hasNotes) Text("What's new", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                if (percent == null) {
                    TextButton(onClick = onLater) { Text("Later") }
                    TextButton(onClick = onInstall) { Text(if (update.downloadFailed) "Try again" else "Install") }
                }
            }
            if (percent != null) LinearProgressIndicator(progress = { percent / 100f }, Modifier.fillMaxWidth())
        }
    }
}

private fun popTransform(): ContentTransform =
    fadeIn(tween(200)) togetherWith (scaleOut(targetScale = 0.9f, animationSpec = tween(250)) + fadeOut(tween(250)))

/** A screen in the back stack: opaque, with corners that round as it leaves (following the back gesture). */
@Composable
private fun Page(content: @Composable () -> Unit) {
    val corner by LocalNavAnimatedContentScope.current.transition.animateDp(label = "corner") {
        if (it == EnterExitState.PostExit) 32.dp else 0.dp
    }
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.background)) { content() }
}
