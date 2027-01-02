package opsjp.roamfund.ui.trips

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import opsjp.roamfund.drive

private val backupTime = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")

private fun Instant.display() = atZone(ZoneId.systemDefault()).format(backupTime)

/** Connect to Google Drive, back up, restore. A backup waiting in Drive is asked about first. */
@Composable
fun DriveDialog(hasTrips: Boolean, onDismiss: () -> Unit) {
    val drive = drive()
    val state by drive.state.collectAsState()
    val askUser = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) drive.connected(result.data)
    }
    LaunchedEffect(Unit) { drive.markSeen() }
    fun connect() = drive.connect { askUser.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
    val close = { drive.clearMessage(); drive.dismissFound(); onDismiss() }

    val found = state.found
    val connected = state.email != null
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (found != null) "Backup found" else "Google Drive backup") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    when {
                        found != null && hasTrips -> "Your Drive has a backup from ${found.modified.display()}. Restoring it replaces all trips on this phone."
                        found != null -> "Your Drive has a backup from ${found.modified.display()}."
                        connected -> "Saved once a day, when something has changed, to the ${drive.folder} folder in your Drive."
                        else -> "Keeps a copy of your trips and receipts in your own Google Drive, so you can get them back on a new phone."
                    },
                )
                if (found == null && connected) {
                    Column {
                        Text(
                            "${state.email}\n" + (state.lastBackup?.let { "Last backup: ${it.display()}" } ?: "Not backed up yet"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // An app with no trips is never backed up, so there is nothing to promise.
                        if (state.lastBackup != null && hasTrips) {
                            Text(
                                if (state.changed) "Changes since then aren't backed up yet" else "Everything is backed up",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.changed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                if (!connected) OptionalNote()
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                @Composable
                fun Action(text: String, onClick: () -> Unit) = TextButton(onClick = onClick, enabled = !state.busy) { Text(text) }
                when {
                    found != null -> {
                        Action("Restore this backup") { drive.restoreFound() }
                        if (hasTrips) Action("Replace it with this phone's trips") { drive.replaceFound() }
                        TextButton(onClick = close) { Text("Not now") }
                    }
                    !connected || state.needsSignIn -> {
                        Action("Connect", ::connect)
                        if (connected) Action("Disconnect") { drive.disconnect() }
                        TextButton(onClick = close) { Text("Close") }
                    }
                    else -> {
                        Action("Back up now") { drive.backUpNow() }
                        Action("Restore") { drive.findToRestore() }
                        Action("Disconnect") { drive.disconnect() }
                        TextButton(onClick = close) { Text("Close") }
                    }
                }
            }
        },
    )
}

@Composable
private fun OptionalNote() {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("This is optional", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            listOf(
                "Roamfund works the same without it. You can also back up to a file instead.",
                "Roamfund can only see the files it makes, not the rest of your Drive.",
                "Backups use your own Google storage. Receipt photos take the most space.",
                "You can disconnect at any time. Your backup stays in your Drive.",
            ).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
