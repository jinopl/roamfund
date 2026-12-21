package opsjp.roamfund.ui.stats

import androidx.compose.material3.TextButton
import opsjp.roamfund.ui.common.categoryColor
import opsjp.roamfund.money.minorDigits
import opsjp.roamfund.data.db.Category
import kotlin.math.atan2
import java.util.Currency
import java.text.NumberFormat
import java.math.BigDecimal
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import opsjp.roamfund.ui.common.CategoryIcon
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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
import opsjp.roamfund.db
import opsjp.roamfund.money.dailyTotals
import opsjp.roamfund.money.formatMoney
import opsjp.roamfund.money.summarize
import opsjp.roamfund.money.totalsBy
import opsjp.roamfund.ui.common.dayFormat

// Chart marks use a lime checked for chroma, lightness and contrast against each surface (dataviz validator).
private val MarkLight = Color(0xFF5E8C00)
private val MarkDark = Color(0xFF7FAE22)

@Composable
/** Spend per day, by category and by payment method; a tab of the trip screen. [onSplit] is set on solo trips. */
fun StatsTab(tripId: Long, padding: PaddingValues, onSplit: (() -> Unit)? = null) {
    val db = db()
    val trip by remember(tripId) { db.trips().observe(tripId) }.collectAsState(initial = null)
    val all by remember(tripId) { db.expenses().observeForTrip(tripId) }.collectAsState(initial = emptyList())
    // Settle-up payments between travellers aren't spending.
    val expenses = all.filter { !it.settlement }
    val categories by remember { db.categories().observeAll() }.collectAsState(initial = emptyList())
    val mark = if (isSystemInDarkTheme()) MarkDark else MarkLight

    run {
        val t = trip ?: return@run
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
            // Bookings paid before the trip would dwarf the daily columns, so they get one line of their own.
            val (before, during) = expenses.partition { it.date < t.startDate }
            val days = dailyTotals(during.map { it.date to it.homeAmountMinor }, t.startDate, t.endDate, LocalDate.now())
            val dailyBudget = summarize(t.budgetMinor, t.startDate, t.endDate, LocalDate.now(), emptyList()).dailyBudget
            if (during.isEmpty()) {
                Text("Nothing spent during the trip yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                DailyChart(days, dailyBudget, home, mark)
            }
            if (before.isNotEmpty()) {
                Row {
                    Text("Booked before the trip", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(formatMoney(before.sumOf { it.homeAmountMinor }, home), style = MaterialTheme.typography.bodyMedium)
                }
            }

            HorizontalDivider()
            Text("By category", style = MaterialTheme.typography.titleMedium)
            val byCategory = totalsBy(expenses.map { it.categoryId to it.homeAmountMinor })
            // Tapping the donut or its legend picks a category; its bar below stands out.
            var picked by remember(tripId, byCategory.size) { mutableStateOf<Int?>(null) }
            CategoryDonut(byCategory.map { (id, v) -> byId[id] to v }, home, picked) { picked = if (picked == it) null else it }
            BarList(byCategory.map { (id, v) -> (byId[id]?.name ?: "Uncategorised") to v }, home, mark, highlight = picked) { i -> CategoryIcon(byId[byCategory[i].first]) }

            HorizontalDivider()
            Text("By payment method", style = MaterialTheme.typography.titleMedium)
            BarList(totalsBy(expenses.map { (it.paymentMethod ?: "Not set") to it.homeAmountMinor }), home, mark)

            if (onSplit != null) {
                TextButton(onClick = onSplit, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Travelling with others? Split expenses")
                }
            }
        }
    }
}

/**
 * The top five categories as slices plus the rest as one grey slice ("4 more"), so small slices never get too thin to compare.
 * Tap a slice or legend line to pick a category; tap "4 more" to list the rest. The bar list below has every exact figure.
 */
@Composable
private fun CategoryDonut(rows: List<Pair<Category?, Long>>, currency: String, picked: Int?, onPick: (Int) -> Unit) {
    val total = rows.sumOf { it.second }
    if (total <= 0) return
    val shown = if (rows.size <= 6) rows.size else 5
    val rest = rows.drop(shown)
    val restValue = rest.sumOf { it.second }
    val restColor = MaterialTheme.colorScheme.outline
    val colors = rows.take(shown).map { categoryColor(it.first) } + restColor
    val slices = rows.take(shown).map { it.second } + listOfNotNull(restValue.takeIf { rest.isNotEmpty() })
    var expanded by rememberSaveable { mutableStateOf(false) }
    val pickedSlice = picked?.let { minOf(it, shown) }
    fun name(c: Category?) = c?.name ?: "Uncategorised"
    fun percent(v: Long) = "${v * 100 / total}%"

    // Top-aligned, so opening "more" grows the legend without moving the donut.
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Box(Modifier.padding(top = 26.dp).size(140.dp), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier.fillMaxSize()
                    .semantics { contentDescription = rows.joinToString(", ", "Spending by category: ") { "${name(it.first)} ${percent(it.second)}" } }
                    .pointerInput(slices, shown) {
                        detectTapGestures { p ->
                            val d = p - Offset(size.width / 2f, size.height / 2f)
                            if (d.getDistance() > size.width / 2f) return@detectTapGestures
                            // Angle clockwise from 12 o'clock, where the first slice starts.
                            val angle = (Math.toDegrees(atan2(d.y, d.x).toDouble()) + 450) % 360
                            var end = 0.0
                            slices.forEachIndexed { s, v ->
                                end += v * 360.0 / total
                                if (angle < end) {
                                    if (s == shown) expanded = !expanded else onPick(s)
                                    return@detectTapGestures
                                }
                            }
                        }
                    },
            ) {
                val stroke = 18.dp.toPx()
                val radius = size.minDimension / 2 - stroke / 2
                // A 2dp gap between slices keeps neighbours apart.
                val gap = if (slices.size > 1) Math.toDegrees(2.dp.toPx() / radius.toDouble()).toFloat() else 0f
                var start = -90f
                slices.forEachIndexed { s, v ->
                    val sweep = v * 360f / total
                    val dim = pickedSlice != null && pickedSlice != s
                    drawArc(
                        colors[s].copy(alpha = if (dim) 0.3f else 1f), start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false,
                        topLeft = Offset(stroke / 2, stroke / 2), size = Size(size.width - stroke, size.height - stroke), style = Stroke(stroke),
                    )
                    start += sweep
                }
            }
            val (label, value) = picked?.let { name(rows[it].first) to rows[it].second } ?: ("Spent" to total)
            Column(Modifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(wholeMoney(value, currency), style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
        }
        Column(Modifier.weight(1f)) {
            rows.take(shown).forEachIndexed { i, (c, v) -> LegendLine(colors[i], name(c), percent(v), picked == i) { onPick(i) } }
            if (rest.isNotEmpty()) {
                LegendLine(restColor, "${rest.size} more ${if (expanded) "▴" else "▾"}", percent(restValue), false) { expanded = !expanded }
                if (expanded) rest.forEachIndexed { j, (c, v) ->
                    LegendLine(null, name(c), percent(v), picked == shown + j, Modifier.padding(start = 18.dp)) { onPick(shown + j) }
                }
            }
        }
    }
}

@Composable
private fun LegendLine(color: Color?, label: String, percent: String, picked: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 32.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (color != null) Box(Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
        val weight = if (picked) FontWeight.SemiBold else null
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(percent, style = MaterialTheme.typography.bodySmall, fontWeight = weight)
    }
}

/** The donut's centre has room for whole units only: ₹1,86,695. */
private fun wholeMoney(amountMinor: Long, currency: String): String =
    NumberFormat.getCurrencyInstance().apply { this.currency = Currency.getInstance(currency); maximumFractionDigits = 0 }
        .format(BigDecimal.valueOf(amountMinor, minorDigits(currency)))

/** One row per item: label, amount and share of the total, with a bar scaled to the largest item. */
@Composable
private fun BarList(rows: List<Pair<String, Long>>, currency: String, mark: Color, highlight: Int? = null, lead: (@Composable (Int) -> Unit)? = null) {
    val total = rows.sumOf { it.second }.takeIf { it > 0 } ?: 1
    val max = rows.maxOf { it.second }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEachIndexed { i, (label, value) ->
            val requester = remember { BringIntoViewRequester() }
            LaunchedEffect(highlight) { if (highlight == i) requester.bringIntoView() }
            Column(
                Modifier.bringIntoViewRequester(requester).alpha(if (highlight == null || highlight == i) 1f else 0.4f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    lead?.invoke(i)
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
