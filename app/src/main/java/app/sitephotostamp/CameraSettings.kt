package app.sitephotostamp

import android.content.SharedPreferences
import androidx.core.content.edit
import java.util.Locale

enum class Flash(val label: String, val icon: Int) {
    AUTO("Auto", R.drawable.ic_flash_auto),
    ON("On", R.drawable.ic_flash_on),
    OFF("Off", R.drawable.ic_flash_off),
    TORCH("Torch", R.drawable.ic_torch),
}

/** Remembered between uses. [tall] is 16:9 instead of 4:3, [small] shrinks photos for email. */
data class CameraSettings(
    val flash: Flash = Flash.AUTO,
    val front: Boolean = false,
    val grid: Boolean = false,
    val level: Boolean = false,
    val tall: Boolean = false,
    val small: Boolean = false,
    val minimized: Boolean = false,
)

const val SMALL_PHOTO_SIDE = 2048

class CameraSettingsStore(private val prefs: SharedPreferences) {
    fun load() = CameraSettings(
        flash = Flash.entries.firstOrNull { it.name == prefs.getString("cam_flash", null) } ?: Flash.AUTO,
        front = prefs.getBoolean("cam_front", false),
        grid = prefs.getBoolean("cam_grid", false),
        level = prefs.getBoolean("cam_level", false),
        tall = prefs.getBoolean("cam_tall", false),
        small = prefs.getBoolean("cam_small", false),
        minimized = prefs.getBoolean("cam_minimized", false),
    )

    fun save(s: CameraSettings) = prefs.edit {
        putString("cam_flash", (if (s.flash == Flash.TORCH) Flash.AUTO else s.flash).name)
        putBoolean("cam_front", s.front)
        putBoolean("cam_grid", s.grid)
        putBoolean("cam_level", s.level)
        putBoolean("cam_tall", s.tall)
        putBoolean("cam_small", s.small)
        putBoolean("cam_minimized", s.minimized)
    }
}

/** The zoom buttons to offer: the wide lens if there is one, then 1x, 2x and 5x as far as the phone goes. */
fun zoomSteps(min: Float, max: Float): List<Float> =
    listOfNotNull(min.takeIf { it < 0.95f }) + listOf(1f, 2f, 5f).filter { it <= max.coerceAtLeast(1f) }

fun zoomLabel(zoom: Float): String = String.format(Locale.ROOT, "%.1f", zoom).removeSuffix(".0") + "x"
