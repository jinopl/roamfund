@file:OptIn(ExperimentalMaterial3Api::class)

package opsjp.roamfund.ui.trips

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import opsjp.roamfund.data.db.Trip
import opsjp.roamfund.data.deleteReceipt
import opsjp.roamfund.db
import opsjp.roamfund.money.parseMinor
import opsjp.roamfund.money.toPlain
import opsjp.roamfund.ui.common.ConfirmDialog
import opsjp.roamfund.ui.common.CurrencyField
import opsjp.roamfund.ui.common.DateField

@Composable
fun TripEditScreen(tripId: Long?, onBack: () -> Unit, onSaved: (Long) -> Unit, onDeleted: () -> Unit) {
    val db = db()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loaded by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf("") }
    var budgetText by rememberSaveable { mutableStateOf("") }
    var startDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var endDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var hasExpenses by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(tripId) {
        if (loaded) return@LaunchedEffect
        val trip = tripId?.let { db.trips().observe(it).first() }
        if (trip != null) {
            name = trip.name
            currency = trip.homeCurrency
            budgetText = trip.budgetMinor?.let { toPlain(it, trip.homeCurrency) } ?: ""
            startDay = trip.startDate.toEpochDay()
            endDay = trip.endDate?.toEpochDay()
            hasExpenses = db.expenses().countForTrip(trip.id) > 0
        } else {
            // New trip: reuse the last trip's home currency, else the phone's.
            currency = db.trips().observeAll().first().firstOrNull()?.homeCurrency
                ?: runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrDefault("INR")
        }
        loaded = true
    }
    if (!loaded) return

    val budget = if (budgetText.isBlank()) null else parseMinor(budgetText, currency)
    val budgetError = budgetText.isNotBlank() && (budget == null || budget <= 0)
    val datesError = endDay != null && endDay!! < startDay
    val canSave = name.isNotBlank() && !budgetError && !datesError

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (tripId == null) "New trip" else "Edit trip") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (tripId != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete trip") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Trip name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            CurrencyField(
                label = "Home currency",
                code = currency,
                onPick = { currency = it },
                enabled = !hasExpenses,
                modifier = Modifier.fillMaxWidth(),
            )
            if (hasExpenses) {
                Text(
                    "Home currency can't change once the trip has expenses.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = budgetText,
                onValueChange = { budgetText = it },
                label = { Text("Budget in $currency (optional)") },
                isError = budgetError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateField("Start", LocalDate.ofEpochDay(startDay), { it?.let { d -> startDay = d.toEpochDay() } }, Modifier.weight(1f))
                DateField("End (optional)", endDay?.let(LocalDate::ofEpochDay), { endDay = it?.toEpochDay() }, Modifier.weight(1f), clearable = true)
            }
            if (datesError) Text("End date is before the start date.", color = MaterialTheme.colorScheme.error)
            Button(
                enabled = canSave,
                onClick = {
                    scope.launch {
                        val trip = Trip(
                            id = tripId ?: 0,
                            name = name.trim(),
                            homeCurrency = currency,
                            budgetMinor = budget,
                            startDate = LocalDate.ofEpochDay(startDay),
                            endDate = endDay?.let(LocalDate::ofEpochDay),
                        )
                        val newId = db.trips().upsert(trip)
                        onSaved(tripId ?: newId)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
        }
    }

    if (confirmDelete && tripId != null) {
        ConfirmDialog(
            title = "Delete trip?",
            text = "\"$name\" and all its expenses and receipt photos will be deleted.",
            confirm = "Delete",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                scope.launch {
                    db.expenses().receiptsForTrip(tripId).forEach { deleteReceipt(context, it) }
                    db.trips().observe(tripId).first()?.let { db.trips().delete(it) }
                    onDeleted()
                }
            },
        )
    }
}
