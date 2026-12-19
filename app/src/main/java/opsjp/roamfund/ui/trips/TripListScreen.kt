@file:OptIn(ExperimentalMaterial3Api::class)

package opsjp.roamfund.ui.trips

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import opsjp.roamfund.ui.common.dateFormat

@Composable
fun TripListScreen(onOpen: (Long) -> Unit, onNew: () -> Unit) {
    val db = db()
    val trips by remember { db.trips().observeAll() }.collectAsState(initial = null)
    val totals by remember { db.expenses().observeTotals() }.collectAsState(initial = emptyList())
    val spentByTrip = totals.associate { it.tripId to it.total }

    val backups = backups()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val exportTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            try {
                backups.export(uri)
                toast("Backup saved")
            } catch (e: IOException) {
                toast("Backup failed: ${e.message}")
            }
        }
    }
    val restoreFrom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> pendingRestore = uri }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Roamfund") },
                actions = {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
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
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No trips yet", style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(list, key = { it.id }) { trip ->
                TripCard(trip, spentByTrip[trip.id] ?: 0, onClick = { onOpen(trip.id) })
            }
        }
    }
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
                    "Restore failed: ${e.message}"
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                onDone()
            }
        },
    )
}

@Composable
private fun TripCard(trip: Trip, spent: Long, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp)) {
            Text(trip.name, style = MaterialTheme.typography.titleMedium)
            Text(
                trip.startDate.format(dateFormat) + (trip.endDate?.let { " – " + it.format(dateFormat) } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            val budget = trip.budgetMinor
            Text(
                formatMoney(spent, trip.homeCurrency) + (budget?.let { " of " + formatMoney(it, trip.homeCurrency) } ?: " spent"),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (budget != null && budget > 0) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (spent.toFloat() / budget).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (spent > budget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
