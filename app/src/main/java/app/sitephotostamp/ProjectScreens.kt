package app.sitephotostamp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.time.LocalDateTime

/** Keeps a half-finished project if Android closes the app in the background. */
private val ProjectSaver = Saver<Project, String>({ it.toJson().toString() }, { projectFrom(JSONObject(it)) })

private fun level() = Section(name = "Level")
private fun core() = Section(name = "Core", showName = true)
private fun zone() = Section(name = "Zone", showName = true)
private val TEMPLATES = listOf<Pair<String, () -> List<Section>>>(
    "Level + Core" to { listOf(level(), core()) },
    "Level + Core + Zone" to { listOf(level(), core(), zone()) },
    "Blank" to { listOf(Section()) },
)

/** First start, and every new project. [onCancel] is null when there is no project to go back to. */
@Composable
fun SetupScreen(onDone: (Project) -> Unit, onCancel: (() -> Unit)?) {
    var draft by rememberSaveable(stateSaver = ProjectSaver) {
        mutableStateOf(Project(name = "My site", sections = TEMPLATES[0].second()))
    }
    var template by rememberSaveable { mutableIntStateOf(0) }
    var step by rememberSaveable { mutableIntStateOf(1) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(step > 1 || onCancel != null) { if (step > 1) step-- else onCancel?.invoke() }
    draft.sections.firstOrNull { it.id == editing }?.let { section ->
        return ValuesScreen(section, { draft = draft.with(section.copy(values = it)); editing = null }, { editing = null })
    }

    val blocked = when (step) {
        1 -> draft.name.isBlank()
        else -> draft.mistake() != null
    }
    Page(
        title = when (step) {
            1 -> "Set up your site"
            2 -> "What goes on the photo?"
            3 -> "Fill in the choices"
            else -> "Ready"
        },
        buttons = {
            Text("$step of 4", Modifier.weight(1f))
            if (step > 1) TextButton({ step-- }) { Text("Back") }
            else if (onCancel != null) TextButton(onCancel) { Text("Cancel") }
            Button({ if (step < 4) step++ else onDone(draft.tidied()) }, enabled = !blocked) { Text(if (step < 4) "Next" else "Start") }
        },
    ) {
        when (step) {
            1 -> {
                NameField(draft) { draft = it }
                Text("Start from", style = MaterialTheme.typography.titleMedium)
                TEMPLATES.forEachIndexed { i, (label, sections) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(template == i, role = Role.RadioButton) {
                            if (template != i) draft = draft.copy(sections = sections())
                            template = i
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(template == i, null)
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Text("You can rename, add and remove these in the next step.")
            }
            2 -> SectionCards(draft, onValues = null) { draft = it }
            3 -> {
                Text("The choices for each section, such as L00 to L50. You can also do this later.")
                draft.sections.forEach { section ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                            Text(section.name, style = MaterialTheme.typography.titleMedium)
                            if (section.values.isNotEmpty()) Text(summary(section.values))
                            ValuesButton(section) { editing = section.id }
                        }
                    }
                }
            }
            else -> {
                Text("Your photos will be stamped like this:")
                StampExample(draft)
                Text("Any section can be left empty. It then stays off the photo and out of the file name.")
                Text("The app needs the camera, so the phone will ask you to allow it. It works without internet, and photos stay on the phone until you share them.")
            }
        }
    }
}

@Composable
fun EditProjectScreen(project: Project, onSave: (Project) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit) {
    var draft by rememberSaveable(stateSaver = ProjectSaver) { mutableStateOf(project) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    BackHandler(onBack = onCancel)
    draft.sections.firstOrNull { it.id == editing }?.let { section ->
        return ValuesScreen(section, { draft = draft.with(section.copy(values = it)); editing = null }, { editing = null })
    }
    Page(
        title = "Edit project",
        buttons = {
            Spacer(Modifier.weight(1f))
            TextButton(onCancel) { Text("Cancel") }
            Button({ onSave(draft.tidied()) }, enabled = draft.mistake() == null) { Text("Save") }
        },
    ) {
        NameField(draft) { draft = it }
        SwitchRow("Project name in the stamp", draft.nameInStamp) { draft = draft.copy(nameInStamp = it) }
        SectionCards(draft, onValues = { editing = it }) { draft = it }
        TextButton({ deleting = true }) { Text("Delete project", color = MaterialTheme.colorScheme.error) }
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete this project?") },
        text = { Text("Its sections and lists are removed. Your photos are not deleted.") },
        confirmButton = { TextButton({ deleting = false; onDelete() }) { Text("Delete") } },
        dismissButton = { TextButton({ deleting = false }) { Text("Keep") } },
    )
}

@Composable
private fun ValuesScreen(section: Section, onDone: (List<String>) -> Unit, onCancel: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(section.values.joinToString("\n")) }
    var prefix by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var digits by rememberSaveable { mutableStateOf("1") }
    val range = run {
        val a = from.trim().toIntOrNull()
        val b = to.trim().toIntOrNull()
        val d = digits.trim().toIntOrNull()?.takeIf { it in 1..6 }
        if (a == null || b == null || d == null) null else rangeValues(prefix.trimStart(), a, b, d)
    }
    BackHandler(onBack = onCancel)
    Page(
        title = section.name.ifBlank { "Values" },
        buttons = {
            Spacer(Modifier.weight(1f))
            TextButton(onCancel) { Text("Cancel") }
            Button({ onDone(entries(text)) }) { Text("Done") }
        },
    ) {
        Text("Fill a range", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(prefix, { prefix = it }, Modifier.weight(1f), label = { Text("Prefix") }, singleLine = true)
            NumberField("From", from, Modifier.weight(1f)) { from = it }
            NumberField("To", to, Modifier.weight(1f)) { to = it }
            NumberField("Digits", digits, Modifier.weight(1f)) { digits = it }
        }
        Text(if (range == null) "Example: L, 0, 50, 2 gives L00 to L50" else "Gives ${summary(range)}")
        FilledTonalButton({ text = (entries(text) + range.orEmpty()).distinct().joinToString("\n") }, enabled = range != null) { Text("Add range") }
        Text("Or type them", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("One per line") }, minLines = 6)
    }
}

