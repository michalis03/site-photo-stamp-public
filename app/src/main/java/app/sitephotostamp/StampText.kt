package app.sitephotostamp

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm", Locale.ROOT)
private val NOT_FOR_FILENAMES = Regex("""[\\/:*?"<>|\p{Cntrl}]""")

/** Android allows 255 bytes; this leaves room for the date, a number and .jpg. */
private const val MAX_LABEL_BYTES = 200

/** Sections left empty are skipped, together with their separator. */
fun stampHeadline(project: Project, time: LocalDateTime, style: StampStyle = StampStyle()): String {
    val labels = listOfNotNull(project.name.takeIf { project.nameInStamp }) + project.sections.mapNotNull { it.stampText }
    return listOf(labels.joinToString(" · "), style.dayAndTime.format(time)).filter { it.isNotEmpty() }.joinToString("   ")
}

fun photoBaseName(project: Project, time: LocalDateTime): String {
    val labels = project.sections.mapNotNull { it.stampText }
        .map { it.replace(NOT_FOR_FILENAMES, "-").replace(" ", "") }
        .filter { it.isNotEmpty() }
        .joinToString("_")
        .trimStart('.') // a leading dot would hide the photo
    return listOf(shorten(labels), FILE_TIME.format(time)).filter { it.isNotEmpty() }.joinToString("_")
}

private fun shorten(text: String): String {
    var end = text.length
    while (text.substring(0, end).toByteArray().size > MAX_LABEL_BYTES) end = text.offsetByCodePoints(end, -1)
    return text.substring(0, end)
}

/** Adds _2, _3... until the name is free. */
fun uniqueName(base: String, exists: (String) -> Boolean): String =
    generateSequence(1) { it + 1 }
        .map { if (it == 1) "$base.jpg" else "${base}_$it.jpg" }
        .first { !exists(it) }
