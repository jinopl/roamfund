package opsjp.roamfund.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Share of budget spent; the ring turns coral and stays full once over budget. */
@Composable
fun BudgetRing(spent: Long, budget: Long, ringSize: Dp = 72.dp, stroke: Dp = 8.dp, label: TextStyle = MaterialTheme.typography.labelLarge) {
    val fraction = spent.toFloat() / budget
    // A tint of the text colour, so the track shows on any card or surface.
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val arc = if (spent > budget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val percent = (fraction * 100).roundToInt()
    Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "$percent% of budget" }) {
            val w = stroke.toPx()
            val box = Size(size.width - w, size.height - w)
            drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
            drawArc(arc, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text("$percent%", style = label)
    }
}
