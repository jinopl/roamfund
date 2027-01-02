@file:OptIn(ExperimentalMaterial3Api::class)

package opsjp.roamfund.ui.trips

import opsjp.roamfund.updates
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import java.time.LocalDateTime
import opsjp.roamfund.data.backup.BackupProblem
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import opsjp.roamfund.ui.common.BudgetRing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.launch
import opsjp.roamfund.backups
import opsjp.roamfund.ui.common.ConfirmDialog
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import opsjp.roamfund.data.db.Trip
import opsjp.roamfund.db
import opsjp.roamfund.money.formatMoney
import opsjp.roamfund.money.summarize
import opsjp.roamfund.ui.common.moneyText
import androidx.compose.ui.text.buildAnnotatedString
import opsjp.roamfund.ui.common.dateFormat

@Composable
fun TripListScreen(onOpen: (Long) -> Unit, onNew: () -> Unit, onPaymentMethods: () -> Unit) {
    val db = db()
    val trips by remember { db.trips().observeAll() }.collectAsState(initial = null)
    val totals by remember { db.expenses().observeTotals() }.collectAsState(initial = emptyList())
    val spentByTrip = totals.associate { it.tripId to it.total }

    val backups = backups()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var driveOpen by rememberSaveable { mutableStateOf(false) }
    var showCompleted by rememberSaveable { mutableStateOf(false) }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val exportTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            try {
                backups.export(uri)
                toast("Backup saved")
            } catch (e: IOException) {
                toast(problemText(e, "Couldn't save the backup. Try again, or pick another folder."))
            }
        }
    }
    val restoreFrom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> pendingRestore = uri }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Roamfund") },
                actions = {
                    trips?.let { DriveButton(hasTrips = it.isNotEmpty(), onOpen = { driveOpen = true }) }
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Payment methods") }, onClick = { menuOpen = false; onPaymentMethods() })
                        DropdownMenuItem(text = { Text("Google Drive backup") }, onClick = { menuOpen = false; driveOpen = true })
                        DropdownMenuItem(text = { Text("Back up to file") }, onClick = {
                            menuOpen = false
                            exportTo.launch("roamfund-backup-${LocalDate.now()}.zip")
                        })
                        DropdownMenuItem(text = { Text("Restore from file") }, onClick = {
                            menuOpen = false
                            restoreFrom.launch(arrayOf("application/zip", "application/octet-stream"))
                        })
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNew,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New trip") },
            )
        },
    ) { padding ->
        pendingRestore?.let { RestoreDialog(it, hasTrips = !trips.isNullOrEmpty(), onDone = { pendingRestore = null }) }
        val list = trips ?: return@Scaffold
        if (driveOpen) DriveDialog(hasTrips = list.isNotEmpty(), onDismiss = { driveOpen = false })
        if (list.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp)) {
                Greeting(list)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No trips yet", style = MaterialTheme.typography.bodyLarge)
                        TextButton(onClick = { driveOpen = true }) { Text("Restore from Google Drive") }
                    }
                }
                VersionLine()
            }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val groups = groupTrips(list, LocalDate.now())
            item(key = "greeting") { Greeting(list) }
            items(groups.open, key = { it.id }) { trip ->
                TripCard(trip, spentByTrip[trip.id] ?: 0, onClick = { onOpen(trip.id) })
            }
            if (groups.completed.isNotEmpty()) {
                item(key = "completed-header") {
                    CompletedHeader(groups.completed.size, expanded = showCompleted, onToggle = { showCompleted = !showCompleted })
                }
                if (showCompleted) {
                    items(groups.completed, key = { it.id }) { trip ->
                        TripCard(trip, spentByTrip[trip.id] ?: 0, onClick = { onOpen(trip.id) })
                    }
                }
            }
            item(key = "version") { VersionLine() }
        }
    }
}

@Composable
private fun Greeting(trips: List<Trip>) {
    Text(
        homeGreeting(trips, LocalDateTime.now()),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** "Roamfund 1.0.2 · Up to date · Check for updates": tap to check, or to download a newer release. */
@Composable
private fun VersionLine() {
    val updates = updates()
    val state by updates.state.collectAsState()
    val newer = state.newer
    val text = when {
        updates.debug -> "Roamfund Dev ${updates.current} · debug build"
        state.checking -> "Roamfund ${updates.current} · Checking for updates…"
        newer != null -> "Roamfund ${updates.current} · ${newer.version} available, tap to download"
        state.checkFailed -> "Roamfund ${updates.current} · Couldn't check for updates, tap to try again"
        state.checked -> "Roamfund ${updates.current} · Up to date · Check for updates"
        else -> "Roamfund ${updates.current} · Check for updates"
    }
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = if (newer != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
            .then(if (updates.debug) Modifier else Modifier.clickable { if (newer != null) updates.download() else updates.check() })
            .padding(vertical = 12.dp),
    )
}

@Composable
private fun RestoreDialog(uri: Uri, hasTrips: Boolean, onDone: () -> Unit) {
    val backups = backups()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    ConfirmDialog(
        title = "Restore backup?",
        text = if (hasTrips) "All trips on this phone will be replaced by the ones in the backup." else "Trips from the backup will be added.",
        confirm = "Restore",
        onDismiss = onDone,
        onConfirm = {
            scope.launch {
                val message = try {
                    "Restored ${backups.restore(uri)} trips"
                } catch (e: IOException) {
                    problemText(e, "Couldn't restore that backup. Nothing on this phone was changed.")
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                onDone()
            }
        },
    )
}

@Composable
private fun CompletedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Completed ($count)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Icon(
            if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (expanded) "Hide completed trips" else "Show completed trips",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TripCard(trip: Trip, spent: Long, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            val budget = trip.budgetMinor?.takeIf { it > 0 }
            Column(Modifier.weight(1f)) {
                Text(trip.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    trip.startDate.format(dateFormat) + (trip.endDate?.let { " – " + it.format(dateFormat) } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    buildAnnotatedString {
                        append(moneyText(spent, trip.homeCurrency))
                        append(budget?.let { " / " + formatMoney(it, trip.homeCurrency) } ?: " spent")
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
                val today = LocalDate.now()
                val perDay = summarize(budget, trip.startDate, trip.endDate, today, listOf(spent)).dailyAverage
                Text(
                    listOfNotNull(perDay?.let { formatMoney(it, trip.homeCurrency) + " a day" }, tripStatus(trip.startDate, trip.endDate, today)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (budget != null) {
                Spacer(Modifier.width(16.dp))
                BudgetRing(spent, budget, ringSize = 56.dp, stroke = 6.dp, label = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** The message written for the user when there is one, else [fallback] rather than a raw system error. */
private fun problemText(e: IOException, fallback: String) = (e as? BackupProblem)?.message ?: fallback
