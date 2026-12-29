package app.sitephotostamp

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.time.LocalDateTime

enum class FocusState { FOCUSING, FOCUSED, FAILED, LOCKED }

/** Where the focus ring is, as parts of the picture from 0 to 1. */
data class FocusMark(val x: Float, val y: Float, val state: FocusState)

/** What the camera can do and is doing. [rotation] turns things on the screen upright, in degrees. */
data class CameraStatus(
    val zoom: Float = 1f,
    val minZoom: Float = 1f,
    val maxZoom: Float = 1f,
    val hasFlash: Boolean = true,
    val hasBothCameras: Boolean = true,
    val hasLevel: Boolean = true,
    val rotation: Float = 0f,
    val focus: FocusMark? = null,
    val brightness: Int = 0,
    val brightnessRange: IntRange = 0..0,
    val brightnessStep: Float = 0f,
)

data class ScreenState(
    val sites: Sites,
    val busy: Boolean,
    val lastPhoto: SavedPhoto?,
    val problem: Problem?,
    val settings: CameraSettings,
    val camera: CameraStatus,
    val timer: Int,
    val countdown: Int?,
    val now: LocalDateTime,
    val style: StampStyle = StampStyle(),
)

class ScreenActions(
    val change: (Sites) -> Unit = {},
    val shutter: () -> Unit = {},
    val openPhoto: (SavedPhoto) -> Unit = {},
    val sharePhoto: (SavedPhoto) -> Unit = {},
    val retry: () -> Unit = {},
    val dismissProblem: () -> Unit = {},
    val editProject: () -> Unit = {},
    val newProject: () -> Unit = {},
    val allPhotos: () -> Unit = {},
    val stampSettings: () -> Unit = {},
    val settings: (CameraSettings) -> Unit = {},
    val zoom: (Float) -> Unit = {},
    val focus: (x: Float, y: Float, lock: Boolean) -> Unit = { _, _, _ -> },
    val brightness: (Int) -> Unit = {},
    val timer: (Int) -> Unit = {},
)

@Composable
fun CameraScreen(state: ScreenState, actions: ScreenActions, tilt: () -> Tilt?, preview: @Composable () -> Unit) {
    var picking by rememberSaveable { mutableStateOf<String?>(null) } // a section id
    val sites = state.sites
    val project = sites.current
    val problem = state.problem
    val settings = state.settings
    val focus = LocalFocusManager.current
    val side = Modifier.padding(horizontal = 12.dp)

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TopBar(state, actions)
        Viewfinder(state, actions, tilt, Modifier.fillMaxWidth().weight(1f).then(if (settings.minimized) Modifier else side), preview)
        if (settings.minimized) Folded(project, side) { actions.settings(settings.copy(minimized = false)) }
        else {
            // Four sections look better as 2 + 2 than as 3 + 1.
            project.sections.chunked(if (project.sections.size == 4) 2 else 3).forEach { row ->
                Row(side, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { SectionButton(it, Modifier.weight(1f)) { picking = it.id } }
                }
            }
            Row(side, verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = project.note,
                    onValueChange = { actions.change(sites.with(project.copy(note = it))) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    trailingIcon = {
                        if (project.note.isNotEmpty()) TextButton({ actions.change(sites.with(project.copy(note = ""))) }) { Text("Clear") }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                )
                IconButton({ focus.clearFocus(); actions.settings(settings.copy(minimized = true)) }, Modifier.size(56.dp)) {
                    Icon(painterResource(R.drawable.ic_down), "Minimize sections", Modifier.size(32.dp))
                }
            }
        }
        BottomBar(state, actions) { focus.clearFocus(); actions.shutter() }
    }

    project.sections.firstOrNull { it.id == picking }?.let { section ->
        Picker(section, { picking = null }) { actions.change(sites.with(project.with(it))); picking = null }
    }
    if (problem != null) ProblemDialog(problem, actions.retry, actions.dismissProblem)
}

