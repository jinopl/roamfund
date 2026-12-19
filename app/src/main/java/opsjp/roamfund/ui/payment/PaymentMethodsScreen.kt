@file:OptIn(ExperimentalMaterial3Api::class)

package opsjp.roamfund.ui.payment

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import opsjp.roamfund.data.db.PaymentMethod
import opsjp.roamfund.data.db.RoamfundDb
import opsjp.roamfund.db

/** The payment methods offered on expenses: add, rename (which also renames past expenses) or remove. */
@Composable
fun PaymentMethodsScreen(onBack: () -> Unit) {
    val db = db()
    val scope = rememberCoroutineScope()
    val methods by remember { db.paymentMethods().observeAll() }.collectAsState(initial = emptyList())
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PaymentMethod?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Payment methods") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(
                "Name your cards, accounts and wallets so each expense says which one you used.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            methods.forEach { m ->
                Text(m.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().clickable { editing = m }.padding(vertical = 14.dp))
            }
            OutlinedButton(onClick = { adding = true }, modifier = Modifier.padding(top = 8.dp)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("Add method", Modifier.padding(start = 8.dp))
            }
        }
    }

    if (adding) {
        MethodNameDialog(title = "New payment method", initial = "", onDismiss = { adding = false }, onSave = { name ->
            addMethod(db, name).also { if (it == null) adding = false }
        })
    }
    editing?.let { m ->
        MethodNameDialog(
            title = "Payment method",
            initial = m.name,
            note = "Renaming also renames it on past expenses. Removing keeps the name on expenses already paid with it.",
            onDismiss = { editing = null },
            onSave = { name ->
                val existing = db.paymentMethods().findNamed(name, exceptId = m.id)
                if (existing != null) {
                    "You already have $existing"
                } else {
                    if (name != m.name) db.paymentMethods().rename(m, name)
                    editing = null
                    null
                }
            },
            onRemove = {
                scope.launch { db.paymentMethods().delete(m) }
                editing = null
            },
        )
    }
}

/** Adds a method named [name]. Returns an error to show, or null once added. */
suspend fun addMethod(db: RoamfundDb, name: String): String? {
    db.paymentMethods().findNamed(name)?.let { return "You already have $it" }
    db.paymentMethods().insert(PaymentMethod(name = name))
    return null
}

/** Name entry for a payment method. [onSave] gets the trimmed name and returns an error to show, or null when done. */
@Composable
fun MethodNameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onSave: suspend (String) -> String?,
    note: String? = null,
    onRemove: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.imePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    placeholder = { Text("HDFC credit card") },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { scope.launch { error = onSave(name.trim()) } }) { Text("Save") }
        },
        dismissButton = {
            if (onRemove != null) {
                TextButton(onClick = onRemove) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            } else {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
