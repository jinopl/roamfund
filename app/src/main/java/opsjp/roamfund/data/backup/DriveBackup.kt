package opsjp.roamfund.data.backup

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

private const val DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
private const val DAY_MS = 24 * 60 * 60 * 1000L
private const val WEEK_MS = 7 * DAY_MS

/**
 * [email] is null until connected. [found] is a backup in Drive waiting for the user to restore or replace it.
 * [needsSignIn]: Google wants the user to allow access again.
 * [overdue]: the daily backup keeps failing. [seen]: the user has opened the backup window before.
 * [hash] and [savedHash] are the content hashes of the app now and of its last backup.
 */
data class DriveState(
    val email: String? = null,
    val lastBackup: Instant? = null,
    val busy: Boolean = false,
    val found: DriveFile? = null,
    val needsSignIn: Boolean = false,
    val overdue: Boolean = false,
    val seen: Boolean = false,
    val message: String? = null,
    val hash: String? = null,
    val savedHash: String? = null,
) {
    /** Something isn't in the last backup. True until the first check, so the app never claims too much. */
    val changed get() = hash == null || hash != savedHash
}

/** True when Drive holds a backup this phone didn't write last, so it mustn't be replaced without asking. */
fun isUnknownBackup(remote: DriveFile?, lastMd5: String?) = remote != null && remote.md5 != lastMd5

