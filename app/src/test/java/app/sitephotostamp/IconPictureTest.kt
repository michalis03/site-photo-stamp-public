package app.sitephotostamp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconPictureTest {
    /** Everything must stay inside the circle that every phone shows (66 of 108). */
    @Test fun iconFitsInsideTheSafeCircle() {
        val app = RuntimeEnvironment.getApplication()
        val front = app.getDrawable(R.drawable.ic_foreground)!!
        val b = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
        front.setBounds(0, 0, 432, 432)
        front.draw(Canvas(b))
        val outside = (0 until 432).sumOf { y -> (0 until 432).count { x -> Color.alpha(b.getPixel(x, y)) > 0 && Math.hypot(x - 216.0, y - 216.0) > 133 } }
        assertEquals(0, outside)
        val whole = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
        Canvas(whole).apply {
            clipPath(Path().apply { addCircle(216f, 216f, 144f, Path.Direction.CW) })
            drawColor(app.getColor(R.color.icon_background))
            front.draw(this)
        }
        File("build/screens").mkdirs()
        File("build/screens/icon.png").outputStream().use { whole.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
