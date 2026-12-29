package app.sitephotostamp

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.toSize

private val INKS = listOf(
    "Red" to 0xFFFF2D20.toInt(), "Yellow" to 0xFFFFD400.toInt(), "Blue" to 0xFF1E88FF.toInt(),
    "White" to 0xFFFFFFFF.toInt(), "Black" to 0xFF000000.toInt(),
)
private val WIDTHS = listOf("Thin" to 0.005f, "Medium" to 0.01f, "Thick" to 0.02f)

/** Draw with one finger, zoom with two. The drawing itself is kept by the caller. */
@Composable
fun DrawScreen(
    photo: Photo,
    load: suspend (Photo) -> Bitmap?,
    marks: List<Mark>,
    onMarks: (List<Mark>) -> Unit,
    saving: Boolean,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
    var tool by rememberSaveable { mutableStateOf(Tool.ARROW) }
    var ink by rememberSaveable { mutableIntStateOf(INKS[0].second) }
    var width by rememberSaveable { mutableFloatStateOf(WIDTHS[1].second) }
    var leaving by remember { mutableStateOf(false) }
    val back = { if (saving) Unit else if (marks.isEmpty()) onBack() else leaving = true }
    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize()) {
        ScreenBar("Draw", back) {
            BarIcon(R.drawable.ic_undo, "Undo", enabled = marks.isNotEmpty() && !saving) { onMarks(marks.dropLast(1)) }
            Button(onSave, Modifier.padding(horizontal = 8.dp), enabled = marks.isNotEmpty() && !saving) { Text(if (saving) "Saving…" else "Save copy") }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            val shape = if (photo.width > 0 && photo.height > 0) photo.width.toFloat() / photo.height else 3f / 4
            val w = min(maxWidth, maxHeight * shape)
            Sheet(photo, load, marks, tool, ink, width, !saving, { onMarks(marks + it) }, Modifier.size(w, w / shape))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceEvenly) {
            Tool.entries.forEach { t ->
                Choice(t.label, t == tool, { tool = t }) { Icon(painterResource(t.icon), null) }
            }
            WIDTHS.forEach { (name, value) ->
                Choice(name, value == width, { width = value }) {
                    Box(Modifier.size((value * 1000).dp + 3.dp).background(Color.White, CircleShape))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.SpaceEvenly) {
            INKS.forEach { (name, color) ->
                Choice(name, color == ink, { ink = color }) {
                    Box(Modifier.size(28.dp).background(Color(color), CircleShape).border(1.dp, Color.Gray, CircleShape))
                }
            }
        }
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Discard the drawing?") },
        text = { Text("The photo itself stays as it was.") },
        confirmButton = { TextButton({ leaving = false; onBack() }) { Text("Discard") } },
        dismissButton = { TextButton({ leaving = false }) { Text("Keep drawing") } },
    )
}

@Composable
private fun Sheet(
    photo: Photo, load: suspend (Photo) -> Bitmap?, marks: List<Mark>, tool: Tool, ink: Int, width: Float, enabled: Boolean,
    onDone: (Mark) -> Unit, modifier: Modifier,
) {
    val zoom = remember { ZoomState() }
    var current by remember { mutableStateOf<Mark?>(null) }
    val newMark by rememberUpdatedState { at: Offset -> Mark(tool, ink, width, listOf(at)) }
    val done by rememberUpdatedState(onDone)
    val drawing = if (!enabled) Modifier else Modifier.pointerInput(zoom) {
        awaitEachGesture {
            fun part(p: Offset) = zoom.toPicture(p, size.toSize()).let { Offset((it.x / size.width).coerceIn(0f, 1f), (it.y / size.height).coerceIn(0f, 1f)) }
            val down = awaitFirstDown()
            down.consume()
            current = newMark(part(down.position))
            var zooming = false
            do {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } > 1) {
                    zooming = true
                    current = null // a second finger means zoom, not a line
                }
                if (zooming) zoom.follow(event, size.toSize())
                else event.changes.firstOrNull { it.id == down.id }?.let { c -> current = current?.let { it.copy(points = it.points + part(c.position)) } }
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            // A tap makes a dot with the pen, and nothing with the other tools.
            current?.let { m -> if (m.tool == Tool.PEN || (m.points.last() - m.points.first()).getDistance() > 0.01f) done(m) }
            current = null
        }
    }
    Box(modifier.clipToBounds().then(drawing).semantics { contentDescription = "Picture to draw on" }, Alignment.Center) {
        Box(Modifier.fillMaxSize().zoomed(zoom), Alignment.Center) {
            Picture(photo, load, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                drawIntoCanvas { drawMarks(it.nativeCanvas, size.width.toInt(), size.height.toInt(), marks + listOfNotNull(current)) }
            }
        }
    }
}

@Composable
private fun Choice(name: String, on: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) = Box(
    Modifier.size(48.dp).clip(CircleShape)
        .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
        .border(2.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
        .selectable(on, role = Role.RadioButton, onClick = onClick)
        .semantics { contentDescription = name },
    Alignment.Center,
) { content() }