/** Keeps one backup zip in a folder in the user's own Drive. Work carries on when the user leaves the screen. */
class DriveBackup(private val context: Context, private val backups: Backups) {
    private val prefs = context.getSharedPreferences("drive", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client by lazy { Identity.getAuthorizationClient(context) }

    // The debug app shares the Google Cloud project, so it can see the real app's files: keep the names apart.
    private val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    val folder = if (debug) "Roamfund Dev" else "Roamfund"
    private val fileName = if (debug) "roamfund-dev-backup.zip" else "roamfund-backup.zip"

    private val _state = MutableStateFlow(
        DriveState(
            email = prefs.getString("email", null),
            lastBackup = prefs.getLong("lastAt", 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli),
            seen = prefs.getBoolean("seen", false),
            savedHash = prefs.getString("hash", null),
        ),
    )
    val state: StateFlow<DriveState> = _state

    init {
        scope.launch { backups.hash.collect { hash -> _state.update { it.copy(hash = hash) } } }
    }

    /** Starts connecting. [askUser] gets Google's account and permission screen when it has to be shown. */
    fun connect(askUser: (PendingIntent) -> Unit) = run {
        val result = authorize()
        val ask = result.pendingIntent
        if (result.hasResolution() && ask != null) askUser(ask) else finishConnect(result)
    }

    /** Google's permission screen closed with [data]. */
    fun connected(data: Intent?) = run {
        val result = try {
            client.getAuthorizationResultFromIntent(data)
        } catch (e: ApiException) {
            Log.w("Drive", "not connected", e)
            throw BackupProblem("Google Drive wasn't connected.", e)
        }
        finishConnect(result)
    }

    private suspend fun finishConnect(result: AuthorizationResult) {
        if (DRIVE_FILE !in result.grantedScopes) throw BackupProblem("Roamfund needs the Google Drive permission to back up. Connect again and allow it.")
        val email = withDrive(result) { it.email() }
        prefs.edit().putString("email", email).apply()
        _state.update { it.copy(email = email, needsSignIn = false) }
        if (backups.snapshot().trips.isEmpty()) lookUp() else save(replace = false)
    }

    fun backUpNow() = run {
        if (backups.snapshot().trips.isEmpty()) throw BackupProblem("There are no trips to back up yet.")
        save(replace = false)
    }

    /** Once a day, when something changed. Never for an empty app, and quiet when offline. */
    fun backUpIfDue() {
        val last = _state.value.lastBackup?.toEpochMilli() ?: 0
        if (_state.value.email == null || _state.value.needsSignIn || System.currentTimeMillis() - last < DAY_MS) return
        run(quiet = true) {
            val data = backups.snapshot()
            if (data.trips.isNotEmpty() && contentHash(data) != _state.value.savedHash) save(replace = false)
        }
    }

    /** The user chose to keep this phone's trips over the backup in Drive. */
    fun replaceFound() = run { save(replace = true) }

    /** Finds the backup, for the user to confirm restoring it. */
    fun findToRestore() = run {
        lookUp()
        if (_state.value.found == null) throw BackupProblem("There's no Roamfund backup in this Google Drive.")
    }

    fun restoreFound() = run {
        val file = _state.value.found ?: return@run
        val temp = File(context.cacheDir, "drive-restore.zip")
        try {
            withDrive { it.download(file, temp) }
            val trips = backups.restore(Uri.fromFile(temp))
            remember(file, contentHash(backups.snapshot()))
            _state.update { it.copy(message = "Restored $trips trips") }
        } finally {
            temp.delete()
        }
    }

    fun dismissFound() = _state.update { it.copy(found = null) }

    fun markSeen() {
        prefs.edit().putBoolean("seen", true).apply()
        _state.update { it.copy(seen = true) }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    /** Stops backing up. The backup stays in Drive. */
    fun disconnect() {
        prefs.edit().clear().putBoolean("seen", true).apply()
        _state.update { DriveState(seen = true, hash = it.hash) }
    }

    private suspend fun lookUp() {
        val file = withDrive { it.find(fileName) }
        _state.update { it.copy(found = file) }
    }

    private suspend fun save(replace: Boolean) {
        val existing = withDrive { it.find(fileName) }
        if (!replace && isUnknownBackup(existing, prefs.getString("md5", null))) {
            _state.update { it.copy(found = existing) }
            return
        }
        val temp = File(context.cacheDir, "drive-backup.zip")
        try {
            val data = backups.export(temp)
            val saved = withDrive { it.upload(temp, fileName, folder, existing) }
            remember(saved, contentHash(data))
        } finally {
            temp.delete()
        }
    }

    private fun remember(file: DriveFile, hash: String) {
        prefs.edit().putString("md5", file.md5).putString("hash", hash).putLong("lastAt", file.modified.toEpochMilli()).apply()
        _state.update { it.copy(found = null, lastBackup = file.modified, overdue = false, savedHash = hash) }
    }

    private suspend fun authorize(): AuthorizationResult {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DRIVE_FILE)))
        val email = _state.value.email
        if (email != null) request.setAccount(Account(email, "com.google")) else request.setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
        return try {
            client.authorize(request.build()).await()
        } catch (e: ApiException) {
            val text = if (e.statusCode == CommonStatusCodes.API_NOT_CONNECTED) "Google Play services isn't available on this phone. Use Back up to file instead."
            else "Couldn't connect to Google (error ${e.statusCode}). Check your internet connection and try again."
            throw BackupProblem(text, e)
        }
    }

    /** Runs [block] with a fresh access token, trying once more if Google says the token expired. */
    private suspend fun <T> withDrive(granted: AuthorizationResult? = null, block: (DriveApi) -> T): T {
        val token = token(granted ?: authorize())
        return try {
            withContext(Dispatchers.IO) { block(DriveApi(token)) }
        } catch (e: DriveSignInExpired) {
            client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
            val fresh = token(authorize())
            try {
                withContext(Dispatchers.IO) { block(DriveApi(fresh)) }
            } catch (e: DriveSignInExpired) {
                signInAgain()
            }
        }
    }

    private fun token(result: AuthorizationResult): String = result.accessToken?.takeIf { !result.hasResolution() } ?: signInAgain()

    private fun signInAgain(): Nothing {
        _state.update { it.copy(needsSignIn = true) }
        throw BackupProblem("Google needs you to allow access again. Tap Connect.")
    }

    /** One job at a time. Problems become a message, except in the [quiet] daily backup until it has failed for a week. */
    private fun run(quiet: Boolean = false, job: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null) }
        scope.launch {
            try {
                job()
            } catch (e: IOException) {
                Log.w("Drive", "failed", e)
                val text = (e as? BackupProblem)?.message ?: "Couldn't reach Google Drive. Check your internet connection and try again."
                val overdue = quiet && System.currentTimeMillis() - (_state.value.lastBackup?.toEpochMilli() ?: 0) > WEEK_MS
                if (overdue) _state.update { it.copy(overdue = true) }
                if (!quiet || overdue) _state.update { it.copy(message = text) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        val error = task.exception
        if (error != null) cont.resumeWithException(error) else if (task.isCanceled) cont.cancel() else cont.resume(task.result)
    }
}
