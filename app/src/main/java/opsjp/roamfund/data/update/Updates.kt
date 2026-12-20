package opsjp.roamfund.data.update

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface LastCheck {
    data object Unknown : LastCheck
    data object UpToDate : LastCheck
    data class Newer(val release: Release) : LastCheck
}

/** A newer version on GitHub: its version ("1.1.0") and release page. */
data class Release(val version: String, val url: String)

private const val LATEST = "https://api.github.com/repos/jinopl/roamfund/releases/latest"
private const val DAY_MS = 24 * 60 * 60 * 1000L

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
    return Release(
        version = requireNotNull(root["tag_name"]?.jsonPrimitive?.content) { "no tag_name" }.removePrefix("v"),
        url = requireNotNull(root["html_url"]?.jsonPrimitive?.content) { "no html_url" },
    )
}

/**
 * Asks GitHub for the latest release at most once a day and remembers it, so the answer is there offline too.
 * Debug builds never offer updates: they are a separate app with their own version.
 */
class Updates(private val context: Context) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    val current: String = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    /** The newer release to offer, if any and not dismissed. Checks GitHub when the last check is over a day old. */
    suspend fun available(): Release? = withContext(Dispatchers.IO) {
        if (debug) return@withContext null
        if (System.currentTimeMillis() - prefs.getLong("checkedAt", 0) > DAY_MS) {
            try {
                val r = parseRelease(download(LATEST))
                prefs.edit().putString("version", r.version).putString("url", r.url).putLong("checkedAt", System.currentTimeMillis()).apply()
            } catch (e: IOException) {
                Log.w("Updates", "check failed", e)
            } catch (e: IllegalArgumentException) {
                Log.w("Updates", "check failed", e)
            }
        }
        val version = prefs.getString("version", null) ?: return@withContext null
        val url = prefs.getString("url", null) ?: return@withContext null
        val snoozed = System.currentTimeMillis() - prefs.getLong("laterAt", 0) < DAY_MS
        Release(version, url).takeIf { isNewer(version, current) && !snoozed }
    }

    /** What the trip list footer says: the newer release from the last check, even after "Later". */
    fun lastCheck(): LastCheck {
        val version = prefs.getString("version", null)
        val url = prefs.getString("url", null)
        return when {
            debug || prefs.getLong("checkedAt", 0) == 0L -> LastCheck.Unknown
            version != null && url != null && isNewer(version, current) -> LastCheck.Newer(Release(version, url))
            else -> LastCheck.UpToDate
        }
    }

    /** "Later": don't offer an update again for a day. */
    fun later() = prefs.edit().putLong("laterAt", System.currentTimeMillis()).apply()

    private fun download(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
