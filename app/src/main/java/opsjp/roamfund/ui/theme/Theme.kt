package opsjp.roamfund.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// "Night trail": dark-first graphite, lime for action, coral reserved for overspend and errors.
private val Dark = darkColorScheme(
    primary = Color(0xFFC6F36B),
    onPrimary = Color(0xFF1E2B05),
    primaryContainer = Color(0xFF2A3B1E),
    onPrimaryContainer = Color(0xFFD9F99D),
    secondary = Color(0xFFB8C2CB),
    onSecondary = Color(0xFF22272C),
    secondaryContainer = Color(0xFF2E3338),
    onSecondaryContainer = Color(0xFFE3E7EA),
    tertiary = Color(0xFFFFC36B),
    onTertiary = Color(0xFF3A2500),
    error = Color(0xFFFF8A5B),
    onError = Color(0xFF3B1200),
    errorContainer = Color(0xFF4A2414),
    onErrorContainer = Color(0xFFFFDBCC),
    background = Color(0xFF121417),
    onBackground = Color(0xFFF2F4F5),
    surface = Color(0xFF121417),
    onSurface = Color(0xFFF2F4F5),
    surfaceVariant = Color(0xFF2E3338),
    onSurfaceVariant = Color(0xFF9AA3AB),
    surfaceContainerLowest = Color(0xFF0D0F11),
    surfaceContainerLow = Color(0xFF181B1E),
    surfaceContainer = Color(0xFF1C1F23),
    surfaceContainerHigh = Color(0xFF24282D),
    surfaceContainerHighest = Color(0xFF2E3338),
    outline = Color(0xFF5C646C),
    outlineVariant = Color(0xFF2E3338),
    // Snackbar actions sit on the light inverse surface, so they take the light theme's lime.
    inversePrimary = Color(0xFF4A6B00),
)

private val Light = lightColorScheme(
    primary = Color(0xFF4A6B00),
    inversePrimary = Color(0xFFC6F36B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDF5A8),
    onPrimaryContainer = Color(0xFF1E2B05),
    secondary = Color(0xFF515A62),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1E5E8),
    onSecondaryContainer = Color(0xFF1A1F24),
    tertiary = Color(0xFF8A5A00),
    onTertiary = Color.White,
    error = Color(0xFFB3401A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDBCC),
    onErrorContainer = Color(0xFF3B1200),
    background = Color(0xFFF6F7F3),
    onBackground = Color(0xFF181B1E),
    surface = Color(0xFFF6F7F3),
    onSurface = Color(0xFF181B1E),
    surfaceVariant = Color(0xFFE1E5E8),
    onSurfaceVariant = Color(0xFF5C636B),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F2ED),
    surfaceContainer = Color(0xFFEBEDE8),
    surfaceContainerHigh = Color(0xFFE5E8E2),
    surfaceContainerHighest = Color(0xFFDFE2DC),
    outline = Color(0xFF8A9198),
    outlineVariant = Color(0xFFD5DADE),
)

private val TrailShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun RoamfundTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, shapes = TrailShapes, content = content)
}
