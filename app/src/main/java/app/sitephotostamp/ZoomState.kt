package app.sitephotostamp

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.toSize

/** How far a picture is zoomed in and moved. It never leaves an empty border. */
class ZoomState {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set

    /** Zooms [by] around [at], then moves by [pan]. */
    fun change(at: Offset, pan: Offset, by: Float, size: Size) {
        val new = (scale * by).coerceIn(1f, 8f)
        val from = at - size.center
        val moved = (offset - from) * (new / scale) + from + pan
        val x = size.width * (new - 1) / 2
        val y = size.height * (new - 1) / 2
        scale = new
        offset = Offset(moved.x.coerceIn(-x, x) + 0f, moved.y.coerceIn(-y, y) + 0f)
    }

    fun toPicture(point: Offset, size: Size): Offset = (point - size.center - offset) / scale + size.center

    fun follow(event: PointerEvent, size: Size) {
        if (event.changes.none { it.pressed && it.previousPressed }) return
        change(event.calculateCentroid(), event.calculatePan(), event.calculateZoom(), size)
    }
}

fun Modifier.zoomed(state: ZoomState) = graphicsLayer {
    scaleX = state.scale
    scaleY = state.scale
    translationX = state.offset.x
    translationY = state.offset.y
}

/** Two fingers zoom. One finger moves the picture once it is zoomed; before that it is left for swiping. */
fun Modifier.zoomWithFingers(state: ZoomState) = pointerInput(state) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } > 1 || state.scale > 1f) {
                state.follow(event, size.toSize())
                event.changes.forEach { if (it.position != it.previousPosition) it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}
