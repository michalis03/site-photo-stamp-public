package app.sitephotostamp

import java.util.UUID
import kotlin.math.abs

const val MAX_SECTIONS = 5
const val MAX_RANGE = 500

private fun newId() = UUID.randomUUID().toString()

/** One thing written on the photo, such as the level. [picked] is null when it is left empty. */
data class Section(
    val id: String = newId(),
    val name: String = "",
    val values: List<String> = emptyList(),
    val showName: Boolean = false,
    val picked: String? = null,
) {
    /** "A" becomes "Core A" if the name is shown; a value already called "Core A" stays as it is. */
    val stampText: String?
        get() {
            val value = picked ?: return null
            val hasName = value.startsWith(name, ignoreCase = true) && value.getOrNull(name.length)?.isLetter() != true
            return if (!showName || name.isEmpty() || hasName) value else "$name $value"
        }
}

data class Project(
    val id: String = newId(),
    val name: String = "",
    val sections: List<Section> = emptyList(),
    val note: String = "",
    val nameInStamp: Boolean = false,
) {
    /** Trims the names, and empties a section whose picked value is no longer in its list. */
    fun tidied() = copy(
        name = name.trim(),
        sections = sections.map { s -> s.copy(name = s.name.trim(), picked = s.picked?.takeIf { it in s.values }) },
    )

    /** What must be corrected before this can be saved, or null. */
    fun mistake(): String? {
        val names = sections.map { it.name.trim().lowercase() }
        return when {
            name.isBlank() -> "Give the project a name."
            names.any { it.isEmpty() } -> "Give every section a name."
            names.distinct().size < names.size -> "Two sections have the same name."
            else -> null
        }
    }

    fun with(section: Section) = copy(sections = sections.map { if (it.id == section.id) section else it })
}

/** All projects, never empty, and the one in use. */
data class Sites(val projects: List<Project>, val currentId: String) {
    val current: Project get() = projects.firstOrNull { it.id == currentId } ?: projects.first()

    /** Replaces the project with the same id, or adds it. */
    fun with(project: Project) =
        if (projects.any { it.id == project.id }) copy(projects = projects.map { if (it.id == project.id) project else it })
        else copy(projects = projects + project)

    fun select(id: String) = copy(currentId = id)

    /** Null when no project is left. */
    fun without(id: String): Sites? {
        val rest = projects.filter { it.id != id }.ifEmpty { return null }
        return Sites(rest, if (currentId == id) rest.first().id else currentId)
    }
}

/** One value per line, without blanks and repeats. */
fun entries(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()

/** ("L", 0, 50, 2) gives L00 to L50. Counts down if [to] is lower. At most [MAX_RANGE] values. */
fun rangeValues(prefix: String, from: Int, to: Int, digits: Int): List<String> {
    val numbers = if (from <= to) (from..to).asSequence() else (from downTo to).asSequence()
    return numbers.take(MAX_RANGE).map { n ->
        prefix + (if (n < 0) "-" else "") + abs(n.toLong()).toString().padStart(digits, '0')
    }.toList()
}
