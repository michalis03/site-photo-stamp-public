package app.sitephotostamp

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore.MediaColumns
import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDateTime

/** Stands in for the phone's photo library. */
class FakeGallery : ContentProvider() {
    val rows = linkedMapOf<String, ContentValues>()
    var onInsert: (Uri) -> Unit = {}
    private var next = 1
    override fun onCreate() = true
    override fun insert(uri: Uri, values: ContentValues?): Uri {
        val row = Uri.withAppendedPath(uri, "${next++}")
        rows[row.toString()] = ContentValues(values)
        onInsert(row)
        return row
    }
    override fun query(uri: Uri, p: Array<String>?, sel: String?, args: Array<String>?, sort: String?): Cursor =
        MatrixCursor(p!!).apply {
            rows.filter { (_, v) -> args!!.size < 2 || v.getAsString(MediaColumns.DISPLAY_NAME) == args[1] }.forEach { (key, v) ->
                addRow(p.map { if (it == MediaColumns._ID) key.substringAfterLast("/").toLong() else v.get(it) })
            }
        }
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?): Int {
        val row = rows[uri.toString()] ?: return 0
        row.putAll(v)
        return 1
    }
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = if (rows.remove(uri.toString()) != null) 1 else 0
    override fun getType(uri: Uri) = "image/jpeg"
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoStoreTest {
    private val app = RuntimeEnvironment.getApplication()
    private val resolver = app.contentResolver
    private val gallery = FakeGallery()
    private val store = PhotoStore(resolver, app.cacheDir)
    private val photo = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888)
    private val time = LocalDateTime.of(2026, 12, 28, 14, 35, 9)

    @Before fun setUp() = ShadowContentResolver.registerProviderInternal("media", gallery)

    private fun writeTo(stream: () -> OutputStream) {
        gallery.onInsert = { shadowOf(resolver).registerOutputStreamSupplier(it) { stream() } }
    }

    @Test fun sameMinuteGivesTwoFinishedPhotos() {
        writeTo { ByteArrayOutputStream() }
        repeat(2) { store.save(photo, "x", time) }
        val rows = gallery.rows.values.toList()
        assertEquals(listOf("x.jpg", "x_2.jpg"), rows.map { it.getAsString(MediaColumns.DISPLAY_NAME) })
        assertEquals(listOf(0, 0), rows.map { it.getAsInteger(MediaColumns.IS_PENDING) })
        assertEquals("Pictures/Site Photos/", rows[0].getAsString(MediaColumns.RELATIVE_PATH))
    }

    @Test fun dateTakenIsInTheFile() {
        val out = ByteArrayOutputStream()
        writeTo { out }
        store.save(photo, "x", time)
        val exif = ExifInterface(out.toByteArray().inputStream())
        assertEquals("2026:12:28 14:35:09", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
    }

    @Test fun failedWriteLeavesNothingBehind() {
        writeTo { object : OutputStream() { override fun write(b: Int) = throw IOException("No space left") } }
        assertThrows(IOException::class.java) { store.save(photo, "x", time) }
        assertEquals(0, gallery.rows.size)
        assertEquals(0, app.cacheDir.listFiles().orEmpty().size)
    }
}
