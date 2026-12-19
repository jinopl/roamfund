@file:OptIn(ExperimentalMaterial3Api::class)

package opsjp.roamfund.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Currency

val dayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM")
val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

/** A read-only text field that opens [onClick]; shows the field look without a keyboard. */
@Composable
fun PickerField(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            label = { Text(label) },
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (enabled) Box(Modifier.matchParentSize().clickable(onClick = onClick))
    }
}

@Composable
fun DateField(
    label: String,
    date: LocalDate?,
    onPick: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
    clearable: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    PickerField(label, date?.format(dateFormat) ?: "—", onClick = { open = true }, modifier = modifier)
    if (!open) return
    val state = rememberDatePickerState(initialSelectedDateMillis = (date ?: LocalDate.now()).toEpochDay() * DAY_MS)
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / DAY_MS)) }
                open = false
            }) { Text("OK") }
        },
        dismissButton = {
            if (clearable) TextButton(onClick = { onPick(null); open = false }) { Text("Clear") }
        },
    ) { DatePicker(state) }
}

private const val DAY_MS = 86_400_000L

private val currencies: List<Currency> =
    Currency.getAvailableCurrencies().filter { it.defaultFractionDigits >= 0 }.sortedBy { it.currencyCode }

@Composable
fun CurrencyField(label: String, code: String, onPick: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    PickerField(label, code, onClick = { open = true }, modifier = modifier, enabled = enabled)
    if (open) CurrencyDialog(onDismiss = { open = false }, onPick = { onPick(it); open = false })
}

@Composable
private fun CurrencyDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = currencies.filter {
        it.currencyCode.contains(query, ignoreCase = true) || it.displayName.contains(query, ignoreCase = true)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search currency") },
                singleLine = true,
            )
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                items(shown, key = { it.currencyCode }) {
                    ListItem(
                        headlineContent = { Text(it.currencyCode) },
                        supportingContent = { Text(it.displayName) },
                        modifier = Modifier.clickable { onPick(it.currencyCode) },
                    )
                }
            }
        },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
