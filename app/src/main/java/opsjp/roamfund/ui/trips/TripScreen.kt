@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package opsjp.roamfund.ui.trips

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import opsjp.roamfund.data.export.tripCsv
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import opsjp.roamfund.data.db.Category
import opsjp.roamfund.data.db.Expense
import opsjp.roamfund.data.db.Trip
import opsjp.roamfund.db
import opsjp.roamfund.rates
import opsjp.roamfund.money.formatMoney
import opsjp.roamfund.money.summarize
import opsjp.roamfund.ui.common.dayFormat

@Composable
fun TripScreen(
    tripId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onSplit: () -> Unit,
    onStats: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenExpense: (Long) -> Unit,
) {
    val db = db()
    val trip by remember(tripId) { db.trips().observe(tripId) }.collectAsState(initial = null)
    val expenses by remember(tripId) { db.expenses().observeForTrip(tripId) }.collectAsState(initial = emptyList())
    val categories by remember { db.categories().observeAll() }.collectAsState(initial = emptyList())
    val byId = categories.associateBy { it.id }
    val travellers by remember(tripId) { db.trips().observeTravellers(tripId) }.collectAsState(initial = emptyList())
    val names = travellers.associate { it.id to it.name }

    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var menuOpen by remember { mutableStateOf(false) }

    val shares by remember(tripId) { db.expenses().observeSharesForTrip(tripId) }.collectAsState(initial = emptyList())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val t = trip
        if (uri == null || t == null) return@rememberLauncherForActivityResult
        val csv = tripCsv(t, expenses, byId, names, shares)
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(csv.toByteArray()) } }.isSuccess
            }
            Toast.makeText(context, if (ok) "CSV saved" else "Couldn't save CSV", Toast.LENGTH_LONG).show()
        }
    }

    // Download rates while likely online, so adding expenses later works offline.
    val rates = rates()
    LaunchedEffect(trip?.homeCurrency) { trip?.homeCurrency?.let { rates.refresh(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(trip?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = {
                        searching = !searching
                        if (!searching) { query = ""; categoryFilter = emptyList() }
                    }) { Icon(if (searching) Icons.Default.Close else Icons.Default.Search, if (searching) "Close search" else "Search") }
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Stats") }, onClick = { menuOpen = false; onStats() })
                        DropdownMenuItem(text = { Text("Travellers & balances") }, onClick = { menuOpen = false; onSplit() })
                        DropdownMenuItem(text = { Text("Export CSV") }, onClick = {
                            menuOpen = false
                            exportCsv.launch("${trip?.name ?: "trip"}.csv")
                        })
                        DropdownMenuItem(text = { Text("Edit trip") }, onClick = { menuOpen = false; onEdit() })
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddExpense,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Expense") },
            )
        },
    ) { padding ->
        val t = trip ?: return@Scaffold
        val filtering = searching && (query.isNotBlank() || categoryFilter.isNotEmpty())
        val shown = if (!filtering) expenses else expenses.filter { e ->
            val text = listOfNotNull(e.note, byId[e.categoryId]?.name, e.paymentMethod, names[e.paidById], e.currency).joinToString(" ")
            text.contains(query.trim(), ignoreCase = true) && (categoryFilter.isEmpty() || e.categoryId in categoryFilter)
        }
        val days = shown.groupBy { it.date }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 88.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item { SummaryCard(t, expenses) }
            if (searching) {
                item {
                    SearchBar(
                        query = query,
                        onQuery = { query = it },
                        categories = categories.filter { c -> expenses.any { it.categoryId == c.id } },
                        selected = categoryFilter,
                        onSelected = { categoryFilter = it },
                    )
                }
                if (filtering) {
                    item {
                        Text(
                            "${shown.size} of ${expenses.size} expenses · ${formatMoney(shown.sumOf { it.homeAmountMinor }, t.homeCurrency)}",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                }
            }
            if (expenses.isEmpty()) {
                item { Text("No expenses yet", Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            days.forEach { (date, list) ->
                item(key = "day-$date") { DayHeader(date, list.sumOf { it.homeAmountMinor }, t.homeCurrency) }
                items(list, key = { it.id }) { e -> ExpenseRow(e, byId[e.categoryId], names[e.paidById], t.homeCurrency, onClick = { onOpenExpense(e.id) }) }
            }
        }
    }
}

@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, categories: List<Category>, selected: List<Long>, onSelected: (List<Long>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text("Search notes, categories, people") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.forEach { c ->
                val on = c.id in selected
                FilterChip(selected = on, onClick = { onSelected(if (on) selected - c.id else selected + c.id) }, label = { Text("${c.emoji} ${c.name}") })
            }
        }
    }
}

@Composable
private fun SummaryCard(trip: Trip, expenses: List<Expense>) {
    val s = summarize(trip.budgetMinor, trip.startDate, trip.endDate, LocalDate.now(), expenses.map { it.homeAmountMinor })
    val c = trip.homeCurrency
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Spent", style = MaterialTheme.typography.labelMedium)
            Text(formatMoney(s.spent, c), style = MaterialTheme.typography.headlineMedium)
            Row {
                s.remaining?.let { Stat("Remaining", formatMoney(it, c), Modifier.weight(1f), negative = it < 0) }
                Stat("Daily average", s.dailyAverage?.let { formatMoney(it, c) } ?: "—", Modifier.weight(1f))
                s.remainingPerDay?.let { Stat("Left per day", formatMoney(it, c), Modifier.weight(1f), negative = it < 0) }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, negative: Boolean = false) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            color = if (negative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun DayHeader(date: LocalDate, total: Long, currency: String) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)) {
        Text(date.format(dayFormat), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Text(formatMoney(total, currency), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ExpenseRow(e: Expense, category: Category?, paidBy: String?, home: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(category?.emoji ?: "•", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(category?.name ?: "Uncategorised", style = MaterialTheme.typography.bodyLarge)
            val sub = listOfNotNull(e.note.ifBlank { null }, paidBy?.let { "$it paid" }, e.paymentMethod, if (e.receiptFile != null) "📎" else null).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(formatMoney(e.amountMinor, e.currency), style = MaterialTheme.typography.bodyLarge)
            if (e.currency != home) {
                Text(formatMoney(e.homeAmountMinor, home), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