@Composable
fun ProblemDialog(problem: Problem, onRetry: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = {}, // stays until a button is pressed
    title = { Text("Problem") },
    text = { Text(problem.message) },
    confirmButton = {
        if (problem.canRetry) TextButton(onRetry) { Text("Try again") }
        else TextButton(onDismiss) { Text("OK") }
    },
    dismissButton = { if (problem.canRetry) TextButton(onDismiss) { Text("Discard photo") } },
)

@Composable
private fun PickButton(text: String, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = if (picked) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()
    Button(onClick, modifier.height(60.dp), colors = colors, shape = RoundedCornerShape(12.dp)) {
        Text(text, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Shutter(enabled: Boolean, busy: Boolean, counting: Boolean, onClick: () -> Unit) {
    val color = if (enabled) Color.White else Color.DarkGray
    Box(
        Modifier.size(80.dp).border(4.dp, color, CircleShape).padding(9.dp).clip(CircleShape).background(color)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (counting) "Cancel timer" else "Take photo" },
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(color = Color.White)
        else if (counting) Text("✕", color = Color.Black, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun ProjectMenu(sites: Sites, onSelect: (String) -> Unit, onEdit: () -> Unit, onNew: () -> Unit, modifier: Modifier) = Box(modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton({ open = true }) {
        Text("${sites.current.name} ▾", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    DropdownMenu(open, { open = false }) {
        sites.projects.forEach { p ->
            val current = p.id == sites.current.id
            DropdownMenuItem({ Text(if (current) "✓ ${p.name}" else p.name) }, { open = false; onSelect(p.id) })
        }
        HorizontalDivider()
        DropdownMenuItem({ Text("Edit this project") }, { open = false; onEdit() })
        DropdownMenuItem({ Text("New project") }, { open = false; onNew() })
    }
}

/** Filled when a value is picked, outlined when the section is empty. */
@Composable
private fun SectionButton(section: Section, modifier: Modifier, onClick: () -> Unit) {
    val content: @Composable RowScope.() -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(section.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(section.picked ?: "empty", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    val size = modifier.heightIn(min = 64.dp)
    val shape = RoundedCornerShape(12.dp)
    val padding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
    if (section.picked != null) Button(onClick, size, shape = shape, contentPadding = padding, content = content)
    else OutlinedButton(onClick, size, shape = shape, contentPadding = padding, content = content)
}

@Composable
private fun Picker(section: Section, onClose: () -> Unit, onPick: (Section) -> Unit) = Dialog(onClose) { PickerContent(section, onPick) }

/** Apart from the pop-up window, because text fields inside one never settle in tests on the PC. */
@Composable
fun PickerContent(section: Section, onPick: (Section) -> Unit) {
    var typing by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    Surface(shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text(section.name, style = MaterialTheme.typography.titleLarge)
            PickButton("Leave empty", section.picked == null, Modifier.fillMaxWidth()) { onPick(section.copy(picked = null)) }
            LazyVerticalGrid(
                GridCells.Adaptive(92.dp),
                Modifier.weight(1f, fill = false),
                state = rememberLazyGridState(section.values.indexOf(section.picked).coerceAtLeast(0)),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(section.values) { value ->
                    PickButton(value, value == section.picked, Modifier) { onPick(section.copy(picked = value)) }
                }
            }
            if (typing) {
                OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth(), label = { Text("New value") }, singleLine = true)
                Button({
                    val value = typed.trim()
                    onPick(section.copy(values = (section.values + value).distinct(), picked = value))
                }, enabled = typed.isNotBlank()) { Text("Add") }
            } else TextButton({ typing = true }) { Text("Add value") }
        }
    }
}

@Composable
private fun TopBar(state: ScreenState, actions: ScreenActions) {
    val settings = state.settings
    val turned = Modifier.rotate(state.camera.rotation)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ProjectMenu(state.sites, { actions.change(state.sites.select(it)) }, actions.editProject, actions.newProject, Modifier.weight(1f))
        if (state.camera.hasFlash) Box {
            var open by remember { mutableStateOf(false) }
            BarButton("Flash: ${settings.flash.label.lowercase()}", { open = true }) { Icon(painterResource(settings.flash.icon), null, turned) }
            DropdownMenu(open, { open = false }) {
                Flash.entries.forEach { flash ->
                    DropdownMenuItem(
                        { Text(flash.label) }, { open = false; actions.settings(settings.copy(flash = flash)) },
                        leadingIcon = { Icon(painterResource(flash.icon), null) },
                    )
                }
            }
        }
        BarButton(
            if (state.timer == 0) "Timer: off" else "Timer: ${state.timer} s",
            { actions.timer(when (state.timer) { 0 -> 3; 3 -> 10; else -> 0 }) },
        ) {
            if (state.timer == 0) Icon(painterResource(R.drawable.ic_timer), null, turned)
            else Text("${state.timer}s", turned, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        }
        Box {
            var open by remember { mutableStateOf(false) }
            BarButton("Camera options", { open = true }) { Icon(painterResource(R.drawable.ic_more), null, turned) }
            DropdownMenu(open, { open = false }) {
                @Composable
                fun option(label: String, on: Boolean, new: CameraSettings) = DropdownMenuItem(
                    { Text(label) }, { actions.settings(new) }, trailingIcon = { Checkbox(on, null) },
                )
                option("Grid", settings.grid, settings.copy(grid = !settings.grid))
                if (state.camera.hasLevel) option("Level line", settings.level, settings.copy(level = !settings.level))
                option("Tall photo, 16:9", settings.tall, settings.copy(tall = !settings.tall))
                option("Smaller photo for email", settings.small, settings.copy(small = !settings.small))
                HorizontalDivider()
                DropdownMenuItem({ Text("Stamp text and date") }, { open = false; actions.stampSettings() })
                DropdownMenuItem({ Text("All photos") }, { open = false; actions.allPhotos() })
            }
        }
    }
}

@Composable
private fun BarButton(description: String, onClick: () -> Unit, content: @Composable () -> Unit) =
    IconButton(onClick, Modifier.size(56.dp).semantics { contentDescription = description }, content = content)

/** The sections and the note in one line. A tap anywhere on it opens them again. */
@Composable
private fun Folded(project: Project, modifier: Modifier, onOpen: () -> Unit) = Row(
    modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant).clickable(role = Role.Button, onClick = onOpen).padding(start = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val parts = project.sections.mapNotNull { it.stampText } + listOf(project.note.trim()).filter { it.isNotEmpty() }
    Text(
        parts.joinToString(" · ").ifEmpty { "All sections empty" }, Modifier.weight(1f),
        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    Box(Modifier.size(56.dp), Alignment.Center) { Icon(painterResource(R.drawable.ic_up), "Show sections", Modifier.size(32.dp)) }
}

@Composable
private fun BottomBar(state: ScreenState, actions: ScreenActions, onShutter: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            val photo = state.lastPhoto
            if (photo != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    photo.thumbnail.asImageBitmap(),
                    contentDescription = "Open last photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).clickable { actions.openPhoto(photo) },
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (photo.fresh) Text("Saved", style = MaterialTheme.typography.labelMedium)
                    TextButton({ actions.sharePhoto(photo) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Share") }
                }
            }
        }
        Shutter(enabled = !state.busy, busy = state.busy, counting = state.countdown != null, onClick = onShutter)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (state.camera.hasBothCameras) FilledTonalIconButton({
                val s = state.settings
                actions.settings(s.copy(front = !s.front, flash = if (s.flash == Flash.TORCH) Flash.AUTO else s.flash))
            }, Modifier.size(56.dp)) {
                Icon(painterResource(R.drawable.ic_switch), "Switch camera", Modifier.rotate(state.camera.rotation))
            }
        }
    }
