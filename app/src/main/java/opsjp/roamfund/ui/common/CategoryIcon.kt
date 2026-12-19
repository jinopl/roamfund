package opsjp.roamfund.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import opsjp.roamfund.data.db.Category
import opsjp.roamfund.ui.icons.Category as OtherIcon
import opsjp.roamfund.ui.icons.DirectionsBus
import opsjp.roamfund.ui.icons.Flight
import opsjp.roamfund.ui.icons.Hotel
import opsjp.roamfund.ui.icons.LocalActivity
import opsjp.roamfund.ui.icons.MedicalServices
import opsjp.roamfund.ui.icons.Restaurant
import opsjp.roamfund.ui.icons.ShoppingBag

private class Look(val icon: ImageVector, val light: Color, val dark: Color)

/**
 * Keyed by the built-in category names. Colours are the dataviz reference categorical palette
 * (validated light and dark); identity never rests on colour alone, since every use shows the icon and name.
 */
private val LOOKS = mapOf(
    "Food" to Look(Icons.Filled.Restaurant, Color(0xFFF47230), Color(0xFFE76624)),
    "Accommodation" to Look(Icons.Filled.Hotel, Color(0xFF6A4CE2), Color(0xFF9887EF)),
    "Transport" to Look(Icons.Filled.DirectionsBus, Color(0xFF257DE0), Color(0xFF338CED)),
    "Flights" to Look(Icons.Filled.Flight, Color(0xFF00B894), Color(0xFF00A888)),
    "Activities" to Look(Icons.Filled.LocalActivity, Color(0xFFEE7FAC), Color(0xFFE24D8B)),
    "Shopping" to Look(Icons.Filled.ShoppingBag, Color(0xFFF2A600), Color(0xFFD28E05)),
    "Groceries" to Look(Icons.Filled.ShoppingCart, Color(0xFF008A17), Color(0xFF0AAC23)),
    "Health" to Look(Icons.Filled.MedicalServices, Color(0xFFEC4647), Color(0xFFEB6263)),
)

/** The category's colour; neutral for Other and anything unknown. */
@Composable
fun categoryColor(category: Category?): Color {
    val look = category?.let { LOOKS[it.name] } ?: return MaterialTheme.colorScheme.onSurfaceVariant
    return if (MaterialTheme.colorScheme.background.luminance() < 0.5f) look.dark else look.light
}

/** The category's icon in its colour, decorative: callers always show the name too. */
@Composable
fun CategoryIcon(category: Category?, modifier: Modifier = Modifier, size: Dp = 18.dp) {
    Icon(category?.let { LOOKS[it.name] }?.icon ?: Icons.Filled.OtherIcon, null, modifier.size(size), tint = categoryColor(category))
}

/** Icon on a tinted tile, for list rows. */
@Composable
fun CategoryTile(category: Category?, modifier: Modifier = Modifier) {
    Box(
        modifier.size(40.dp).background(categoryColor(category).copy(alpha = 0.16f), MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) { CategoryIcon(category, size = 22.dp) }
}
