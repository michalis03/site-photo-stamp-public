package app.sitephotostamp

import android.content.Context
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CameraLogicTest {
    @Test fun zoomButtonsFollowThePhone() {
        assertEquals(listOf(0.6f, 1f, 2f, 5f), zoomSteps(0.6f, 10f))
        assertEquals(listOf(1f, 2f), zoomSteps(1f, 4f))
        assertEquals(listOf(1f), zoomSteps(1f, 1f))
        assertEquals("0.6x", zoomLabel(0.6f))
        assertEquals("1x", zoomLabel(1.004f))
        assertEquals("2.3x", zoomLabel(2.31f))
        assertEquals("10x", zoomLabel(10f))
    }

    @Test fun levelInEveryPosition() {
        val upright = tiltOf(0f, 9.8f, 0f)
        assertTrue(upright.level); assertFalse(upright.flat); assertEquals(0f, upright.roll, 0.01f)
        val sideways = tiltOf(9.8f, 0f, 0f)
        assertTrue(sideways.level); assertEquals(90f, sideways.roll, 0.01f)
        assertTrue(tiltOf(-9.8f, 0f, 0f).level)
        assertTrue(tiltOf(0f, -9.8f, 0f).level)
        val crooked = tiltOf(0.34f, 9.79f, 0f)
        assertFalse(crooked.level); assertEquals(2f, crooked.roll, 0.05f)
        assertTrue(tiltOf(0.1f, 9.8f, 3f).level)
    }

    @Test fun bubbleWhenPointingDownOrUp() {
        for (z in listOf(9.8f, -9.8f)) {
            val t = tiltOf(0f, 0f, z)
            assertTrue(t.flat); assertTrue(t.level)
        }
        val raisedRight = tiltOf(0.5f, 0f, 9.79f)
        assertTrue(raisedRight.flat); assertFalse(raisedRight.level); assertTrue(raisedRight.x > 0)
    }

    @Test fun settingsAreRemembered() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("t", Context.MODE_PRIVATE)
        val store = CameraSettingsStore(prefs)
        assertEquals(CameraSettings(), store.load())
        val all = CameraSettings(Flash.OFF, front = true, grid = true, level = true, tall = true, small = true, minimized = true)
        store.save(all)
        assertEquals(all, store.load())
        store.save(all.copy(flash = Flash.TORCH))
        assertEquals("the torch does not come back by itself", Flash.AUTO, store.load().flash)
    }

    @Test fun countdownRunsOnceAndCanBeCancelled() {
        var fired = 0
        val c = Countdown()
        fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
        c.start(3) { fired++ }
        assertEquals(3, c.left)
        pass(1100); assertEquals(2, c.left)
        pass(1000); assertEquals(1, c.left); assertEquals(0, fired)
        pass(1000); assertNull(c.left); assertEquals(1, fired)
        c.start(3) { fired++ }
        pass(1500); c.cancel(); assertNull(c.left)
        pass(5000); assertEquals(1, fired)
    }
}
