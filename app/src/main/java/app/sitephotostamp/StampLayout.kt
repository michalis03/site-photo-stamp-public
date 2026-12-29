package app.sitephotostamp

import kotlin.math.ceil
import kotlin.math.min

data class StampLayout(
    val textSize: Float,
    val lines: List<String>,
    val stripHeight: Int,
    val padding: Float,
    val lineHeight: Float,
)

/**
 * Fits the text into a strip across the photo. Long text wraps, and the text shrinks until
 * the strip covers at most half of the photo. [measure] gives the width of a text at a size.
 */
fun layoutStamp(
    width: Int,
    height: Int,
    headline: String,
    note: String,
    scale: Float = 1f,
    measure: (String, Float) -> Float,
): StampLayout {
    val texts = listOf(headline, note.trim().replace(Regex("\\s+"), " ")).filter { it.isNotEmpty() }
    var size = min(width, height) * 0.032f * scale
    while (true) {
        val padding = size * 0.7f
        val lineHeight = size * 1.35f
        val lines = texts.flatMap { wrap(it, width - 2 * padding) { s -> measure(s, size) } }
        val strip = ceil(lines.size * lineHeight + padding).toInt()
        if (strip <= height / 2 || size < 1f) return StampLayout(size, lines, strip, padding, lineHeight)
        size *= 0.9f
    }
}

private fun wrap(text: String, max: Float, measure: (String) -> Float): List<String> {
    if (measure(text) <= max) return listOf(text)
    val lines = mutableListOf<String>()
    var line = ""
    for (word in text.split(' ').filter { it.isNotEmpty() }) {
        val joined = if (line.isEmpty()) word else "$line $word"
        if (measure(joined) <= max) {
            line = joined
            continue
        }
        if (line.isNotEmpty()) lines += line
        line = ""
        // A word wider than the whole strip is broken between characters.
        var i = 0
        while (i < word.length) {
            val next = word.offsetByCodePoints(i, 1)
            val char = word.substring(i, next)
            if (line.isNotEmpty() && measure(line + char) > max) {
                lines += line
                line = ""
            }
            line += char
            i = next
        }
    }
    if (line.isNotEmpty()) lines += line
    return lines
}
