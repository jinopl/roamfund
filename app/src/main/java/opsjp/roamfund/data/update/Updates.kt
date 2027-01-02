package opsjp.roamfund.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A version on GitHub: its number ("1.1.0"), the address and SHA-256 of its APK, and what's new in it. */
data class Release(val version: String, val apk: String, val sha256: String, val notes: List<String> = emptyList())

/**
 * [newer] is the release to update to. [checked]: GitHub has answered at least once.
 * [later]: the user put the update off, so the bar stays away. [percent] is set while downloading.
 */
data class UpdateState(
    val newer: Release? = null,
    val checked: Boolean = false,
    val checking: Boolean = false,
    val checkFailed: Boolean = false,
    val later: Boolean = false,
    val percent: Int? = null,
    val downloadFailed: Boolean = false,
)

private const val LATEST = "https://api.github.com/repos/jinopl/roamfund/releases/latest"
private const val HOUR_MS = 60 * 60 * 1000L

/** True when [latest] ("v1.2.0" or "1.2.0") is a higher version than [current]. */
fun isNewer(latest: String, current: String): Boolean {
    fun parts(v: String) = v.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
    val a = parts(latest)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

/** Parses GitHub's latest-release response. */
fun parseRelease(json: String): Release {
    val root = Json.parseToJsonElement(json).jsonObject
    val apk = root["assets"]?.jsonArray?.map { it.jsonObject }?.find { it["name"]?.jsonPrimitive?.content?.endsWith(".apk") == true }
    return Release(
        version = requireNotNull(root["tag_name"]?.jsonPrimitive?.content) { "no tag_name" }.removePrefix("v"),
        apk = requireNotNull(apk?.get("browser_download_url")?.jsonPrimitive?.content) { "no apk" },
        sha256 = requireNotNull(apk?.get("digest")?.jsonPrimitive?.content) { "no digest" }.removePrefix("sha256:"),
        notes = bullets((root["body"] as? JsonPrimitive)?.contentOrNull.orEmpty()),
    )
}

/** The "- " bullets of release notes, each with its indented follow-on lines joined on. */
private fun bullets(body: String): List<String> =
    Regex("""^- (.+(?:\n {2,}\S.*)*)""", RegexOption.MULTILINE).findAll(body.replace("\r", ""))
        .map { it.groupValues[1].replace(Regex("""\s*\n\s*"""), " ").trim() }.toList()

/** Copies [size] bytes from [source] to [target], reporting the percentage done. Fails unless they have this [sha256]. */
fun saveChecked(source: InputStream, size: Long, target: File, sha256: String, onPercent: (Int) -> Unit) {
    val digest = MessageDigest.getInstance("SHA-256")
    DigestInputStream(source, digest).use { input ->
        target.outputStream().use { out ->
            val buffer = ByteArray(64 * 1024)
            var done = 0L
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                done += n
                if (size > 0) onPercent((done * 100 / size).toInt())
            }
        }
    }
    if (digest.hex() != sha256) {
        target.delete()
        throw IOException("wrong checksum")
    }
}

private fun MessageDigest.hex() = digest().joinToString("") { "%02x".format(it) }

/**
 * Asks GitHub for the latest release every 6 hours at most and remembers it, so the answer is there offline too.
 * Downloads it when asked and hands it to Android, which asks the user and only accepts our own signature.
 * Debug builds never offer updates: they are a separate app with their own version.
 */
class Updates(private val context: Context) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val apk = File(context.cacheDir, "update/roamfund.apk")
    val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    val current: String = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    private val _state = MutableStateFlow(UpdateState(newer = remembered(), checked = prefs.contains("checkedAt"), later = putOff()))
    val state: StateFlow<UpdateState> = _state

    /** The release from the last check, if it's newer than this app. */
    private fun remembered(): Release? {
        val version = prefs.getString("version", null) ?: return null
        val url = prefs.getString("apk", null) ?: return null
        val sha256 = prefs.getString("sha256", null) ?: return null
        val notes = prefs.getString("notes", null).orEmpty().lines().filter { it.isNotEmpty() }
        return Release(version, url, sha256, notes).takeIf { isNewer(version, current) }
    }

    private fun putOff() = System.currentTimeMillis() - prefs.getLong("laterAt", 0) < 24 * HOUR_MS

    fun checkIfDue() {
        _state.update { it.copy(later = putOff()) }
        // Version 1.1.0 and older remembered no download address: ask again.
        val due = System.currentTimeMillis() - prefs.getLong("checkedAt", 0) > 6 * HOUR_MS || !prefs.contains("apk")
        if (due) check(quiet = true)
    }

    /** Asks GitHub now. The user asked for it unless [quiet]. */
    fun check(quiet: Boolean = false) {
        if (debug || _state.value.checking) return
        _state.update { it.copy(checking = true, checkFailed = false) }
        scope.launch {
            val found = try {
                withContext(Dispatchers.IO) { parseRelease(open(LATEST) { it.inputStream.bufferedReader().readText() }) }
            } catch (e: IOException) {
                Log.w("Updates", "check failed", e)
                null
            } catch (e: IllegalArgumentException) {
                Log.w("Updates", "check failed", e)
                null
            }
            if (found == null) {
                _state.update { it.copy(checking = false, checkFailed = !quiet) }
                return@launch
            }
            prefs.edit().putString("version", found.version).putString("apk", found.apk).putString("sha256", found.sha256)
                .putString("notes", found.notes.joinToString("\n"))
                .putLong("checkedAt", System.currentTimeMillis()).apply()
            _state.update { it.copy(newer = remembered(), checked = true, checking = false, later = it.later && quiet) }
        }
    }

    /** "Later": don't offer an update again for a day. */
    fun later() {
        prefs.edit().putLong("laterAt", System.currentTimeMillis()).apply()
        _state.update { it.copy(later = true, downloadFailed = false) }
    }

    /** Downloads the newer release, unless it's already here, and opens Android's installer. */
    fun install() {
        val release = _state.value.newer ?: return
        if (_state.value.percent != null) return
        _state.update { it.copy(percent = 0, downloadFailed = false, later = false) }
        scope.launch {
            try {
                withContext(Dispatchers.IO) { download(release) }
                openInstaller()
            } catch (e: IOException) {
                Log.w("Updates", "download failed", e)
                _state.update { it.copy(downloadFailed = true) }
            } finally {
                _state.update { it.copy(percent = null) }
            }
        }
    }

    private fun download(release: Release) {
        if (apk.isFile && MessageDigest.getInstance("SHA-256").apply { update(apk.readBytes()) }.hex() == release.sha256) return
        apk.parentFile?.mkdirs()
        open(release.apk) { conn -> saveChecked(conn.inputStream, conn.contentLengthLong, apk, release.sha256) { p -> _state.update { it.copy(percent = p) } } }
    }

    private fun openInstaller() {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun <T> open(url: String, read: (HttpURLConnection) -> T): T {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            return read(conn)
        } finally {
            conn.disconnect()
        }
    }
}
