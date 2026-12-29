package app.sitephotostamp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SitesTest {
    private fun section(name: String, vararg values: String, picked: String? = null) =
        Section(name = name, values = values.toList(), picked = picked)

    @Test fun nameIsShownOnlyWhenAskedAndNeverDoubled() {
        val core = Section(name = "Core", values = listOf("A"), showName = true, picked = "A")
        assertEquals("Core A", core.stampText)
        assertEquals("A", core.copy(showName = false).stampText)
        assertEquals("core A", core.copy(picked = "core A").stampText)
        assertEquals("Corehouse", "Corehouse", core.copy(name = "", picked = "Corehouse").stampText)
        assertEquals("Core Corehouse", core.copy(picked = "Corehouse").stampText)
        assertNull(core.copy(picked = null).stampText)
    }

    @Test fun ranges() {
        assertEquals(listOf("L08", "L09", "L10"), rangeValues("L", 8, 10, 2))
        assertEquals(listOf("3", "2", "1"), rangeValues("", 3, 1, 1))
        assertEquals(listOf("L-02", "L-01", "L00"), rangeValues("L", -2, 0, 2))
        assertEquals(MAX_RANGE, rangeValues("", 0, Int.MAX_VALUE, 1).size)
    }

    @Test fun entriesAreTrimmedAndUnique() =
        assertEquals(listOf("L2", "L3"), entries(" L2 \n\nL3\r\nL2\n"))

    @Test fun removedValueIsNoLongerPicked() {
        val p = Project(name = " Site ", sections = listOf(section(" Level ", "L1", picked = "L2"), section("Core", "A", picked = "A"))).tidied()
        assertEquals("Site", p.name)
        assertEquals("Level", p.sections[0].name)
        assertNull(p.sections[0].picked)
        assertEquals("A", p.sections[1].picked)
    }

    @Test fun mistakes() {
        val good = Project(name = "Site", sections = listOf(section("Level"), section("Core")))
        assertNull(good.mistake())
        assertNotNull(good.copy(name = " ").mistake())
        assertNotNull(good.copy(sections = listOf(section(""))).mistake())
        assertNotNull(good.copy(sections = listOf(section("Zone"), section("zone "))).mistake())
    }

    @Test fun switchingAndDeletingProjects() {
        val a = Project(name = "A", sections = listOf(section("Level")))
        val b = Project(name = "B", sections = listOf(section("Zone")))
        val both = Sites(listOf(a), a.id).with(b).select(b.id)
        assertEquals(b, both.current)
        assertEquals("note", both.with(b.copy(note = "note")).current.note)
        assertEquals(2, both.with(b.copy(note = "note")).projects.size)
        assertEquals(a, both.without(b.id)!!.current)
        assertEquals(b, both.without(a.id)!!.current)
        assertNull(both.without(a.id)!!.without(b.id))
    }
}