@Composable
private fun NumberField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) =
    OutlinedTextField(
        value, onChange, modifier,
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )

private fun summary(values: List<String>) =
    if (values.size <= 3) values.joinToString() else "${values.take(2).joinToString()} … ${values.last()} (${values.size})"

@Composable
private fun NameField(project: Project, onChange: (Project) -> Unit) = OutlinedTextField(
    project.name, { onChange(project.copy(name = it)) }, Modifier.fillMaxWidth(),
    label = { Text("Project name") }, singleLine = true,
)

@Composable
private fun ValuesButton(section: Section, onClick: () -> Unit) = FilledTonalButton(onClick) {
    Text(if (section.values.isEmpty()) "Add values" else "Edit values (${section.values.size})")
}

@Composable
private fun SectionCards(project: Project, onValues: ((String) -> Unit)?, onChange: (Project) -> Unit) {
    val sections = project.sections
    fun move(i: Int, to: Int) = onChange(project.copy(sections = sections.toMutableList().apply { add(to, removeAt(i)) }))

    StampExample(project)
    sections.forEachIndexed { i, section ->
        key(section.id) {
            val called = section.name.ifBlank { "section ${i + 1}" }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        section.name, { onChange(project.with(section.copy(name = it))) }, Modifier.fillMaxWidth(),
                        label = { Text("Section name") }, singleLine = true,
                    )
                    SwitchRow("Show the name in the stamp", section.showName) { onChange(project.with(section.copy(showName = it))) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onValues != null) ValuesButton(section) { onValues(section.id) }
                        Spacer(Modifier.weight(1f))
                        SmallButton("↑", "Move $called up", i > 0) { move(i, i - 1) }
                        SmallButton("↓", "Move $called down", i < sections.lastIndex) { move(i, i + 1) }
                        SmallButton("✕", "Remove $called", sections.size > 1) {
                            onChange(project.copy(sections = sections - section))
                        }
                    }
                }
            }
        }
    }
    FilledTonalButton({ onChange(project.copy(sections = sections + Section())) }, enabled = sections.size < MAX_SECTIONS) { Text("Add section") }
    if (sections.size == MAX_SECTIONS) Text("$MAX_SECTIONS sections is the most that fits.")
    project.mistake()?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun SmallButton(sign: String, description: String, enabled: Boolean, onClick: () -> Unit) =
    TextButton(onClick, Modifier.semantics { contentDescription = description }, enabled = enabled) {
        Text(sign, style = MaterialTheme.typography.titleLarge)
    }

@Composable
fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Switch, onValueChange = onChange),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f))
    Switch(on, null)
}

/** The strip as it will be printed, with the first value, or the name, for sections that are still empty. */
@Composable
private fun StampExample(project: Project) {
    val example = project.copy(sections = project.sections.map { it.copy(picked = it.picked ?: it.values.firstOrNull() ?: if (it.showName) "…" else it.name.ifBlank { "…" }) })
    Text(
        stampHeadline(example, LocalDateTime.now()),
        Modifier.fillMaxWidth().background(Color.Black).padding(12.dp),
        color = Color.White,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun Page(title: String, buttons: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        key(title) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), content = content)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content = buttons)
    }
