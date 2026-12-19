package opsjp.roamfund.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import kotlin.math.max

// Receipts are stored as resized JPEGs in files/receipts, referenced by file name.

private const val MAX_SIDE = 1600

fun receiptFile(context: Context, name: String) = File(File(context.filesDir, "receipts"), name)

/** Copies a picked or captured photo into the receipts folder, upright and resized. Returns its file name. */
fun importReceipt(context: Context, source: Uri): String {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, source)) { decoder, info, _ ->
        val scale = MAX_SIDE.toFloat() / max(info.size.width, info.size.height)
        if (scale < 1) decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val name = "${UUID.randomUUID()}.jpg"
    val file = receiptFile(context, name)
    file.parentFile!!.mkdirs()
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    return name
}

fun deleteReceipt(context: Context, name: String?) {
    if (name != null) receiptFile(context, name).delete()
}

/** A content:// address the camera app can write a new photo to. */
fun cameraTarget(context: Context): Uri {
    val file = File(File(context.cacheDir, "camera"), "capture.jpg")
    file.parentFile!!.mkdirs()
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}
