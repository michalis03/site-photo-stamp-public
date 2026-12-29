package app.sitephotostamp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime

private val SAMPLE = Project(name = "Sample", sections = listOf(Section(name = "Level", picked = "L38"), Section(name = "Core", picked = "A", showName = true)))

/** Changes apply at once. The example uses [project], or a made-up one if nothing is picked in it. */
@Composable
fun StampSettingsScreen(style: StampStyle, project: Project?, onChange: (StampStyle) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val now = remember { LocalDateTime.now() }
    val example = project?.takeIf { p -> p.sections.any { it.picked != null } } ?: SAMPLE
    Column(Modifier.fillMaxSize()) {
        ScreenBar("Stamp text and date", onBack) {}
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(4.dp)) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(4f / 3).background(Color(0xFF6C7A86))) {
                drawIntoCanvas {
                    drawStamp(it.nativeCanvas, size.width.toInt(), size.height.toInt(), stampHeadline(example, now, style), example.note, style.text.scale)
                }
            }
            Heading("Text size")
            TextSize.entries.forEach { Option(it.label, style.text == it) { onChange(style.copy(text = it)) } }
            Heading("Date")
            DateStyle.entries.forEach { Option(style.copy(date = it).day.format(now), style.date == it) { onChange(style.copy(date = it)) } }
            SwitchRow("24-hour clock", style.hours24) { onChange(style.copy(hours24 = it)) }
            Text("File names always start the date with the year, so they sort by day.", Modifier.padding(bottom = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Heading(text: String) = Text(text, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)

@Composable
private fun Option(label: String, on: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(on, role = Role.RadioButton, onClick = onClick),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    RadioButton(on, null)
    Text(label, style = MaterialTheme.typography.bodyLarge)
}
