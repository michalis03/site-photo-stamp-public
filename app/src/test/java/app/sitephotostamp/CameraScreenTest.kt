package app.sitephotostamp

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
class CameraScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val tower = Project(
        name = "Tower",
        sections = listOf(
            Section(name = "Level", values = (36..40).map { "L$it" }),
            Section(name = "Core", values = listOf("A", "B"), showName = true),
            Section(name = "Zone"),
        ),
    )
    private var sites by mutableStateOf(Sites(listOf(tower, Project(name = "Hotel", sections = listOf(Section(name = "Room")))), tower.id))
    private var busy by mutableStateOf(false)
    private var last by mutableStateOf<SavedPhoto?>(null)
    private var problem by mutableStateOf<Problem?>(null)
    private var shots = 0
    private var edits = 0
    private var settings by mutableStateOf(CameraSettings())
    private var status by mutableStateOf(CameraStatus(minZoom = 0.6f, maxZoom = 8f, brightnessRange = -12..12, brightnessStep = 1 / 6f))
    private var timer by mutableStateOf(0)
    private var countdown by mutableStateOf<Int?>(null)

    private fun show() = compose.setContent {
        SiteTheme {
            Surface {
                CameraScreen(
                    ScreenState(sites, busy, last, problem, settings, status, timer, countdown, java.time.LocalDateTime.of(2026, 12, 29, 14, 35)),
                    ScreenActions(
                        change = { sites = it }, shutter = { shots++ }, dismissProblem = { problem = null }, editProject = { edits++ },
                        settings = { settings = it }, zoom = { status = status.copy(zoom = it) }, timer = { timer = it },
                    ),
                    tilt = { tiltOf(0.5f, 9.8f, 0f) },
                ) { Canvas(Modifier.fillMaxSize()) { drawIntoCanvas { drawSampleScene(it.nativeCanvas, size.width, size.height) } } }
            }
        }
    }

    private fun click(text: String) = compose.onNodeWithText(text).performClick()
    private fun picked() = sites.current.sections.map { it.picked }

    @Test fun shutterWorksWithEmptySections() {
        show()
        compose.savePicture("camera-empty")
        val shutter = compose.onNodeWithContentDescription("Take photo")
        shutter.assertIsEnabled().performClick()
        assertEquals(1, shots)
        busy = true
        shutter.assertIsNotEnabled()
    }

    @Test fun pickThenLeaveEmpty() {
        show()
        click("Level"); click("L38")
        click("Core"); click("B")
        assertEquals(listOf("L38", "B", null), picked())
        click("Core"); click("Leave empty")
        assertEquals(listOf("L38", null, null), picked())
    }

    @Test fun missingValueCanBeTyped() {
        var section by mutableStateOf(Section(name = "Zone", values = listOf("South")))
        compose.setContent { SiteTheme { Surface { PickerContent(section) { section = it } } } }
        click("Add value")
        compose.onNodeWithText("Add").assertIsNotEnabled()
        compose.onNode(hasSetTextAction() and hasText("New value")).performTextInput(" North ")
        click("Add")
        assertEquals("North", section.picked)
        assertEquals(listOf("South", "North"), section.values)
        compose.savePicture("picker")
    }

    @Test fun switchingProjects() {
        show()
        click("Tower ▾"); click("Hotel")
        assertEquals("Hotel", sites.current.name)
        compose.onNodeWithText("Room").assertExists()
        click("Hotel ▾"); click("Edit this project")
        assertEquals(1, edits)
    }

    @Test fun savedAppearsOnlyWithAPhoto() {
        sites = sites.with(tower.copy(note = "Αγωγός απορριμμάτων", sections = tower.sections.map { it.copy(picked = it.values.lastOrNull()) }))
        show()
        compose.onNodeWithText("Saved").assertDoesNotExist()
        last = SavedPhoto(Uri.EMPTY, Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888).apply { eraseColor(-0x777778) })
        compose.onNodeWithText("Saved").assertExists()
        compose.savePicture("camera-ready")
    }

    @Test fun fiveSectionsFit() {
        sites = sites.with(tower.copy(sections = List(5) { Section(name = "Section $it", values = listOf("V$it"), picked = "V$it") }))
        show()
        compose.savePicture("camera-five")
        compose.onNodeWithText("V4").assertExists()
    }

    @Test fun failedSaveOffersRetry() {
        problem = Problem("The photo was NOT saved.", canRetry = true)
        show()
        compose.onNodeWithText("Try again").assertExists()
        compose.onNodeWithText("Discard photo").performClick()
        compose.onNodeWithText("Try again").assertDoesNotExist()
        assertNull(problem)
    }

    private fun button(description: String) = compose.onNodeWithContentDescription(description)

    @Test fun minimizeFoldsSectionsAndNote() {
        sites = sites.with(tower.copy(note = "chute", sections = tower.sections.map { it.copy(picked = it.values.lastOrNull()) }))
        show()
        button("Minimize sections").performClick()
        compose.onNodeWithText("Note (optional)").assertDoesNotExist()
        compose.onNodeWithText("Level").assertDoesNotExist()
        compose.onNodeWithText("L40 · Core B · chute").assertExists()
        button("Take photo").assertIsEnabled()
        compose.savePicture("camera-minimized")
        settings = settings.copy(tall = true)
        compose.savePicture("camera-minimized-tall")
        button("Show sections").performClick()
        compose.onNodeWithText("Level").assertExists()
    }

    @Test fun zoomButtonsShowTheCurrentZoom() {
        show()
        compose.onNodeWithText("2x").performClick()
        assertEquals(2f, status.zoom)
        status = status.copy(zoom = 3.4f)
        compose.onNodeWithText("3.4x").assertExists()
        compose.onNodeWithText("2x").assertDoesNotExist()
    }

    @Test fun flashTimerGridAndLevel() {
        show()
        button("Flash: auto").performClick(); click("Torch")
        assertEquals(Flash.TORCH, settings.flash)
        button("Timer: off").performClick(); assertEquals(3, timer)
        button("Timer: 3 s").performClick(); assertEquals(10, timer)
        button("Timer: 10 s").performClick(); assertEquals(0, timer)
        button("Camera options").performClick()
        click("Grid"); click("Level line")
        assertEquals(true to true, settings.grid to settings.level)
        button("Switch camera").performClick()
        assertEquals(true, settings.front)
        assertEquals("the torch is on the back", Flash.AUTO, settings.flash)
    }

    @Test fun missingPartsAreHidden() {
        status = CameraStatus(hasFlash = false, hasBothCameras = false, hasLevel = false)
        show()
        button("Flash: auto").assertDoesNotExist()
        button("Switch camera").assertDoesNotExist()
        compose.onNodeWithText("1x").assertDoesNotExist()
        button("Camera options").performClick()
        compose.onNodeWithText("Level line").assertDoesNotExist()
        compose.onNodeWithText("Grid").assertExists()
    }

    @Test fun lockedFocusAndCountdownAreShown() {
        settings = settings.copy(grid = true, level = true)
        sites = sites.with(tower.copy(sections = tower.sections.map { it.copy(picked = it.values.lastOrNull()) }))
        status = status.copy(focus = FocusMark(0.4f, 0.4f, FocusState.LOCKED), brightness = 6)
        show()
        compose.onNodeWithText("Locked").assertExists()
        compose.onNodeWithText("+1.0").assertExists()
        compose.savePicture("camera-tools")
        countdown = 3
        compose.onNodeWithText("3").assertExists()
        button("Cancel timer").performClick()
        assertEquals(1, shots)
        status = status.copy(rotation = 90f); countdown = null
        compose.savePicture("camera-sideways")
    }

    @Test fun shutterStaysReachableWithLargeText() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        sites = sites.with(tower.copy(sections = List(5) { Section(name = "Section $it", values = listOf("V$it"), picked = "V$it") }))
        last = SavedPhoto(Uri.EMPTY, Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888))
        show()
        compose.savePicture("camera-large-text")
        button("Take photo").performClick()
        assertEquals(1, shots)
    }

    @Test fun olderPhotoIsNotCalledSaved() {
        last = SavedPhoto(Uri.EMPTY, Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888), fresh = false)
        show()
        compose.onNodeWithText("Saved").assertDoesNotExist()
        button("Open last photo").assertExists()
    }
}
