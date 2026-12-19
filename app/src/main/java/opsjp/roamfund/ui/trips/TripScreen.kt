@file:OptIn(ExperimentalMaterial3Api::class)

package opsjp.roamfund.ui.trips

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import opsjp.roamfund.ui.icons.SwapHoriz
import opsjp.roamfund.ui.common.removeExpense
import opsjp.roamfund.ui.common.RemovedExpense
import opsjp.roamfund.ui.common.ConfirmDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import opsjp.roamfund.ui.common.categoryColor
import opsjp.roamfund.ui.common.Choice
import opsjp.roamfund.ui.common.CategoryTile
import opsjp.roamfund.ui.common.CategoryIcon
import opsjp.roamfund.ui.stats.StatsTab
import opsjp.roamfund.ui.split.SplitTab
import opsjp.roamfund.ui.common.BudgetRing
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import opsjp.roamfund.ui.common.moneyText

@Composable
fun TripScreen(
    tripId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenExpense: (Long) -> Unit,
    onSwitchTrip: (Long) -> Unit,
    removed: RemovedExpense?,
    onRemovedShown: () -> Unit,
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
    var switching by remember { mutableStateOf(false) }
    var removingPayment by remember { mutableStateOf<Expense?>(null) }
    val allTrips by remember { db.trips().observeAll() }.collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }

    val shares by remember(tripId) { db.expenses().observeSharesForTrip(tripId) }.collectAsState(initial = emptyList())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // Undo for a deleted expense or payment; the receipt photo goes only once Undo is no longer offered.
    fun offerUndo(r: RemovedExpense, message: String) = scope.launch {
        var restored = false
        try {
            if (snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                r.restore(db)
                restored = true
            }
        } finally {
            if (!restored) r.forget(context)
        }
    }
    LaunchedEffect(removed) {
        removed?.let {
            onRemovedShown()
            offerUndo(it, "Expense deleted")
        }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val t = trip
        if (uri == null || t == null) return@rememberLauncherForActivityResult
        val csv = tripCsv(t, expenses.filter { !it.settlement }, byId, names, shares)
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(csv.toByteArray()) } }.isSuccess
            }
            snackbar.showSnackbar(if (ok) "CSV saved" else "Couldn't save the CSV there. Try another folder, like Downloads.")
        }
    }

    // Download rates while likely online, so adding expenses later works offline.
    val rates = rates()
    LaunchedEffect(trip?.homeCurrency) { trip?.homeCurrency?.let { rates.refresh(it) } }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        // Tap the trip name to jump to another trip.
                        val others = groupTrips(allTrips, LocalDate.now()).let { it.open + it.completed }.filter { it.id != tripId }
                        Row(
                            Modifier.clickable(onClickLabel = "Switch trip") { switching = true },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(trip?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(expanded = switching, onDismissRequest = { switching = false }) {
                            others.forEach { other ->
                                DropdownMenuItem(text = { Text(other.name) }, onClick = { switching = false; onSwitchTrip(other.id) })
                            }
                            if (others.isNotEmpty()) HorizontalDivider()
                            DropdownMenuItem(text = { Text("All trips") }, onClick = { switching = false; onBack() })
                        }
                    },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                    actions = {
                        if (tab == 0) IconButton(onClick = {
                            searching = !searching
                            if (!searching) { query = ""; categoryFilter = emptyList() }
                        }) { Icon(if (searching) Icons.Default.Close else Icons.Default.Search, if (searching) "Close search" else "Search") }
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Export CSV") }, onClick = {
                                menuOpen = false
                                exportCsv.launch("${trip?.name ?: "trip"}.csv")
                            })
                            DropdownMenuItem(text = { Text("Edit trip") }, onClick = { menuOpen = false; onEdit() })
                        }
                    },
                )
                PrimaryTabRow(selectedTabIndex = tab) {
                    TRIP_TABS.forEachIndexed { i, label ->
                        Tab(
                            selected = tab == i,
                            onClick = { tab = i },
                            text = { Text(label) },
                            selectedContentColor = MaterialTheme.colorScheme.primary,
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (tab == 0) FloatingActionButton(onClick = onAddExpense) { Icon(Icons.Default.Add, contentDescription = "Add expense") }
        },
    ) { padding ->
        when (tab) {
            1 -> { StatsTab(tripId, padding); return@Scaffold }
            2 -> { SplitTab(tripId, padding); return@Scaffold }
        }
        val t = trip ?: return@Scaffold
        val spending = expenses.filter { !it.settlement }
        val sharesByExpense = shares.groupBy { it.expenseId }
        val filtering = searching && (query.isNotBlank() || categoryFilter.isNotEmpty())
        // Searching finds spending only; settle-up payments show in the plain list.
        val shown = if (!filtering) expenses else spending.filter { e ->
            val text = listOfNotNull(e.note, byId[e.categoryId]?.name, e.paymentMethod, names[e.paidById], e.currency).joinToString(" ")
            text.contains(query.trim(), ignoreCase = true) && (categoryFilter.isEmpty() || e.categoryId in categoryFilter)
        }
        val days = shown.groupBy { it.date }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 88.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item { SummaryCard(t, spending) }
            if (searching) {
                item {
                    SearchBar(
                        query = query,
                        onQuery = { query = it },
                        categories = categories.filter { c -> spending.any { it.categoryId == c.id } },
                        selected = categoryFilter,
                        onSelected = { categoryFilter = it },
                    )
                }
                if (filtering && shown.isEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("No expenses match", style = MaterialTheme.typography.bodyLarge)
                            TextButton(onClick = { query = ""; categoryFilter = emptyList() }) { Text("Clear search") }
                        }
                    }
                } else if (filtering) {
                    item {
                        Text(
                            "${shown.size} of ${spending.size} expenses · ${formatMoney(shown.sumOf { it.homeAmountMinor }, t.homeCurrency)}",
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
                item(key = "day-$date") { DayHeader(date, list.filter { !it.settlement }.sumOf { it.homeAmountMinor }, t.homeCurrency) }
                items(list, key = { it.id }) { e ->
                    if (e.settlement) {
                        val to = sharesByExpense[e.id]?.firstOrNull()?.let { names[it.travellerId] }
                        PaymentRow(e, names[e.paidById], to, onClick = { removingPayment = e })
                    } else {
                        ExpenseRow(e, byId[e.categoryId], names[e.paidById], t.homeCurrency, onClick = { onOpenExpense(e.id) })
                    }
                }
            }
        }
    }

    removingPayment?.let { e ->
        ConfirmDialog(
            title = "Remove this payment?",
            text = "Balances go back to how they were before it was recorded.",
            confirm = "Remove",
            onDismiss = { removingPayment = null },
            onConfirm = {
                removingPayment = null
                scope.launch { offerUndo(removeExpense(db, e), "Payment removed") }
            },
        )
    }
}

