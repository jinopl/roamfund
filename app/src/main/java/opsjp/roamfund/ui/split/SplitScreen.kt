@file:OptIn(ExperimentalMaterial3Api::class)

package opsjp.roamfund.ui.split

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import opsjp.roamfund.data.db.Traveller
import opsjp.roamfund.db
import opsjp.roamfund.money.SplitExpense
import opsjp.roamfund.money.formatMoney
import opsjp.roamfund.money.settle
import opsjp.roamfund.money.splitTotals

@Composable
fun SplitScreen(tripId: Long, onBack: () -> Unit) {
    val db = db()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trip by remember(tripId) { db.trips().observe(tripId) }.collectAsState(initial = null)
    val travellers by remember(tripId) { db.trips().observeTravellers(tripId) }.collectAsState(initial = emptyList())
    val expenses by remember(tripId) { db.expenses().observeForTrip(tripId) }.collectAsState(initial = emptyList())
    val shares by remember(tripId) { db.expenses().observeSharesForTrip(tripId) }.collectAsState(initial = emptyList())

    var newName by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Traveller?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Travellers & balances") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        val home = trip?.homeCurrency ?: return@Scaffold
        val names = travellers.associate { it.id to it.name }
        val sharesByExpense = shares.groupBy { it.expenseId }
        val split = expenses.mapNotNull { e ->
            val paidBy = e.paidById ?: return@mapNotNull null
            val s = sharesByExpense[e.id] ?: return@mapNotNull null
            SplitExpense(paidBy, e.homeAmountMinor, s.associate { it.travellerId to it.shareMinor })
        }
        val totals = splitTotals(split)

        Column(
            Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Travellers", style = MaterialTheme.typography.titleMedium)
            travellers.forEach { t ->
                Text(t.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().clickable { editing = t }.padding(vertical = 8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Add traveller") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.weight(1f),
                )
                Button(enabled = newName.isNotBlank(), onClick = {
                    val name = newName.trim()
                    newName = ""
                    scope.launch { db.trips().upsertTraveller(Traveller(tripId = tripId, name = name)) }
                }) { Text("Add") }
            }
            if (travellers.size < 2) {
                Text(
                    "Add at least two travellers to split expenses.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }

            HorizontalDivider()
            Text("Balances", style = MaterialTheme.typography.titleMedium)
            travellers.forEach { t ->
                val tt = totals[t.id]
                val balance = tt?.balance ?: 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Paid ${formatMoney(tt?.paid ?: 0, home)} · share ${formatMoney(tt?.share ?: 0, home)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        (if (balance > 0) "+" else "") + formatMoney(balance, home),
                        color = when {
                            balance > 0 -> MaterialTheme.colorScheme.primary
                            balance < 0 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            HorizontalDivider()
            Text("Settle up", style = MaterialTheme.typography.titleMedium)
            val transfers = settle(totals.mapValues { it.value.balance })
            if (transfers.isEmpty()) Text("All settled", color = MaterialTheme.colorScheme.onSurfaceVariant)
            transfers.forEach { tr ->
                Row {
                    Text("${names[tr.from]} pays ${names[tr.to]}", modifier = Modifier.weight(1f))
                    Text(formatMoney(tr.amount, home), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }

    editing?.let { t ->
        var name by rememberSaveable(t.id) { mutableStateOf(t.name) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Traveller") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    scope.launch { db.trips().upsertTraveller(t.copy(name = name.trim())) }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (db.trips().travellerUses(t.id) > 0) {
                            Toast.makeText(context, "${t.name} is in some expenses, so can't be removed", Toast.LENGTH_LONG).show()
                        } else {
                            db.trips().deleteTraveller(t)
                        }
                    }
                    editing = null
                }) { Text("Remove") }
            },
        )
    }
}
