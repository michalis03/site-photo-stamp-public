package app.sitephotostamp

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h851dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var photos by mutableStateOf(List(7) { i ->
        Photo(Uri.parse("content://x/$i"), "L3$i.jpg", LocalDateTime.of(2026, 12, 29 - i / 4, 14, 35), 3_400_000, 3000, 4000)
    })
    private val load: suspend (Photo) -> Bitmap? = { p ->
        Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).apply {
            drawSampleScene(android.graphics.Canvas(this), 600f, 800f)
            drawStamp(android.graphics.Canvas(this), 600, 800, "L${36 + photos.indexOf(p)} · Core A   29/12/2026 14:35", "")
        }
    }
    private var shared = emptyList<Photo>()
    private var deleted = emptyList<Photo>()
    private var opened: Photo? = null
    private var backs = 0

    private fun show(content: @Composable () -> Unit) = compose.setContent { SiteTheme(content) }
    private fun button(name: String) = compose.onNodeWithContentDescription(name)

    @Test fun gridSelectsAndShares() {
        show { PhotoGrid(photos, StampStyle(), load, { opened = it }, { shared = it }, { deleted = it }, { backs++ }) }
        compose.onNodeWithText("29/12/2026").assertExists()
        compose.onNodeWithText("28/12/2026").assertExists()
        button("L31.jpg").performClick()
        assertEquals(photos[1], opened)
        button("L30.jpg").performTouchInput { longClick() }
        button("L32.jpg").performClick()
        compose.onNodeWithText("2 selected").assertExists()
        compose.savePicture("photos-grid")
        button("Share").performClick()
        assertEquals(listOf(photos[0], photos[2]), shared)
        button("Delete").performClick()
        assertTrue(deleted.isEmpty())
        compose.onNodeWithText("Delete").performClick()
        assertEquals(listOf(photos[0], photos[2]), deleted)
    }

    @Test fun viewerSwipesDeletesAndShowsDetails() {
        var drawn: Photo? = null
        show { PhotoViewer(photos, photos[0].uri, load, {}, { shared = it }, { deleted = it; photos = photos - it.toSet() }, { drawn = it }, {}, { backs++ }) }
        compose.onNodeWithText("1 of 7").assertExists()
        button("L30.jpg").performTouchInput { swipeLeft() }
        compose.onNodeWithText("2 of 7").assertExists()
        compose.savePicture("photo-viewer")
        button("Details").performClick()
        compose.onNodeWithText("L31.jpg", substring = true).assertExists()
        compose.onNodeWithText("OK").performClick()
        button("Draw").performClick()
        assertEquals("L31.jpg", drawn?.name)
        button("Delete").performClick()
        compose.onNodeWithText("Delete").performClick()
        assertEquals(listOf("L31.jpg"), deleted.map { it.name })
        compose.onNodeWithText("2 of 6").assertExists()
    }

    @Test fun drawingUndoAndLeaving() {
        var marks by mutableStateOf(emptyList<Mark>())
        var saves = 0
        show { DrawScreen(photos[0], load, marks, { marks = it }, false, { saves++ }, { backs++ }) }
        compose.onNodeWithText("Save copy").assertIsNotEnabled()
        fun drag(a: Offset, b: Offset) = button("Picture to draw on").performTouchInput {
            swipe(Offset(width * a.x, height * a.y), Offset(width * b.x, height * b.y))
        }
        drag(Offset(0.2f, 0.7f), Offset(0.5f, 0.4f))
        assertEquals(Tool.ARROW, marks[0].tool)
        assertEquals(0.5f, marks[0].points.last().x, 0.02f)
        button("Circle").performClick(); button("Yellow").performClick(); button("Thick").performClick()
        drag(Offset(0.45f, 0.2f), Offset(0.8f, 0.45f))
        button("Pen").performClick()
        drag(Offset(0.1f, 0.85f), Offset(0.9f, 0.8f))
        assertEquals(listOf(Tool.ARROW, Tool.CIRCLE, Tool.PEN), marks.map { it.tool })
        compose.savePicture("draw")
        button("Undo").performClick()
        assertEquals(2, marks.size)
        compose.onNodeWithText("Save copy").performClick()
        assertEquals(1, saves)
        button("Back").performClick()
        assertEquals(0, backs)
        compose.onNodeWithText("Discard").performClick()
        assertEquals(1, backs)
    }

    @Test fun stampSettings() {
        var style by mutableStateOf(StampStyle())
        show { StampSettingsScreen(style, null, { style = it }, { backs++ }) }
        compose.onNodeWithText("Large").performClick()
        compose.onNodeWithText(java.time.LocalDate.now().toString()).performClick()
        compose.onNodeWithText("24-hour clock").performClick()
        assertEquals(StampStyle(TextSize.LARGE, DateStyle.YEAR_FIRST, false), style)
        compose.savePicture("stamp-settings")
    }
}
