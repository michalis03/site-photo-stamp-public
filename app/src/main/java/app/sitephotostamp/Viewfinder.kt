package app.sitephotostamp

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Good = Color(0xFF4CE07A)
private val Bad = Color(0xFFFF6B5E)

/** The live picture with everything drawn on it. It has the shape of the photo, so what is seen is what is saved. */
@Composable
fun Viewfinder(state: ScreenState, actions: ScreenActions, tilt: () -> Tilt?, modifier: Modifier, preview: @Composable () -> Unit) =
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val shape = if (state.settings.tall) 9f / 16 else 3f / 4
        val width = min(maxWidth, maxHeight * shape)
        val status by rememberUpdatedState(state.camera)
        val act by rememberUpdatedState(actions)
        Box(Modifier.size(width, width / shape).clip(RoundedCornerShape(12.dp)).background(Color.Black)) {
            preview()
            Canvas(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) { detectTransformGestures { _, _, by, _ -> if (by != 1f) act.zoom(status.zoom * by) } }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { act.focus(it.x / size.width, it.y / size.height, false) },
                            onLongPress = { act.focus(it.x / size.width, it.y / size.height, true) },
                        )
                    }
                    .semantics { contentDescription = "Camera picture" },
            ) {
                if (state.settings.grid) grid()
                if (state.settings.level) tilt()?.let { level(it) }
                val project = state.sites.current
                drawIntoCanvas {
                    drawTurnedStamp(it.nativeCanvas, size.width.toInt(), size.height.toInt(), state.camera.rotation, stampHeadline(project, state.now, state.style), project.note, state.style.text.scale)
                }
            }
            state.camera.focus?.let { mark ->
                FocusRing(mark, Modifier.offset(width * mark.x - 36.dp, width / shape * mark.y - 36.dp))
                Brightness(state.camera, actions.brightness)
            }
            if (state.countdown != null) Text(
                "${state.countdown}",
                Modifier.align(Alignment.Center).rotate(state.camera.rotation),
                color = Color.White, fontSize = 120.sp, fontWeight = FontWeight.Bold,
            )
            ZoomButtons(state.camera, actions.zoom, Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp))
            SavedFlash(state.lastPhoto)
        }
    }

private fun DrawScope.grid() {
    for (i in 1..2) {
        val x = size.width * i / 3
        val y = size.height * i / 3
        for ((color, stroke) in listOf(Color(0x66000000) to 3.dp.toPx(), Color(0xB3FFFFFF) to 1.dp.toPx())) {
            drawLine(color, Offset(x, 0f), Offset(x, size.height), stroke)
            drawLine(color, Offset(0f, y), Offset(size.width, y), stroke)
        }
    }
}

private fun DrawScope.level(tilt: Tilt) {
    val color = if (tilt.level) Good else Color.White
    val stroke = 3.dp.toPx()
    if (tilt.flat) {
        val r = 28.dp.toPx()
        drawCircle(Color.White, r, center, style = Stroke(stroke / 2))
        drawCircle(color, r, center + Offset(tilt.x, -tilt.y) * 5.dp.toPx(), style = Stroke(stroke))
        return
    }
    val half = size.minDimension * 0.22f
    // Two short fixed marks, and between them the line that stays parallel to the ground.
    rotate(tilt.straight) {
        for (side in listOf(-1, 1)) drawLine(color, center + Offset(side * half * 1.15f, 0f), center + Offset(side * half * 1.5f, 0f), stroke)
    }
    rotate(tilt.roll) { drawLine(color, center - Offset(half, 0f), center + Offset(half, 0f), stroke) }
}

@Composable
private fun FocusRing(mark: FocusMark, modifier: Modifier) {
    val color = when (mark.state) {
        FocusState.FOCUSING -> Color.White
        FocusState.FOCUSED, FocusState.LOCKED -> Good
        FocusState.FAILED -> Bad
    }
    val label = when (mark.state) {
        FocusState.FOCUSING -> "Focusing"
        FocusState.FOCUSED -> "Focused"
        FocusState.LOCKED -> "Focus and brightness locked"
        FocusState.FAILED -> "Could not focus"
    }
    Box(modifier.size(72.dp).border(2.dp, color, CircleShape).semantics { contentDescription = label }, Alignment.Center) {
        if (mark.state == FocusState.LOCKED) Text(
            "Locked", Modifier.background(Color(0x99000000)), color = color, style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun BoxScope.Brightness(camera: CameraStatus, onChange: (Int) -> Unit) {
    val range = camera.brightnessRange
    if (range.first >= range.last) return
    Row(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color(0x99000000)).padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Text("☀", color = Color.White)
        Slider(
            camera.brightness.toFloat(), { onChange(Math.round(it)) },
            Modifier.weight(1f).semantics { contentDescription = "Brightness" },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
        Text(String.format(Locale.ROOT, "%+.1f", camera.brightness * camera.brightnessStep), color = Color.White)
    }
}

@Composable
private fun ZoomButtons(camera: CameraStatus, onZoom: (Float) -> Unit, modifier: Modifier) {
    val steps = zoomSteps(camera.minZoom, camera.maxZoom)
    if (camera.maxZoom <= camera.minZoom) return
    val current = steps.indexOfLast { it <= camera.zoom + 0.01f }.coerceAtLeast(0)
    Row(modifier, Arrangement.spacedBy(8.dp)) {
        steps.forEachIndexed { i, step ->
            val on = i == current
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(if (on) Color.White else Color(0x99000000))
                    .clickable(role = Role.Button) { onZoom(step) },
                Alignment.Center,
            ) {
                Text(
                    zoomLabel(if (on) camera.zoom else step), Modifier.rotate(camera.rotation),
                    color = if (on) Color.Black else Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                )
            }
        }
    }
}

/** A short green frame each time a photo has really been saved. */
@Composable
private fun SavedFlash(photo: SavedPhoto?) {
    var seen by remember { mutableStateOf(photo) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(photo) {
        if (photo == seen || photo?.fresh != true) return@LaunchedEffect
        seen = photo
        alpha.snapTo(1f)
        alpha.animateTo(0f, tween(600))
    }
    if (alpha.value > 0f) Box(Modifier.fillMaxSize().border(6.dp, Good.copy(alpha = alpha.value), RoundedCornerShape(12.dp)))
}
