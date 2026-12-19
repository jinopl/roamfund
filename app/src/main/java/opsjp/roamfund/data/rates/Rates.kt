package opsjp.roamfund.data.rates

import android.util.Log
import java.io.File
import java.io.IOException
import java.math.BigDecimal
import java.math.MathContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** Market rates against one base (the trip's home currency), from open.er-api.com. */
data class RateTable(val base: String, val updated: Instant, private val perBase: Map<String, BigDecimal>) {
    /** What one unit of [currency] is worth in [base], to 6 significant digits. Null if unknown. */
    fun toBase(currency: String): BigDecimal? {
        if (currency == base) return BigDecimal.ONE
        val r = perBase[currency]?.takeIf { it.signum() > 0 } ?: return null
        return BigDecimal.ONE.divide(r, MathContext(6)).stripTrailingZeros()
    }
}

/** Parses an open.er-api.com /v6/latest/{base} response. Rates there are "1 base = x currency". */
fun parseRateTable(json: String): RateTable {
    val root = Json.parseToJsonElement(json).jsonObject
    require(root["result"]?.jsonPrimitive?.content == "success") { "rate service error" }
    return RateTable(
        base = root.getValue("base_code").jsonPrimitive.content,
        updated = Instant.ofEpochSecond(root.getValue("time_last_update_unix").jsonPrimitive.long),
        // Keep the text of each number so no digits are lost through Double.
        perBase = root.getValue("rates").jsonObject.mapValues { BigDecimal(it.value.jsonPrimitive.content) },
    )
}

private const val MAX_AGE_MS = 12 * 60 * 60 * 1000L

/** Keeps the last downloaded table per base in [dir], so rates work offline. */
class Rates(private val dir: File) {
    private fun file(base: String) = File(dir, "$base.json")

    fun cached(base: String): RateTable? = runCatching { parseRateTable(file(base).readText()) }.getOrNull()

    /** Downloads a fresh table if the saved one is missing or older than 12 hours. Offline, returns the saved one. */
    suspend fun refresh(base: String): RateTable? = withContext(Dispatchers.IO) {
        val f = file(base)
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < MAX_AGE_MS) return@withContext cached(base)
        try {
            val text = download("https://open.er-api.com/v6/latest/$base")
            val table = parseRateTable(text)
            dir.mkdirs()
            f.writeText(text)
            table
        } catch (e: IOException) {
            Log.w("Rates", "refresh $base failed", e)
            cached(base)
        } catch (e: IllegalArgumentException) {
            Log.w("Rates", "refresh $base failed", e)
            cached(base)
        }
    }

    private fun download(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
