package app.sitephotostamp

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

const val ALBUM = "Pictures/Site Photos/"
private val EXIF_TIME = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.ROOT)

/** Saves finished photos to the gallery. A photo is only visible there once it is complete. */
class PhotoStore(private val resolver: ContentResolver, private val tempDir: File) {
    private val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    @Throws(IOException::class)
    fun save(photo: Bitmap, baseName: String, time: LocalDateTime): Uri {
        var temp: File? = null
        var row: Uri? = null
        try {
            temp = File.createTempFile("stamp", ".jpg", tempDir)
            writeJpeg(photo, temp, time)
            row = resolver.insert(images, ContentValues().apply {
                put(MediaColumns.DISPLAY_NAME, uniqueName(baseName, ::exists))
                put(MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaColumns.RELATIVE_PATH, ALBUM)
                put(MediaColumns.DATE_TAKEN, time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                put(MediaColumns.IS_PENDING, 1)
            }) ?: throw IOException("The gallery did not accept the photo")
            val out = resolver.openOutputStream(row) ?: throw IOException("The gallery could not be opened")
            out.use { o -> temp.inputStream().use { it.copyTo(o) } }
            val finished = resolver.update(row, ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }, null, null)
            if (finished != 1) throw IOException("The gallery did not finish saving the photo")
            return row
        } catch (e: Exception) {
            row?.let { runCatching { resolver.delete(it, null, null) } }
            throw e as? IOException ?: IOException(e.message, e)
        } finally {
            temp?.delete()
        }
    }

    private fun writeJpeg(photo: Bitmap, file: File, time: LocalDateTime) {
        val written = file.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (!written) throw IOException("The photo could not be written")
        ExifInterface(file).apply {
            val stamp = EXIF_TIME.format(time)
            setAttribute(ExifInterface.TAG_DATETIME, stamp)
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, stamp)
            saveAttributes()
        }
    }

    private fun exists(name: String): Boolean =
        resolver.query(
            images,
            arrayOf(MediaColumns._ID),
            "${MediaColumns.RELATIVE_PATH}=? AND ${MediaColumns.DISPLAY_NAME}=?",
            arrayOf(ALBUM, name),
            null,
        )?.use { it.count > 0 } ?: false
}
