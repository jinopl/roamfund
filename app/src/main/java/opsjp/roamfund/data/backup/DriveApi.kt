package opsjp.roamfund.data.backup

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** The backup in Drive. [md5] tells whether it is the one this phone wrote last. */
data class DriveFile(val id: String, val modified: Instant, val md5: String)

/** Google refused the access token. */
class DriveSignInExpired : IOException("HTTP 401")

private const val FILES = "https://www.googleapis.com/drive/v3/files"
private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
private const val FILE_FIELDS = "id,modifiedTime,md5Checksum"
private const val FOLDER_TYPE = "application/vnd.google-apps.folder"

fun parseDriveFile(file: JsonObject) = DriveFile(
    id = file.text("id"),
    modified = Instant.parse(file.text("modifiedTime")),
    md5 = file.text("md5Checksum"),
)

/** What to tell the user when Drive answers with an error. */
fun driveProblem(code: Int, body: String): BackupProblem = BackupProblem(
    if ("storageQuotaExceeded" in body) "Your Google Drive is full. Free up some space, then back up again."
    else "Google Drive couldn't do that (error $code). Try again later.",
)

private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.content ?: throw IOException("no $key")

/** The few Drive calls a backup needs. The drive.file permission means it only ever sees files Roamfund made. */
class DriveApi(private val token: String) {
    fun email(): String =
        json("GET", "https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)").getValue("user").jsonObject.text("emailAddress")

    /** The newest file called [name], wherever the user has moved it, or null. Ignores the trash. */
    fun find(name: String): DriveFile? = first("name = '$name' and trashed = false", FILE_FIELDS)?.let(::parseDriveFile)

    /** Saves [content] as [name] in [folder], or over [existing]. Drive swaps the file only once all of it has arrived. */
    fun upload(content: File, name: String, folder: String, existing: DriveFile?): DriveFile {
        val query = "?uploadType=resumable&fields=$FILE_FIELDS"
        val session = if (existing != null) {
            call("PATCH", "$UPLOAD/${existing.id}$query", "{}") { it.getHeaderField("Location") }
        } else {
            val parent = folderId(folder)
            val metadata = buildJsonObject {
                put("name", name)
                put("mimeType", "application/zip")
                putJsonArray("parents") { add(JsonPrimitive(parent)) }
            }
            call("POST", "$UPLOAD$query", metadata.toString()) { it.getHeaderField("Location") }
        } ?: throw IOException("no upload address")
        val conn = open("PUT", session)
        try {
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(content.length())
            conn.outputStream.use { out -> content.inputStream().use { it.copyTo(out) } }
            check(conn)
            return parseDriveFile(parse(conn))
        } finally {
            conn.disconnect()
        }
    }

    fun download(file: DriveFile, target: File) = call("GET", "$FILES/${file.id}?alt=media", null) { conn ->
        conn.inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
    }

    private fun folderId(name: String): String {
        first("name = '$name' and mimeType = '$FOLDER_TYPE' and trashed = false", "id")?.let { return it.text("id") }
        val metadata = buildJsonObject { put("name", name); put("mimeType", FOLDER_TYPE) }
        return json("POST", "$FILES?fields=id", metadata.toString()).text("id")
    }

    private fun first(query: String, fields: String): JsonObject? {
        val q = URLEncoder.encode(query, "UTF-8")
        val files = json("GET", "$FILES?q=$q&orderBy=modifiedTime%20desc&pageSize=1&fields=files($fields)")
        return files["files"]?.jsonArray?.firstOrNull()?.jsonObject
    }

    private fun json(method: String, url: String, body: String? = null) = call(method, url, body, ::parse)

    private fun parse(conn: HttpURLConnection): JsonObject = try {
        Json.parseToJsonElement(conn.inputStream.bufferedReader().use { it.readText() }).jsonObject
    } catch (e: IllegalArgumentException) {
        throw IOException("unexpected answer", e)
    }

    private fun <T> call(method: String, url: String, body: String?, read: (HttpURLConnection) -> T): T {
        val conn = open(method, url)
        try {
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            check(conn)
            return read(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun open(method: String, url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 15_000
        readTimeout = 60_000
        setRequestProperty("Authorization", "Bearer $token")
    }

    private fun check(conn: HttpURLConnection) {
        val code = conn.responseCode
        if (code == 401) throw DriveSignInExpired()
        if (code !in 200..299) throw driveProblem(code, conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty())
    }
}
