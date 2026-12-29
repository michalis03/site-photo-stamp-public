package app.sitephotostamp

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import java.io.IOException
import java.nio.ByteBuffer
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt

data class Photo(val uri: Uri, val name: String, val time: LocalDateTime, val bytes: Long, val width: Int, val height: Int)

/** The photos this app has taken. Android shows it no others without permission to read them all. */
class PhotoLibrary(private val resolver: ContentResolver) {
    private val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /** Newest first. */
    fun list(): List<Photo> {
        val columns = arrayOf(
            MediaColumns._ID, MediaColumns.DISPLAY_NAME, MediaColumns.DATE_TAKEN, MediaColumns.SIZE, MediaColumns.WIDTH, MediaColumns.HEIGHT,
        )
        val found = mutableListOf<Pair<Long, Photo>>()
        resolver.query(images, columns, "${MediaColumns.RELATIVE_PATH}=?", arrayOf(ALBUM), null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val time = LocalDateTime.ofInstant(Instant.ofEpochMilli(c.getLong(2)), ZoneId.systemDefault())
                found += id to Photo(Uri.withAppendedPath(images, "$id"), c.getString(1).orEmpty(), time, c.getLong(3), c.getInt(4), c.getInt(5))
            }
        }
        return found.sortedWith(compareByDescending<Pair<Long, Photo>> { it.second.time }.thenByDescending { it.first }).map { it.second }
    }

    fun delete(photos: List<Photo>) = photos.forEach { resolver.delete(it.uri, null, null) }

    /** The photo as a picture that can be drawn on, made smaller if its longest side is over [maxSide]. */
    @Throws(IOException::class)
    fun load(uri: Uri, maxSide: Int = Int.MAX_VALUE): Bitmap {
        val file = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("The photo could not be opened")
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(file))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
            val by = maxSide.toFloat() / max(info.size.width, info.size.height)
            if (by < 1) decoder.setTargetSize((info.size.width * by).roundToInt().coerceAtLeast(1), (info.size.height * by).roundToInt().coerceAtLeast(1))
        }
    }
}
