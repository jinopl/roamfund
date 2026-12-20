@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package opsjp.roamfund.ui.expense

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Surface
import opsjp.roamfund.ui.icons.ContentCopy
import opsjp.roamfund.ui.common.removeExpense
import opsjp.roamfund.ui.common.RemovedExpense
import opsjp.roamfund.ui.common.categoryColor
import opsjp.roamfund.ui.common.Choice
import opsjp.roamfund.ui.common.CategoryIcon
import opsjp.roamfund.ui.payment.addMethod
import opsjp.roamfund.ui.payment.MethodNameDialog
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.AssistChip
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import opsjp.roamfund.data.cameraTarget
import opsjp.roamfund.data.db.Expense
import opsjp.roamfund.data.deleteReceipt
import opsjp.roamfund.data.importReceipt
import opsjp.roamfund.data.receiptFile
import opsjp.roamfund.data.db.RoamfundDb
import opsjp.roamfund.data.rates.RateTable
import opsjp.roamfund.db
import opsjp.roamfund.rates
import opsjp.roamfund.ui.common.dateFormat
import opsjp.roamfund.money.convert
import opsjp.roamfund.money.formatMoney
import opsjp.roamfund.money.parseMinor
import opsjp.roamfund.money.toPlain
import opsjp.roamfund.ui.common.CurrencyField
import opsjp.roamfund.ui.common.DateField


/**
 * [expenseId] edits that expense; otherwise a new one, copied from [copyOf] (dated today, no photo) when given,
 * else prefilled with the trip's last-used currency, category, payment method and payer.
 */
