package app.sitephotostamp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.provider.MediaStore.MediaColumns
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoLogicTest {
    private val app = RuntimeEnvironment.getApplication()
    private val resolver = app.contentResolver
    private val gallery = FakeGallery()
    private val store = PhotoStore(resolver, app.cacheDir)
    private val library = PhotoLibrary(resolver)
    private val time = LocalDateTime.of(2026, 12, 29, 14, 35, 9)
    private val files = mutableListOf<ByteArrayOutputStream>()

    @Before fun setUp() {
        ShadowContentResolver.registerProviderInternal("media", gallery)
        gallery.onInsert = { uri ->
            val file = ByteArrayOutputStream().also { files += it }
            shadowOf(resolver).registerOutputStreamSupplier(uri) { file }
            shadowOf(resolver).registerInputStreamSupplier(uri) { file.toByteArray().inputStream() }
        }
    }

    private fun white() = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

    @Test fun newestPhotoFirst() {
        store.save(white(), "old", time.minusDays(1))
        store.save(white(), "new", time)
        store.save(white(), "same-minute", time)
        assertEquals(listOf("same-minute.jpg", "new.jpg", "old.jpg"), library.list().map { it.name })
        assertEquals(time, library.list()[0].time)
        library.delete(library.list().take(2))
        assertEquals(listOf("old.jpg"), library.list().map { it.name })
    }

    @Test fun drawingIsSavedAsACopy() {
        store.save(white(), "L38_2026-12-29_1435", time)
        val before = files[0].toByteArray()
        val box = Mark(Tool.BOX, Color.RED, 0.05f, listOf(Offset(0.25f, 0.25f), Offset(0.75f, 0.75f)))
        saveMarked(library, store, library.list()[0], listOf(box))
        assertEquals(listOf("L38_2026-12-29_1435_marked.jpg", "L38_2026-12-29_1435.jpg"), library.list().map { it.name })
        assertTrue("original untouched", before.contentEquals(files[0].toByteArray()))
        val b = files[1].toByteArray().let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        assertEquals(400 to 300, b.width to b.height)
        assertTrue(Color.green(b.getPixel(100, 150)) < 80)
        assertTrue(Color.green(b.getPixel(200, 150)) > 220)
        saveMarked(library, store, library.list()[0], listOf(box))
        assertEquals("L38_2026-12-29_1435_marked_2.jpg", library.list()[0].name)
        assertEquals("Pictures/Site Photos/", gallery.rows.values.last().getAsString(MediaColumns.RELATIVE_PATH))
    }

    @Test fun everyToolLeavesInk() {
        for (tool in Tool.entries) {
            val b = white()
            drawMarks(Canvas(b), 400, 300, listOf(Mark(tool, Color.RED, 0.02f, listOf(Offset(0.2f, 0.2f), Offset(0.5f, 0.6f), Offset(0.8f, 0.8f)))))
            val ink = (0 until 300).sumOf { y -> (0 until 400).count { x -> Color.green(b.getPixel(x, y)) < 100 } }
            assertTrue("$tool: $ink", ink in 1000..12000)
        }
        val dot = white()
        drawMarks(Canvas(dot), 400, 300, listOf(Mark(Tool.PEN, Color.RED, 0.02f, listOf(Offset(0.5f, 0.5f)))))
        assertTrue(Color.green(dot.getPixel(200, 150)) < 100)
    }

    @Test fun zoomKeepsThePointUnderTheFingers() {
        val size = Size(400f, 600f)
        val z = ZoomState()
        val finger = Offset(300f, 200f)
        val under = z.toPicture(finger, size)
        z.change(finger, Offset.Zero, 3f, size)
        assertEquals(3f, z.scale, 0.001f)
        assertEquals(under.x, z.toPicture(finger, size).x, 0.01f)
        assertEquals(under.y, z.toPicture(finger, size).y, 0.01f)
        z.change(finger, Offset(9999f, 9999f), 1f, size)
        assertEquals("no empty border", 0f, z.toPicture(Offset.Zero, size).x, 0.01f)
        z.change(finger, Offset.Zero, 0.01f, size)
        assertEquals(1f, z.scale, 0f)
        assertEquals(Offset.Zero, z.offset)
    }

    @Test fun stampStyles() {
        val p = Project(name = "x", sections = listOf(Section(name = "Level", picked = "L38")))
        assertEquals("L38   29/12/2026 14:35", stampHeadline(p, time))
        assertEquals("L38   2026-12-29 02:35 PM", stampHeadline(p, time, StampStyle(date = DateStyle.YEAR_FIRST, hours24 = false)))
        assertEquals("L38   12/29/2026 14:35", stampHeadline(p, time, StampStyle(date = DateStyle.MONTH_FIRST)))
        fun size(t: TextSize) = layoutStamp(3000, 4000, "L38", "", t.scale) { s, z -> s.length * z / 2 }.textSize
        assertTrue(size(TextSize.SMALL) < size(TextSize.MEDIUM) && size(TextSize.MEDIUM) < size(TextSize.LARGE))
        val prefs = app.getSharedPreferences("t", Context.MODE_PRIVATE)
        assertEquals(StampStyle(), StampStyleStore(prefs).load())
        val style = StampStyle(TextSize.LARGE, DateStyle.MONTH_FIRST, false)
        StampStyleStore(prefs).save(style)
        assertEquals(style, StampStyleStore(prefs).load())
    }
}
