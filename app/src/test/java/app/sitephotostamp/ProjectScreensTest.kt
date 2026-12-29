package app.sitephotostamp

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h851dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProjectScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var result: Project? = null
    private var deleted = false

    @Composable
    private fun Themed(content: @Composable () -> Unit) = SiteTheme { Surface { content() } }

    private fun click(text: String) = compose.onNodeWithText(text).performClick()
    private fun type(label: String, text: String) =
        compose.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(text)

    @Test fun setupWithThreeSectionsAndARange() {
        val restore = StateRestorationTester(compose)
        restore.setContent { Themed { SetupScreen({ result = it }, null) } }
        compose.savePicture("setup-1-name")
        type("Project name", "Tower")
        click("Level + Core + Zone")
        click("Next")
        compose.savePicture("setup-2-sections")
        compose.onNodeWithContentDescription("Move Zone up").performScrollTo().performClick()
        restore.emulateSavedInstanceStateRestore()
        click("Next")
        compose.onAllNodesWithText("Add values").onFirst().performClick()
        type("Prefix", "L"); type("From", "0"); type("To", "50"); type("Digits", "2")
        click("Add range")
        compose.savePicture("setup-3-values")
        click("Done")
        click("Next")
        compose.savePicture("setup-4-ready")
        assertNull(result)
        click("Start")
        val p = result!!
        assertEquals("Tower", p.name)
        assertEquals(listOf("Level", "Zone", "Core"), p.sections.map { it.name })
        assertEquals("L00" to "L50", p.sections[0].values.first() to p.sections[0].values.last())
        assertEquals(listOf(null, null, null), p.sections.map { it.picked })
    }

    @Test fun blankStartNeedsASectionNameAndStopsAtFive() {
        compose.setContent { Themed { SetupScreen({ result = it }, null) } }
        click("Blank")
        click("Next")
        compose.onNodeWithText("Next").assertIsNotEnabled()
        type("Section name", "Room")
        compose.onNodeWithText("Next").assertIsEnabled()
        repeat(4) { compose.onNodeWithText("Add section").performScrollTo().performClick() }
        compose.onNodeWithText("Add section").assertIsNotEnabled()
    }

    @Test fun editingAnExistingProject() {
        val p = Project(name = "Tower", sections = listOf(Section(name = "Level", values = listOf("L1", "L2"), picked = "L2")))
        compose.setContent { Themed { EditProjectScreen(p, { result = it }, { deleted = true }, {}) } }
        compose.savePicture("edit-project")
        click("Edit values (2)")
        type("One per line", "L1\nL3")
        click("Done")
        click("Save")
        assertEquals(listOf("L1", "L3"), result!!.sections[0].values)
        assertNull(result!!.sections[0].picked)
        compose.onNodeWithText("Delete project").performScrollTo().performClick()
        assertEquals(false, deleted)
        click("Delete")
        assertEquals(true, deleted)
    }
}
