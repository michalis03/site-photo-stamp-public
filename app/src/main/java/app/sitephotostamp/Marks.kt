package app.sitephotostamp

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

enum class Tool(val label: String, val icon: Int) {
    ARROW("Arrow", R.drawable.ic_arrow),
    PEN("Pen", R.drawable.ic_pen),
    BOX("Box", R.drawable.ic_box),
    CIRCLE("Circle", R.drawable.ic_circle),
}

/**
 * One thing drawn on a photo. [points] are parts of the picture from 0 to 1, and [width] is a part of its
 * shorter side, so the drawing looks the same on the screen and in the full-size photo.
 * All tools but the pen use only the first and the last point.
 */
data class Mark(val tool: Tool, val color: Int, val width: Float, val points: List<Offset>)

fun drawMarks(canvas: Canvas, width: Int, height: Int, marks: List<Mark>) = marks.forEach { mark ->
    val stroke = mark.width * min(width, height)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = mark.color
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val points = mark.points.map { Offset(it.x * width, it.y * height) }
    val a = points.first()
    val b = points.last()
    when (mark.tool) {
        Tool.PEN ->
            if (points.size == 1) canvas.drawPoint(a.x, a.y, paint)
            else canvas.drawPath(Path().apply { moveTo(a.x, a.y); points.drop(1).forEach { lineTo(it.x, it.y) } }, paint)
        Tool.BOX -> canvas.drawRect(min(a.x, b.x), min(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y), paint)
        Tool.CIRCLE -> canvas.drawOval(min(a.x, b.x), min(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y), paint)
        Tool.ARROW -> {
            canvas.drawLine(a.x, a.y, b.x, b.y, paint)
            val direction = atan2(b.y - a.y, b.x - a.x)
            val head = min(stroke * 5, hypot(b.x - a.x, b.y - a.y) * 0.5f)
            for (side in listOf(-1, 1)) {
                val angle = direction + PI.toFloat() + side * 0.5f
                canvas.drawLine(b.x, b.y, b.x + head * cos(angle), b.y + head * sin(angle), paint)
            }
        }
    }
}

/** Saves the photo with the drawing on it as a new photo beside the original, which stays as it is. */
fun saveMarked(library: PhotoLibrary, store: PhotoStore, photo: Photo, marks: List<Mark>): Uri {
    val picture = library.load(photo.uri)
    drawMarks(Canvas(picture), picture.width, picture.height, marks)
    val base = photo.name.removeSuffix(".jpg").replace(Regex("""_marked(_\d+)?$"""), "")
    return store.save(picture, "${base}_marked", photo.time).also { picture.recycle() }
}
