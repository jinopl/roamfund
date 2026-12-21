package opsjp.roamfund.ui.split

import opsjp.roamfund.ui.common.ConfirmDialog
import opsjp.roamfund.money.Transfer
import opsjp.roamfund.data.db.Expense
import java.time.LocalDate
import java.math.BigDecimal
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
/** Travellers, balances and settle-up for one trip, shown as a tab of the trip screen. */
fun SplitTab(tripId: Long, padding: PaddingValues) {
    val db = db()
    val scope = rememberCoroutineScope()
    val trip by remember(tripId) { db.trips().observe(tripId) }.collectAsState(initial = null)
    val travellers by remember(tripId) { db.trips().observeTravellers(tripId) }.collectAsState(initial = emptyList())
    val expenses by remember(tripId) { db.expenses().observeForTrip(tripId) }.collectAsState(initial = emptyList())
    val shares by remember(tripId) { db.expenses().observeSharesForTrip(tripId) }.collectAsState(initial = emptyList())

    var newName by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Traveller?>(null) }
    var recording by remember { mutableStateOf<Transfer?>(null) }

    run {
        val home = trip?.homeCurrency ?: return@run
        val names = travellers.associate { it.id to it.name }
        val sharesByExpense = shares.groupBy { it.expenseId }
        val split = expenses.mapNotNull { e ->
            val paidBy = e.paidById ?: return@mapNotNull null
            val s = sharesByExpense[e.id] ?: return@mapNotNull null
            e to SplitExpense(paidBy, e.homeAmountMinor, s.associate { it.travellerId to it.shareMinor })
        }
        // Balances count settle-up payments; "paid" and "share" describe spending only.
        val totals = splitTotals(split.map { it.second })
        val spendTotals = splitTotals(split.filter { !it.first.settlement }.map { it.second })

        Column(
            Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (travellers.size >= 2) {
                Text("Balances", style = MaterialTheme.typography.titleMedium)
                travellers.forEach { t ->
                    val tt = spendTotals[t.id]
                    val balance = totals[t.id]?.balance ?: 0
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
                    Row(
                        Modifier.fillMaxWidth().clickable(onClickLabel = "Record payment") { recording = tr }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${names[tr.from]} pays ${names[tr.to]}")
                            Text("Tap when paid", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(formatMoney(tr.amount, home), style = MaterialTheme.typography.titleSmall)
                    }
                }
                HorizontalDivider()
            }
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
                    val existing = travellers
                    scope.launch { namesToAdd(existing, name).forEach { db.trips().upsertTraveller(Traveller(tripId = tripId, name = it)) } }
                }) { Text("Add") }
            }
        }
    }

    recording?.let { tr ->
        val home = trip?.homeCurrency ?: return@let
        val names = travellers.associate { it.id to it.name }
        ConfirmDialog(
            title = "Record payment?",
            text = "${names[tr.from]} paid ${names[tr.to]} ${formatMoney(tr.amount, home)}. It shows in the expense list and doesn't count as spending.",
            confirm = "Record",
            onDismiss = { recording = null },
            onConfirm = {
                recording = null
                scope.launch {
                    db.expenses().save(
                        Expense(
                            tripId = tripId,
                            amountMinor = tr.amount,
                            currency = home,
                            rateToHome = BigDecimal.ONE,
                            homeAmountMinor = tr.amount,
                            date = LocalDate.now(),
                            categoryId = null,
                            paidById = tr.from,
                            settlement = true,
                        ),
                        mapOf(tr.to to tr.amount),
                    )
                }
            },
        )
    }

    editing?.let { TravellerDialog(it, onDismiss = { editing = null }) }
}

/** Names to save when [name] joins a trip that has [existing] travellers: splitting needs two people, so "Me" joins with the first. */
fun namesToAdd(existing: List<Traveller>, name: String): List<String> =
    if (existing.isEmpty() && !name.equals("Me", ignoreCase = true)) listOf("Me", name) else listOf(name)

/** Rename or remove a traveller; one who is in any expense stays. */
@Composable
private fun TravellerDialog(t: Traveller, onDismiss: () -> Unit) {
    val db = db()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable(t.id) { mutableStateOf(t.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Traveller") },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                scope.launch {
                    db.trips().upsertTraveller(t.copy(name = name.trim()))
                    onDismiss()
                }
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
                    onDismiss()
                }
            }) { Text("Remove") }
        },
    )
}

/**
 * Starts splitting on a solo trip: add the people travelling with you. Stays open until the trip has two
 * travellers; the trip screen then closes it and shows the Split tab.
 */
@Composable
fun SplitExpenseDialog(tripId: Long, travellers: List<Traveller>, onDismiss: () -> Unit) {
    val db = db()
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Traveller?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (travellers.isEmpty()) "Add someone travelling with you. You're added as \"Me\"." else "Add someone travelling with you.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                travellers.forEach { t ->
                    Text(t.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().clickable { editing = t }.padding(vertical = 8.dp))
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                val added = namesToAdd(travellers, name.trim())
                name = ""
                scope.launch { added.forEach { db.trips().upsertTraveller(Traveller(tripId = tripId, name = it)) } }
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    editing?.let { TravellerDialog(it, onDismiss = { editing = null }) }
}
