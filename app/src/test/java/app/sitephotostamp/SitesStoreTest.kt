package app.sitephotostamp

import android.content.Context
import androidx.core.content.edit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SitesStoreTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("t", Context.MODE_PRIVATE)
    private val store = SitesStore(prefs)

    @Test fun newUserNeedsSetup() = assertNull(store.load())

    @Test fun rememberedAfterRestart() {
        val p = Project(
            name = "Πύργος", note = "Αγωγός", nameInStamp = true,
            sections = listOf(
                Section(name = "Level", values = listOf("B1", "L38"), picked = "L38"),
                Section(name = "Ζώνη", values = emptyList(), showName = true),
            ),
        )
        val sites = Sites(listOf(Project(name = "Other", sections = listOf(Section(name = "X"))), p), p.id)
        store.save(sites)
        assertEquals(sites, SitesStore(prefs).load())
        store.save(null)
        assertNull(store.load())
    }

    @Test fun version1ListsArePickedUp() {
        prefs.edit {
            putString("levels", "L37\nL38"); putString("cores", "A\nCore B")
            putString("level", "L38"); putString("core", "A"); putString("note", "chute")
        }
        val p = store.load()!!.current
        assertEquals("My site", p.name)
        assertEquals("chute", p.note)
        assertEquals(listOf("Level", "Core"), p.sections.map { it.name })
        assertEquals(listOf("L37", "L38"), p.sections[0].values)
        assertEquals(listOf("L38", "Core A"), p.sections.map { it.stampText })
        assertEquals("the same project every time", p, store.load()!!.current)
    }

    @Test fun version1WithOnlyAPickIsStillMoved() {
        prefs.edit { putString("level", "L05") }
        val p = store.load()!!.current
        assertEquals(51, p.sections[0].values.size)
        assertEquals("L05", p.sections[0].picked)
    }

    @Test fun deletingTheLastProjectDoesNotBringVersion1Back() {
        prefs.edit { putString("levels", "L1") }
        store.save(store.load())
        store.save(null)
        assertNull(store.load())
    }

    @Test fun unreadableDataIsKeptAside() {
        prefs.edit { putString("sites", "{oops") }
        assertNull(store.load())
        assertEquals("{oops", prefs.getString("sites_broken", null))
    }
}
