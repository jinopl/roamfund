package opsjp.roamfund.ui.trips

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import opsjp.roamfund.data.backup.DriveState
import opsjp.roamfund.drive
import opsjp.roamfund.ui.icons.CloudIcons

enum class DriveBadge { Invite, Off, NotYet, Changed, Saving, Saved, Attention }

/** [DriveBadge.Invite] stops once the user has looked at the backup window, so nobody is nagged. */
fun driveBadge(state: DriveState, hasTrips: Boolean) = when {
    state.email == null -> if (hasTrips && !state.seen) DriveBadge.Invite else DriveBadge.Off
    state.busy -> DriveBadge.Saving
    state.needsSignIn || state.found != null || state.overdue -> DriveBadge.Attention
    state.lastBackup == null -> DriveBadge.NotYet
    state.changed -> DriveBadge.Changed
    else -> DriveBadge.Saved
}

/** Drive backup at a glance, next to the home menu: a quiet icon, or a pill when there is something to do. */
@Composable
fun DriveButton(hasTrips: Boolean, onOpen: () -> Unit) {
    val state by drive().state.collectAsState()
    val colors = MaterialTheme.colorScheme
    when (driveBadge(state, hasTrips)) {
        DriveBadge.Invite -> Pill(CloudIcons.Off, "Back up", colors.surfaceContainerHigh, colors.onSurface, onOpen)
        DriveBadge.Attention -> Pill(CloudIcons.Alert, "Check backup", colors.errorContainer, colors.onErrorContainer, onOpen)
        DriveBadge.Off -> Quiet(CloudIcons.Off, "Google Drive backup is off", colors.onSurfaceVariant, onOpen)
        DriveBadge.NotYet -> Quiet(CloudIcons.Upload, "Not backed up to Google Drive yet", colors.onSurfaceVariant, onOpen)
        DriveBadge.Changed -> Quiet(CloudIcons.Upload, "Changes not backed up to Google Drive yet", colors.onSurfaceVariant, onOpen)
        DriveBadge.Saving -> Quiet(CloudIcons.Upload, "Backing up to Google Drive", colors.primary, onOpen)
        DriveBadge.Saved -> Quiet(CloudIcons.Done, "Backed up to Google Drive", colors.primary, onOpen)
    }
}

@Composable
private fun Quiet(icon: ImageVector, description: String, tint: Color, onClick: () -> Unit) =
    IconButton(onClick = onClick) { Icon(icon, description, tint = tint) }

@Composable
private fun Pill(icon: ImageVector, text: String, container: Color, content: Color, onClick: () -> Unit) =
    Surface(onClick = onClick, shape = CircleShape, color = container, contentColor = content) {
        Row(Modifier.padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