private val TRIP_TABS = listOf("Expenses", "Stats", "Balances")

@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, categories: List<Category>, selected: List<Long>, onSelected: (List<Long>) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text("Search notes, categories, people") },
            singleLine = true,
            trailingIcon = {
                if (query.isNotEmpty() || selected.isNotEmpty()) {
                    IconButton(onClick = { onQuery(""); onSelected(emptyList()) }) { Icon(Icons.Default.Close, "Clear search") }
                }
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        // One scrolling row, so the results stay near the top.
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories, key = { it.id }) { c ->
                val on = c.id in selected
                Choice(selected = on, onClick = { onSelected(if (on) selected - c.id else selected + c.id) }, label = c.name, icon = { CategoryIcon(c) }, tint = categoryColor(c))
            }
        }
    }
}

@Composable
private fun SummaryCard(trip: Trip, expenses: List<Expense>) {
    val today = LocalDate.now()
    val s = summarize(trip.budgetMinor, trip.startDate, trip.endDate, today, expenses.map { it.homeAmountMinor })
    val c = trip.homeCurrency
    val over = s.remaining != null && s.remaining < 0
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tripStatus(trip.startDate, trip.endDate, today), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                trip.budgetMinor?.takeIf { it > 0 }?.let { budget ->
                    BudgetRing(s.spent, budget)
                    Spacer(Modifier.width(16.dp))
                }
                Column {
                    Text("Spent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(moneyText(s.spent, c), style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"))
                }
            }
            Row {
                s.remaining?.let {
                    if (over) Stat("Over by", formatMoney(-it, c), Modifier.weight(1f), negative = true)
                    else Stat("Remaining", formatMoney(it, c), Modifier.weight(1f))
                }
                Stat(
                    "Daily average",
                    s.dailyAverage?.let { formatMoney(it, c) } ?: "—",
                    Modifier.weight(1f),
                    negative = s.dailyAverage != null && s.dailyBudget != null && s.dailyAverage > s.dailyBudget,
                    note = s.dailyBudget?.let { "of ${formatMoney(it, c)} a day" },
                )
                // Once over budget there is nothing left to spread over the remaining days.
                s.remainingPerDay?.takeIf { !over }?.let { Stat("Left per day", formatMoney(it, c), Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, negative: Boolean = false, note: String? = null) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            color = if (negative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
        CategoryTile(category)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val categoryName = category?.name ?: "Uncategorised"
            Text(e.note.ifBlank { categoryName }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(categoryName.takeIf { e.note.isNotBlank() }, paidBy?.let { "$it paid" }, e.paymentMethod, if (e.receiptFile != null) "📎" else null).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(moneyText(e.amountMinor, e.currency), style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"))
            if (e.currency != home) {
                Text(formatMoney(e.homeAmountMinor, home), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A settle-up payment between travellers: not spending, so muted and outside the day's total. */
@Composable
private fun PaymentRow(e: Expense, from: String?, to: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Remove payment", onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.SwapHoriz, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${from ?: "Someone"} paid ${to ?: "someone"}", style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Settle-up payment", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(moneyText(e.amountMinor, e.currency), style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
