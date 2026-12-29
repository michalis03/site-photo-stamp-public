package app.sitephotostamp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class StampTextTest {
    private val time = LocalDateTime.of(2026, 12, 29, 14, 35)

    private fun site(level: String?, core: String?, zone: String?) = Project(
        name = "Harbour",
        sections = listOf(
            Section(name = "Level", picked = level),
            Section(name = "Core", showName = true, picked = core),
            Section(name = "Zone", showName = true, picked = zone),
        ),
    )

    @Test fun allSections() {
        val p = site("L38", "A", "2")
        assertEquals("L38 · Core A · Zone 2   29/12/2026 14:35", stampHeadline(p, time))
        assertEquals("L38_CoreA_Zone2_2026-12-29_1435", photoBaseName(p, time))
    }

    @Test fun emptySectionsLeaveNoTrace() {
        assertEquals("L38 · Zone 2   29/12/2026 14:35", stampHeadline(site("L38", null, "2"), time))
        assertEquals("L38_Zone2_2026-12-29_1435", photoBaseName(site("L38", null, "2"), time))
        assertEquals("Zone 2   29/12/2026 14:35", stampHeadline(site(null, null, "2"), time))
        assertEquals("29/12/2026 14:35", stampHeadline(site(null, null, null), time))
        assertEquals("2026-12-29_1435", photoBaseName(site(null, null, null), time))
    }

    @Test fun projectNameOnlyInTheStampWhenAsked() {
        val p = site("L38", null, null).copy(nameInStamp = true)
        assertEquals("Harbour · L38   29/12/2026 14:35", stampHeadline(p, time))
        assertEquals("L38_2026-12-29_1435", photoBaseName(p, time))
    }

    @Test fun baseNameReplacesForbiddenCharacters() =
        assertEquals("B1-B2_2026-12-29_1435", photoBaseName(site("B1/B2", null, null), time))

    @Test fun baseNameKeepsGreek() =
        assertEquals("Υπόγειο_CoreΒ_2026-12-29_1435", photoBaseName(site("Υπόγειο", "Β", null), time))

    @Test fun longNamesKeepTheDateAndFitAndroidsLimit() {
        val name = photoBaseName(site("Υπόγειο".repeat(40), "😀".repeat(90), "2"), time)
        assertTrue(name.endsWith("_2026-12-29_1435"))
        assertTrue("${name.toByteArray().size} bytes", name.toByteArray().size <= 230)
        assertEquals("no half characters", name, String(name.toByteArray()))
    }

    @Test fun repeatsGetNumbers() {
        val taken = mutableSetOf<String>()
        val names = List(3) { uniqueName("x") { n -> n in taken }.also { taken += it } }
        assertEquals(listOf("x.jpg", "x_2.jpg", "x_3.jpg"), names)
    }
}
