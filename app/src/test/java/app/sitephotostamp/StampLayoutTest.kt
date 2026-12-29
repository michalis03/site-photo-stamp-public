package app.sitephotostamp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StampLayoutTest {
    private val measure = { s: String, size: Float -> s.length * size * 0.6f }
    private val headline = "L38 · Core A   28/12/2026 14:35"

    private fun check(width: Int, height: Int, note: String) {
        val l = layoutStamp(width, height, headline, note, measure = measure)
        l.lines.forEach { assertTrue(it, measure(it, l.textSize) <= width - 2 * l.padding) }
        fun String.solid() = filterNot { it.isWhitespace() }
        assertEquals((headline + note).solid(), l.lines.joinToString("").solid())
        assertTrue("strip ${l.stripHeight} of $height", l.stripHeight <= height / 2)
    }

    @Test fun blankNoteGivesOnlyTheHeadline() =
        assertEquals(listOf(headline), layoutStamp(3000, 4000, headline, "  ", measure = measure).lines)

    @Test fun noteGoesOnItsOwnLine() =
        assertEquals(listOf(headline, "Garbage chute"), layoutStamp(3000, 4000, headline, "Garbage chute", measure = measure).lines)

    @Test fun longGreekNoteFits() {
        val note = "Έλεγχος αγωγού απορριμμάτων ".repeat(11).take(300)
        check(3000, 4000, note)
        check(4000, 3000, note)
        check(400, 300, note)
    }

    @Test fun longNoteWithoutSpacesFits() = check(3000, 4000, "Ω".repeat(300))
}
