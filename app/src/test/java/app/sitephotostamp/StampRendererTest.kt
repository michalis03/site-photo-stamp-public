package app.sitephotostamp

import android.graphics.Bitmap
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StampRendererTest {
    private fun whiteJpeg(orientation: Int): ByteArray {
        val file = File.createTempFile("photo", ".jpg")
        val white = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        file.outputStream().use { white.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return file.readBytes().also { file.delete() }
    }

    private fun assertStampedAtBottom(b: Bitmap) {
        assertTrue("bottom is dark", Color.red(b.getPixel(1, b.height - 2)) < 100)
        assertTrue("top is untouched", Color.red(b.getPixel(1, 1)) > 240)
        assertTrue("top right is untouched", Color.red(b.getPixel(b.width - 2, 1)) > 240)
    }

    @Test fun uprightPhotoKeepsItsSize() {
        val b = stampPhoto(whiteJpeg(ExifInterface.ORIENTATION_NORMAL), "L38", "")
        assertEquals(400 to 300, b.width to b.height)
        assertStampedAtBottom(b)
    }

    @Test fun rotatedPhotoIsStampedAtTheBottomAsViewed() {
        val b = stampPhoto(whiteJpeg(ExifInterface.ORIENTATION_ROTATE_90), "L38", "note")
        assertEquals(300 to 400, b.width to b.height)
        assertStampedAtBottom(b)
    }

    @Test fun whiteTextIsDrawnInTheStrip() {
        val b = stampPhoto(whiteJpeg(ExifInterface.ORIENTATION_NORMAL), "L38 · Core A", "Έλεγχος")
        val bright = (275 until 300).sumOf { y -> (0 until 400).count { x -> Color.red(b.getPixel(x, y)) > 200 } }
        assertTrue("bright pixels: $bright", bright in 1..3000)
    }

    @Test fun fullSizePhotoStaysFullSize() {
        val grey = Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.LTGRAY) }
        val jpeg = java.io.ByteArrayOutputStream().also { grey.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        val b = stampPhoto(jpeg, "L38 · Core A   28/12/2026 14:35", "Αγωγός απορριμμάτων, garbage chute")
        assertEquals(4000 to 3000, b.width to b.height)
        val file = File("build/screens/sample.jpg").apply { parentFile!!.mkdirs() }
        file.outputStream().use { Bitmap.createScaledBitmap(b, 1200, 900, true).compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    @Test fun smallerPhotoKeepsItsShape() {
        val b = stampPhoto(whiteJpeg(ExifInterface.ORIENTATION_ROTATE_90), "L38", "", maxSide = 200)
        assertEquals(150 to 200, b.width to b.height)
        assertStampedAtBottom(b)
        val same = stampPhoto(whiteJpeg(ExifInterface.ORIENTATION_NORMAL), "L38", "", maxSide = 2048)
        assertEquals(400 to 300, same.width to same.height)
    }

    /** The dark edge is where the ground is: turned left the phone's left side is down, and so on. */
    @Test fun liveStampFollowsTheWayThePhoneIsHeld() {
        fun dark(degrees: Float): String {
            val b = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            drawTurnedStamp(android.graphics.Canvas(b), 300, 400, degrees, "L38", "")
            return when {
                Color.red(b.getPixel(150, 398)) < 100 -> "bottom"
                Color.red(b.getPixel(150, 1)) < 100 -> "top"
                Color.red(b.getPixel(1, 200)) < 100 -> "left"
                Color.red(b.getPixel(298, 200)) < 100 -> "right"
                else -> "none"
            }
        }
        assertEquals("bottom", dark(0f))
        assertEquals("left", dark(90f))
        assertEquals("top", dark(180f))
        assertEquals("right", dark(-90f))
    }
}
