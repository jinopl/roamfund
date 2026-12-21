@file:OptIn(ExperimentalMaterial3Api::class)

package opsjp.roamfund.ui.trips

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import kotlin.math.roundToInt
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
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
import opsjp.roamfund.ui.split.SplitExpenseDialog
import opsjp.roamfund.ui.split.SplitTab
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
    // Tabs switch by tapping or by swiping the page sideways. Split shows once the trip has two travellers.
    val splitting = travellers.size >= 2
    val tabs = if (splitting) TRIP_TABS else TRIP_TABS.take(2)
    val pager = rememberPagerState { tabs.size }
    // When the Split tab goes, the pager can still be on it for a frame.
    val tab = pager.currentPage.coerceAtMost(tabs.lastIndex)
    // "Split expense" on a solo trip asks who's travelling with you.
    var addingTravellers by rememberSaveable { mutableStateOf(false) }
    var hadSplit by remember { mutableStateOf(false) }
    LaunchedEffect(splitting) {
        // The second traveller just joined from the dialog: show where splitting lives now.
        if (splitting && addingTravellers) {
            addingTravellers = false
            pager.animateScrollToPage(SPLIT_TAB)
        }
        // The Split tab went away (travellers removed): back to the expenses.
        if (!splitting && hadSplit) pager.scrollToPage(0)
        hadSplit = splitting
    }

    val shares by remember(tripId) { db.expenses().observeSharesForTrip(tripId) }.collectAsState(initial = emptyList())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val splitExpense: () -> Unit = {
        if (splitting) {
            scope.launch { pager.animateScrollToPage(SPLIT_TAB) }
        } else {
            addingTravellers = true
        }
    }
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
                            DropdownMenuItem(text = { Text("Split expense") }, onClick = { menuOpen = false; splitExpense() })
                        }
                    },
                )
                PrimaryTabRow(selectedTabIndex = tab) {
                    tabs.forEachIndexed { i, label ->
                        Tab(
                            selected = tab == i,
                            onClick = { scope.launch { pager.animateScrollToPage(i) } },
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
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, verticalAlignment = Alignment.Top) { page ->
            when (page) {
                1 -> StatsTab(tripId, padding, onSplit = if (splitting) null else ({ addingTravellers = true }))
                SPLIT_TAB -> SplitTab(tripId, padding)
                else -> {
                    val t = trip ?: return@HorizontalPager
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
            }
        }
    }

    if (addingTravellers && !splitting) {
        SplitExpenseDialog(tripId, travellers, onDismiss = { addingTravellers = false })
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

private val TRIP_TABS = listOf("Expenses", "Stats", "Split")
private const val SPLIT_TAB = 2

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

/** Trip status, then two tiles: the whole trip against its budget, and today against the daily plan. */
@Composable
private fun SummaryCard(trip: Trip, expenses: List<Expense>) {
    val today = LocalDate.now()
    val s = summarize(trip.budgetMinor, trip.startDate, trip.endDate, today, expenses.map { it.homeAmountMinor })
    val c = trip.homeCurrency
    val budget = trip.budgetMinor?.takeIf { it > 0 }
    val underWay = today >= trip.startDate && (trip.endDate == null || today <= trip.endDate)
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tripStatus(trip.startDate, trip.endDate, today), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("Trip", Modifier.weight(1f)) {
                val over = s.remaining != null && s.remaining < 0
                TileAmount(moneyText(s.spent, c), negative = over)
                if (budget != null) {
                    TileNote("of ${formatMoney(budget, c)}")
                    TileBar(s.spent.toFloat() / budget, over)
                    val percent = "${(s.spent * 100.0 / budget).roundToInt()}%"
                    if (over) TileNote("Over by ${formatMoney(-s.remaining!!, c)} · $percent", negative = true)
                    else TileNote("${formatMoney(s.remaining!!, c)} left · $percent")
                }
            }
            if (underWay) {
                val spentToday = expenses.filter { it.date == today }.sumOf { it.homeAmountMinor }
                val plan = s.dailyBudget
                val over = plan != null && spentToday > plan
                Tile("Today", Modifier.weight(1f)) {
                    TileAmount(moneyText(spentToday, c), negative = over)
                    if (plan != null) {
                        TileNote("of ${formatMoney(plan, c)}")
                        TileBar(if (plan > 0) spentToday.toFloat() / plan else 1f, over)
                        TileNote(if (over) "${formatMoney(spentToday - plan, c)} over today" else "${formatMoney(plan - spentToday, c)} left today", negative = over)
                    } else {
                        s.dailyAverage?.let { TileNote("${formatMoney(it, c)} a day on average") }
                    }
                }
            } else if (s.dailyAverage != null || s.dailyBudget != null) {
                // Before or after the trip there is no "today": show the pace instead.
                val avg = s.dailyAverage
                val plan = s.dailyBudget
                Tile(if (avg != null) "Daily average" else "Daily budget", Modifier.weight(1f)) {
                    TileAmount(moneyText(avg ?: plan!!, c), negative = avg != null && plan != null && avg > plan)
                    if (avg != null && plan != null) TileNote("of ${formatMoney(plan, c)} a day")
                }
            }
        }
    }
}

/** One half of the summary: a label on top, figures below. */
@Composable
private fun Tile(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
        content()
    }
}

@Composable
private fun TileAmount(text: AnnotatedString, negative: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
        color = if (negative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
    )
}

@Composable
private fun TileNote(text: String, negative: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (negative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Thin progress bar; full and coral once over. */
@Composable
private fun TileBar(fraction: Float, over: Boolean) {
    Box(
        Modifier.padding(vertical = 6.dp).fillMaxWidth().height(6.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), MaterialTheme.shapes.extraSmall),
    ) {
        Box(
            Modifier.fillMaxWidth(if (over) 1f else fraction.coerceIn(0f, 1f)).height(6.dp)
                .background(if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall),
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
