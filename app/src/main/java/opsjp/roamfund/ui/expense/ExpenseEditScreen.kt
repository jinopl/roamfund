@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package opsjp.roamfund.ui.expense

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
import androidx.compose.material3.FilterChip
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
import opsjp.roamfund.ui.common.ConfirmDialog
import opsjp.roamfund.ui.common.CurrencyField
import opsjp.roamfund.ui.common.DateField

private val PAYMENT_METHODS = listOf("Cash", "Card", "UPI")

@Composable
fun ExpenseEditScreen(tripId: Long, expenseId: Long?, onDone: () -> Unit) {
    val db = db()
    val rates = rates()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trip by remember(tripId) { db.trips().observe(tripId) }.collectAsState(initial = null)
    val categories by remember { db.categories().observeAll() }.collectAsState(initial = emptyList())
    val travellers by remember(tripId) { db.trips().observeTravellers(tripId) }.collectAsState(initial = emptyList())

    var loaded by rememberSaveable { mutableStateOf(false) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf("") }
    var rateText by rememberSaveable { mutableStateOf("") }
    // Once the user types a rate (or the expense already has one), fresh market rates no longer overwrite it.
    var rateLocked by rememberSaveable { mutableStateOf(expenseId != null) }
    var table by remember { mutableStateOf<RateTable?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var day by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var note by rememberSaveable { mutableStateOf("") }
    var payment by rememberSaveable { mutableStateOf<String?>(null) }
    var receipt by rememberSaveable { mutableStateOf<String?>(null) }
    var originalReceipt by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var showReceipt by rememberSaveable { mutableStateOf(false) }
    var paidBy by rememberSaveable { mutableStateOf<Long?>(null) }
    var splitMode by rememberSaveable { mutableStateOf(SplitMode.Equal) }
    var equalIds by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var amountTexts by rememberSaveable { mutableStateOf(mapOf<Long, String>()) }

    LaunchedEffect(expenseId) {
        if (loaded) return@LaunchedEffect
        val home = db.trips().observe(tripId).first()?.homeCurrency ?: return@LaunchedEffect
        val e = expenseId?.let { db.expenses().get(it) }
        if (e != null) {
            amountText = toPlain(e.amountMinor, e.currency)
            currency = e.currency
            rateText = e.rateToHome.toPlainString()
            categoryId = e.categoryId
            day = e.date.toEpochDay()
            note = e.note
            payment = e.paymentMethod
            receipt = e.receiptFile
            originalReceipt = e.receiptFile
            val shares = db.expenses().shares(e.id)
            paidBy = e.paidById.takeIf { shares.isNotEmpty() }
            equalIds = shares.map { it.travellerId }
            if (shares.isNotEmpty() && shares.maxOf { it.shareMinor } - shares.minOf { it.shareMinor } > 1) {
                splitMode = SplitMode.Amounts
                amountTexts = shares.associate { it.travellerId to toPlain(it.shareMinor, e.currency) }
            }
        } else {
            currency = db.expenses().lastCurrency(tripId) ?: home
            // Group trip: default to the first traveller paying, split equally between everyone.
            val people = db.trips().travellers(tripId)
            if (people.size >= 2) {
                paidBy = people.first().id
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
    val canSave = amount != null && amount != 0L && homeAmount != null && categoryId != null && shares != null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (expenseId == null) "New expense" else "Edit expense") },
                navigationIcon = { IconButton(onClick = cancel) { Icon(Icons.Default.Close, "Cancel") } },
                actions = {
                    if (expenseId != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete expense") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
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
                    FilterChip(
                        selected = categoryId == c.id,
                        onClick = { categoryId = c.id },
                        label = { Text("${c.emoji} ${c.name}") },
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
                PAYMENT_METHODS.forEach { m ->
                    FilterChip(selected = payment == m, onClick = { payment = if (payment == m) null else m }, label = { Text(m) })
                }
            }

            if (travellers.size >= 2) {
                SplitSection(
                    travellers = travellers,
                    currency = currency,
                    amount = amount,
                    paidBy = paidBy,
                    onPaidBy = { paidBy = it },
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

            Button(
                enabled = canSave,
                onClick = {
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
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
        }
    }

    if (showReceipt && receipt != null) {
        Dialog(onDismissRequest = { showReceipt = false }) {
            ReceiptImage(receipt!!, Modifier.fillMaxWidth().clickable { showReceipt = false })
        }
    }

    if (confirmDelete && expenseId != null) {
        ConfirmDialog(
            title = "Delete expense?",
            text = "This can't be undone.",
            confirm = "Delete",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                scope.launch {
                    db.expenses().get(expenseId)?.let { db.expenses().delete(it) }
                    deleteReceipt(context, originalReceipt)
                    if (receipt != originalReceipt) deleteReceipt(context, receipt)
                    onDone()
                }
            },
        )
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