@Composable
fun ExpenseEditScreen(
    tripId: Long,
    expenseId: Long?,
    copyOf: Long?,
    onDone: () -> Unit,
    onDuplicate: (Long) -> Unit,
    onDeleted: (RemovedExpense) -> Unit,
) {
    val db = db()
    val rates = rates()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trip by remember(tripId) { db.trips().observe(tripId) }.collectAsState(initial = null)
    val categories by remember { db.categories().observeAll() }.collectAsState(initial = emptyList())
    val travellers by remember(tripId) { db.trips().observeTravellers(tripId) }.collectAsState(initial = emptyList())
    val methods by remember { db.paymentMethods().observeAll() }.collectAsState(initial = emptyList())
    var addingMethod by rememberSaveable { mutableStateOf(false) }

    var loaded by rememberSaveable { mutableStateOf(false) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf("") }
    var rateText by rememberSaveable { mutableStateOf("") }
    // Once the user types a rate (or the expense already has one), fresh market rates no longer overwrite it.
    var rateLocked by rememberSaveable { mutableStateOf(expenseId != null || copyOf != null) }
    var table by remember { mutableStateOf<RateTable?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var day by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var note by rememberSaveable { mutableStateOf("") }
    var payment by rememberSaveable { mutableStateOf<String?>(null) }
    var receipt by rememberSaveable { mutableStateOf<String?>(null) }
    var originalReceipt by rememberSaveable { mutableStateOf<String?>(null) }
    var showReceipt by rememberSaveable { mutableStateOf(false) }
    var paidBy by rememberSaveable { mutableStateOf<Long?>(null) }
    var splitMode by rememberSaveable { mutableStateOf(SplitMode.Equal) }
    var equalIds by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var amountTexts by rememberSaveable { mutableStateOf(mapOf<Long, String>()) }

    LaunchedEffect(expenseId) {
        if (loaded) return@LaunchedEffect
        val home = db.trips().observe(tripId).first()?.homeCurrency ?: return@LaunchedEffect
        val e = (expenseId ?: copyOf)?.let { db.expenses().get(it) }
        if (e != null) {
            amountText = toPlain(e.amountMinor, e.currency)
            currency = e.currency
            rateText = e.rateToHome.toPlainString()
            categoryId = e.categoryId
            note = e.note
            payment = e.paymentMethod
            if (expenseId != null) {
                day = e.date.toEpochDay()
                receipt = e.receiptFile
                originalReceipt = e.receiptFile
            }
            val shares = db.expenses().shares(e.id)
            paidBy = e.paidById.takeIf { shares.isNotEmpty() }
            equalIds = shares.map { it.travellerId }
            if (shares.isNotEmpty() && shares.maxOf { it.shareMinor } - shares.minOf { it.shareMinor } > 1) {
                splitMode = SplitMode.Amounts
                amountTexts = shares.associate { it.travellerId to toPlain(it.shareMinor, e.currency) }
            }
        } else {
            val last = db.expenses().lastForTrip(tripId)
            currency = last?.currency ?: home
            categoryId = last?.categoryId
            payment = last?.paymentMethod
            // Group trip: the last payer (else the first traveller) pays, split equally between everyone.
            val people = db.trips().travellers(tripId)
            if (people.size >= 2) {
                paidBy = last?.paidById?.takeIf { id -> people.any { it.id == id } } ?: people.first().id
                equalIds = people.map { it.id }
            }
        }
        loaded = true
    }

    // Saved rates first (works offline), then a fresh download if they are old.
    LaunchedEffect(trip?.homeCurrency, loaded) {
        val home = trip?.homeCurrency ?: return@LaunchedEffect
        if (!loaded) return@LaunchedEffect
        table = rates.cached(home)
        if (!rateLocked) rateText = suggestedRate(currency, table, tripId, db)
        rates.refresh(home)?.let { fresh ->
            table = fresh
            if (!rateLocked) rateText = suggestedRate(currency, fresh, tripId, db)
        }
    }
    val home = trip?.homeCurrency
    if (!loaded || home == null) return

    // Replaces the current photo with one just picked or taken; an unsaved earlier pick is discarded.
    fun takeReceipt(uri: Uri) = scope.launch {
        val name = withContext(Dispatchers.IO) { runCatching { importReceipt(context, uri) }.getOrNull() }
        if (name == null) {
            Toast.makeText(context, "Couldn't read that photo", Toast.LENGTH_LONG).show()
            return@launch
        }
        if (receipt != originalReceipt) deleteReceipt(context, receipt)
        receipt = name
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::takeReceipt) }
    val cameraUri = remember { cameraTarget(context) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) takeReceipt(cameraUri) }

    // Leaving without saving drops a photo picked during this edit.
    val cancel = {
        if (receipt != originalReceipt) deleteReceipt(context, receipt)
        onDone()
    }
    BackHandler(onBack = cancel)

    val foreign = currency != home
    val amount = parseMinor(amountText, currency)
    val rate = if (foreign) rateText.trim().toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO } else BigDecimal.ONE
    val homeAmount = if (amount != null && rate != null) convert(amount, currency, rate, home) else null
    val shares = sharesFor(travellers, currency, amount, paidBy, splitMode, equalIds, amountTexts)
    // What still stops Save, said in the Save bar.
    val missing = when {
        amount == null || amount == 0L -> "Enter an amount"
        homeAmount == null -> "Enter the exchange rate"
        categoryId == null -> "Pick a category"
        shares == null -> "Split doesn't add up to the amount"
        else -> null
    }
    val save: () -> Unit = {
        scope.launch {
            db.expenses().save(
                Expense(
                    id = expenseId ?: 0,
                    tripId = tripId,
                    amountMinor = amount!!,
                    currency = currency,
                    rateToHome = rate!!,
                    homeAmountMinor = homeAmount!!,
                    date = LocalDate.ofEpochDay(day),
                    categoryId = categoryId,
                    note = note.trim(),
                    paymentMethod = payment,
                    receiptFile = receipt,
                    paidById = paidBy.takeIf { shares!!.isNotEmpty() },
                ),
                shares!!,
            )
            if (originalReceipt != receipt) deleteReceipt(context, originalReceipt)
            onDone()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (expenseId == null) "New expense" else "Edit expense") },
                navigationIcon = { IconButton(onClick = cancel) { Icon(Icons.Default.Close, "Cancel") } },
                actions = {
                    if (expenseId != null) {
                        IconButton(onClick = {
                            if (receipt != originalReceipt) deleteReceipt(context, receipt)
                            onDuplicate(expenseId)
                        }) { Icon(Icons.Default.ContentCopy, "Duplicate expense") }
                        IconButton(onClick = {
                            scope.launch {
                                if (receipt != originalReceipt) deleteReceipt(context, receipt)
                                db.expenses().get(expenseId)?.let { onDeleted(removeExpense(db, it)) }
                            }
                        }) { Icon(Icons.Default.Delete, "Delete expense") }
                    }
                },
            )
        },
        bottomBar = { SaveBar(missing, onSave = save) },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount") },
                    isError = amountText.isNotBlank() && amount == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(2f),
                )
                CurrencyField("Currency", currency, onPick = { picked ->
                    if (picked != currency) {
                        currency = picked
                        rateLocked = false
                        scope.launch { rateText = suggestedRate(picked, table, tripId, db) }
                    }
                }, modifier = Modifier.weight(1f))
            }
            if (foreign) {
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it; rateLocked = true },
                    label = { Text("1 $currency = ? $home") },
                    isError = rateText.isNotBlank() && rate == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = {
                        val market = table?.toBase(currency)
                        val source = if (market != null && rate != null && rate.compareTo(market) == 0) {
                            "Market rate, ${table!!.updated.atZone(ZoneId.systemDefault()).toLocalDate().format(dateFormat)} · ExchangeRate-API"
                        } else {
                            "Your rate" + (market?.let { " · market ${it.toPlainString()}" } ?: "")
                        }
                        Text(listOfNotNull(homeAmount?.let { "= " + formatMoney(it, home) }, source).joinToString("\n"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Text("Category", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { c ->
                    Choice(
                        selected = categoryId == c.id,
                        onClick = { categoryId = c.id },
                        label = c.name,
                        icon = { CategoryIcon(c) },
                        tint = categoryColor(c),
                    )
                }
            }

            DateField("Date", LocalDate.ofEpochDay(day), { it?.let { d -> day = d.toEpochDay() } }, Modifier.fillMaxWidth())

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Paid with", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // A removed method still shows on expenses that used it.
                (methods.map { it.name } + listOfNotNull(payment)).distinct().forEach { m ->
                    Choice(selected = payment == m, onClick = { payment = if (payment == m) null else m }, label = m)
                }
                AssistChip(
                    onClick = { addingMethod = true },
                    label = { Text("Add") },
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }

            if (travellers.size >= 2) {
                SplitSection(
                    travellers = travellers,
                    currency = currency,
                    amount = amount,
                    paidBy = paidBy,
                    onPaidBy = {
                        paidBy = it
                        // An expense saved before the trip had travellers has nobody to split with yet: start with everyone.
                        if (equalIds.isEmpty()) equalIds = travellers.map { t -> t.id }
                    },
                    mode = splitMode,
                    onMode = { splitMode = it },
                    equalIds = equalIds,
                    onEqualIds = { equalIds = it },
                    amountTexts = amountTexts,
                    onAmountTexts = { amountTexts = it },
                )
            }

            Text("Receipt", style = MaterialTheme.typography.labelLarge)
            val current = receipt
            if (current != null) {
                ReceiptThumb(current, onClick = { showReceipt = true })
                TextButton(onClick = {
                    if (current != originalReceipt) deleteReceipt(context, current)
                    receipt = null
                }) { Text("Remove photo") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { takePhoto.launch(cameraUri) }) { Text("Take photo") }
                OutlinedButton(onClick = {
                    pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Choose photo") }
            }
        }
    }

    if (showReceipt && receipt != null) {
        Dialog(onDismissRequest = { showReceipt = false }) {
            ReceiptImage(receipt!!, Modifier.fillMaxWidth().clickable { showReceipt = false })
        }
    }

    if (addingMethod) {
        MethodNameDialog(title = "New payment method", initial = "", onDismiss = { addingMethod = false }, onSave = { name ->
            addMethod(db, name).also { if (it == null) { payment = name; addingMethod = false } }
        })
    }
}

@Composable
private fun ReceiptThumb(name: String, onClick: () -> Unit) {
    ReceiptImage(name, Modifier.height(160.dp).width(120.dp).clickable(onClick = onClick), ContentScale.Crop)
}

@Composable
private fun ReceiptImage(name: String, modifier: Modifier, scale: ContentScale = ContentScale.Fit) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, name) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(receiptFile(context, name).path) }
    }
    bitmap?.let { Image(it.asImageBitmap(), contentDescription = "Receipt", modifier = modifier, contentScale = scale) }
}

/** Market rate when known, else the last rate used for this currency on the trip, else empty. */
private suspend fun suggestedRate(currency: String, table: RateTable?, tripId: Long, db: RoamfundDb): String =
    (table?.toBase(currency) ?: db.expenses().lastRate(tripId, currency))?.toPlainString() ?: ""

/** Save stays in reach above the keyboard; while it can't be used, it says why. */
@Composable
private fun SaveBar(missing: String?, onSave: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            missing?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(enabled = missing == null, onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Save") }
        }
    }
}
