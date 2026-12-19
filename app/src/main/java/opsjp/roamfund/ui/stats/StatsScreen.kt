@file:OptIn(ExperimentalMaterial3Api::class)

package opsjp.roamfund.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS
import opsjp.roamfund.db
import opsjp.roamfund.money.dailyTotals
import opsjp.roamfund.money.formatMoney
import opsjp.roamfund.money.totalsBy
import opsjp.roamfund.ui.common.dayFormat

// Chart marks use a teal checked for chroma and contrast against each surface (dataviz validator).
private val MarkLight = Color(0xFF00948F)
private val MarkDark = Color(0xFF1FB5AE)

@Composable
fun StatsScreen(tripId: Long, onBack: () -> Unit) {
    val db = db()
    val trip by remember(tripId) { db.trips().observe(tripId) }.collectAsState(initial = null)
    val expenses by remember(tripId) { db.expenses().observeForTrip(tripId) }.collectAsState(initial = emptyList())
    val categories by remember { db.categories().observeAll() }.collectAsState(initial = emptyList())
    val mark = if (isSystemInDarkTheme()) MarkDark else MarkLight

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Stats") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        val t = trip ?: return@Scaffold
        val home = t.homeCurrency
        val byId = categories.associateBy { it.id }
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (expenses.isEmpty()) {
                Text("No expenses yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Text("Spent per day", style = MaterialTheme.typography.titleMedium)
            val days = dailyTotals(expenses.map { it.date to it.homeAmountMinor }, t.startDate, t.endDate, LocalDate.now())
            val dailyBudget = if (t.budgetMinor != null && t.endDate != null) {
                t.budgetMinor / (DAYS.between(t.startDate, t.endDate) + 1).coerceAtLeast(1)
            } else {
                null
            }
            DailyChart(days, dailyBudget, home, mark)

            HorizontalDivider()
            Text("By category", style = MaterialTheme.typography.titleMedium)
            val byCategory = totalsBy(expenses.map { it.categoryId to it.homeAmountMinor })
            BarList(byCategory.map { (id, v) -> (byId[id]?.let { "${it.emoji} ${it.name}" } ?: "Uncategorised") to v }, home, mark)

            HorizontalDivider()
            Text("By payment method", style = MaterialTheme.typography.titleMedium)
            BarList(totalsBy(expenses.map { (it.paymentMethod ?: "Not set") to it.homeAmountMinor }), home, mark)
        }
    }
}

/** One row per item: label, amount and share of the total, with a bar scaled to the largest item. */
@Composable
private fun BarList(rows: List<Pair<String, Long>>, currency: String, mark: Color) {
    val total = rows.sumOf { it.second }.takeIf { it > 0 } ?: 1
    val max = rows.maxOf { it.second }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { (label, value) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(
                        "${formatMoney(value, currency)} · ${(value * 100 / total).coerceAtLeast(0)}%",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                val fraction = (value.toFloat() / max).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(8.dp)) {
                    if (fraction > 0f) {
                        Box(
                            Modifier.fillMaxWidth(fraction).height(8.dp)
                                .background(mark, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
                        )
                    }
                }
            }
        }
    }
}

/** Column per day; tap a column to read it. Dashed line = budget per day, when the trip has one. */
@Composable
private fun DailyChart(days: List<Pair<LocalDate, Long>>, dailyBudget: Long?, currency: String, mark: Color) {
    var selected by rememberSaveable(days.size) { mutableStateOf<Int?>(null) }
    val grid = MaterialTheme.colorScheme.outlineVariant
    val budgetInk = MaterialTheme.colorScheme.onSurfaceVariant
    val max = maxOf(days.maxOf { it.second }, dailyBudget ?: 0L).coerceAtLeast(1)

    val sel = selected?.let(days::getOrNull)
    Text(
        sel?.let { "${it.first.format(dayFormat)} · ${formatMoney(it.second, currency)}" } ?: "Tap a day to see its total",
        style = MaterialTheme.typography.bodyMedium,
        color = if (sel != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Canvas(
        Modifier.fillMaxWidth().height(160.dp)
            .semantics { contentDescription = "Spend per day, ${days.size} days, highest ${formatMoney(days.maxOf { it.second }, currency)}" }
            .pointerInput(days) {
                detectTapGestures { p ->
                    val i = (p.x / (size.width.toFloat() / days.size)).toInt().coerceIn(0, days.lastIndex)
                    selected = if (selected == i) null else i
                }
            },
    ) {
        val slot = size.width / days.size
        val gap = 2.dp.toPx()
        // Thin marks: at most 24dp wide, centred in each day's slot.
        val barWidth = (slot - gap).coerceIn(1f, 24.dp.toPx())
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        days.forEachIndexed { i, (_, value) ->
            if (value <= 0) return@forEachIndexed
            val h = size.height * value / max
            val color = if (selected == null || selected == i) mark else mark.copy(alpha = 0.35f)
            drawTopRoundedBar(Offset(i * slot + (slot - barWidth) / 2, size.height - h), Size(barWidth, h), minOf(4.dp.toPx(), barWidth / 2), color)
        }
        dailyBudget?.let {
            val y = size.height - size.height * it / max
            drawLine(budgetInk, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
        }
    }
    Row {
        Text(days.first().first.format(dayFormat), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(days.last().first.format(dayFormat), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (dailyBudget != null) {
        Text("- - -  Budget per day ${formatMoney(dailyBudget, currency)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A column with rounded top corners and a square base on the axis. */
private fun DrawScope.drawTopRoundedBar(topLeft: Offset, size: Size, radius: Float, color: Color) {
    val r = minOf(radius, size.height)
    val path = Path().apply {
        moveTo(topLeft.x, topLeft.y + size.height)
        lineTo(topLeft.x, topLeft.y + r)
        quadraticTo(topLeft.x, topLeft.y, topLeft.x + r, topLeft.y)
        lineTo(topLeft.x + size.width - r, topLeft.y)
        quadraticTo(topLeft.x + size.width, topLeft.y, topLeft.x + size.width, topLeft.y + r)
        lineTo(topLeft.x + size.width, topLeft.y + size.height)
        close()
    }
    drawPath(path, color)
}
