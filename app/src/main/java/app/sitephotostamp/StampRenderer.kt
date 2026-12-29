package app.sitephotostamp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/** Turns the photo upright, shrinks it if its longest side is over [maxSide], then draws the strip. */
fun stampPhoto(jpeg: ByteArray, headline: String, note: String, maxSide: Int = Int.MAX_VALUE, scale: Float = 1f): Bitmap {
    val photo = shrink(upright(jpeg), maxSide).editable()
    drawStamp(Canvas(photo), photo.width, photo.height, headline, note, scale)
    return photo
}

/** Draws the strip along the bottom. Used for the photo and for the live picture, so both look the same. */
fun drawStamp(canvas: Canvas, width: Int, height: Int, headline: String, note: String, scale: Float = 1f) {
    if (width <= 0 || height <= 0) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
    }
    val layout = layoutStamp(width, height, headline, note, scale) { text, size ->
        paint.textSize = size
        paint.measureText(text)
    }
    val top = (height - layout.stripHeight).toFloat()
    canvas.drawRect(0f, top, width.toFloat(), height.toFloat(), Paint().apply { color = 0xC0000000.toInt() })
    paint.textSize = layout.textSize
    layout.lines.forEachIndexed { i, line ->
        val baseline = top + layout.padding / 2 + i * layout.lineHeight + layout.textSize
        canvas.drawText(line, layout.padding, baseline, paint)
    }
}

/** The strip on the live picture, along the edge that is the bottom as the phone is held. [degrees] is 0, 90, 180 or -90. */
fun drawTurnedStamp(canvas: Canvas, width: Int, height: Int, degrees: Float, headline: String, note: String, scale: Float = 1f) {
    val sideways = degrees % 180 != 0f
    val w = if (sideways) height else width
    val h = if (sideways) width else height
    canvas.save()
    canvas.translate(width / 2f, height / 2f)
    canvas.rotate(degrees)
    canvas.translate(-w / 2f, -h / 2f)
    drawStamp(canvas, w, h, headline, note, scale)
    canvas.restore()
}

private fun upright(jpeg: ByteArray): Bitmap {
    val options = BitmapFactory.Options().apply { inMutable = true }
    val raw = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)
        ?: throw IOException("The camera returned a photo that can't be read")
    val exif = ExifInterface(jpeg.inputStream())
    if (exif.rotationDegrees == 0 && !exif.isFlipped) return raw
    val matrix = Matrix().apply {
        if (exif.isFlipped) postScale(-1f, 1f)
        postRotate(exif.rotationDegrees.toFloat())
    }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also { if (it !== raw) raw.recycle() }
}

private fun shrink(photo: Bitmap, maxSide: Int): Bitmap {
    val side = max(photo.width, photo.height)
    if (side <= maxSide) return photo
    val by = maxSide.toFloat() / side
    return photo.scale((photo.width * by).roundToInt(), (photo.height * by).roundToInt()).also { if (it !== photo) photo.recycle() }
}

private fun Bitmap.editable(): Bitmap =
    if (isMutable) this else copy(Bitmap.Config.ARGB_8888, true).also { recycle() }
