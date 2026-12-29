package app.sitephotostamp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import java.io.File

/** Draws the screen to app/build/screens so it can be looked at. Dialogs are separate windows and are not drawn. */
fun AndroidComposeTestRule<*, out ComponentActivity>.savePicture(name: String) {
    val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
    waitForIdle()
    runOnUiThread {
        val view = activity.window.decorView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(image))
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

/** A simple drawn building site, so the pictures of the app do not need a real photo. */
fun drawSampleScene(canvas: Canvas, width: Float, height: Float) {
    fun box(color: Long, x: Double, y: Double, w: Double, h: Double) = canvas.drawRect(
        (x * width).toFloat(), (y * height).toFloat(), ((x + w) * width).toFloat(), ((y + h) * height).toFloat(),
        Paint().apply { this.color = color.toInt() },
    )
    box(0xFFA9C4D6, 0.0, 0.0, 1.0, 1.0) // sky
    box(0xFF7E8F9B, 0.0, 0.42, 0.3, 0.3)
    box(0xFF90A0AB, 0.62, 0.34, 0.38, 0.4)
    box(0xFF8D8983, 0.0, 0.7, 1.0, 0.3) // floor
    box(0xFF77736D, 0.0, 0.0, 1.0, 0.13) // slab above
    for (x in listOf(0.06, 0.44, 0.84)) {
        box(0xFFB3AEA6, x, 0.13, 0.1, 0.63)
        box(0xFF9A958D, x + 0.07, 0.13, 0.03, 0.63)
    }
    box(0xFFFF8F1F, 0.0, 0.56, 1.0, 0.018) // guard rail
    box(0xFFFF8F1F, 0.0, 0.65, 1.0, 0.012)
}
