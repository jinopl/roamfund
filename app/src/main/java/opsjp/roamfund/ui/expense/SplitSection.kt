@file:OptIn(ExperimentalLayoutApi::class)

package opsjp.roamfund.ui.expense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import opsjp.roamfund.data.db.Traveller
import opsjp.roamfund.money.allocate
import opsjp.roamfund.money.formatMoney
import opsjp.roamfund.money.parseMinor

enum class SplitMode { Equal, Amounts }

/** Who paid and how the expense is shared. Hidden unless the trip has at least two travellers. */
@Composable
fun SplitSection(
    travellers: List<Traveller>,
    currency: String,
    amount: Long?,
    paidBy: Long?,
    onPaidBy: (Long?) -> Unit,
    mode: SplitMode,
    onMode: (SplitMode) -> Unit,
    equalIds: List<Long>,
    onEqualIds: (List<Long>) -> Unit,
    amountTexts: Map<Long, String>,
    onAmountTexts: (Map<Long, String>) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Paid by", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            travellers.forEach { t ->
                FilterChip(selected = paidBy == t.id, onClick = { onPaidBy(if (paidBy == t.id) null else t.id) }, label = { Text(t.name) })
            }
        }
        if (paidBy == null) {
            Text("Not split", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return
        }

        Text("Split", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == SplitMode.Equal, onClick = { onMode(SplitMode.Equal) }, label = { Text("Equally") })
            FilterChip(selected = mode == SplitMode.Amounts, onClick = { onMode(SplitMode.Amounts) }, label = { Text("By amount") })
        }
        val total = amount?.let(::abs)
        when (mode) {
            SplitMode.Equal -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    travellers.forEach { t ->
                        val on = t.id in equalIds
                        FilterChip(selected = on, onClick = { onEqualIds(if (on) equalIds - t.id else equalIds + t.id) }, label = { Text(t.name) })
                    }
                }
                val n = travellers.count { it.id in equalIds }
                if (total != null && total > 0 && n > 0) {
                    Text("Each ${formatMoney(allocate(total, List(n) { 1L }).first(), currency)}", style = MaterialTheme.typography.bodySmall)
                }
            }
            SplitMode.Amounts -> {
                travellers.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(t.name, modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            value = amountTexts[t.id] ?: "",
                            onValueChange = { onAmountTexts(amountTexts + (t.id to it)) },
                            placeholder = { Text("0") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                val assigned = travellers.sumOf { parseMinor(amountTexts[it.id] ?: "", currency) ?: 0L }
                if (total != null) {
                    val left = total - assigned
                    Text(
                        if (left == 0L) "All assigned" else "Left to assign: ${formatMoney(left, currency)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (left == 0L) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

/**
 * Shares to store (traveller → amount in the expense's currency), an empty map for "not split",
 * or null while the split is incomplete.
 */
fun sharesFor(
    travellers: List<Traveller>,
    currency: String,
    amount: Long?,
    paidBy: Long?,
    mode: SplitMode,
    equalIds: List<Long>,
    amountTexts: Map<Long, String>,
): Map<Long, Long>? {
    if (travellers.size < 2 || paidBy == null) return emptyMap()
    val total = amount?.let(::abs)?.takeIf { it > 0 } ?: return null
    return when (mode) {
        SplitMode.Equal -> {
            val ids = travellers.map { it.id }.filter { it in equalIds }.sorted()
            if (ids.isEmpty()) null else ids.zip(allocate(total, List(ids.size) { 1L })).toMap()
        }
        SplitMode.Amounts -> {
            val parts = travellers.associate { t ->
                val text = amountTexts[t.id] ?: ""
                t.id to (if (text.isBlank()) 0L else parseMinor(text, currency)?.takeIf { it >= 0 } ?: return null)
            }.filterValues { it > 0 }
            if (parts.values.sum() == total) parts else null
        }
    }
}
