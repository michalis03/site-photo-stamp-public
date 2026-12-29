package app.sitephotostamp

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val LEVEL_WITHIN = 1f
private const val FLAT_BELOW = 20f

/**
 * How the phone is held. [roll] is in degrees: 0 upright, 90 turned to the left.
 * When the camera points down or up, [flat] is true and [x] and [y] tell which side is higher, in degrees.
 */
data class Tilt(val roll: Float, val flat: Boolean, val x: Float, val y: Float, val level: Boolean) {
    /** The nearest straight position: 0, 90, 180 or -90. */
    val straight: Float get() = (roll / 90).roundToInt() * 90f
}

/** From the direction of gravity as Android reports it: x to the right of the phone, y to its top, z out of the screen. */
fun tiltOf(gx: Float, gy: Float, gz: Float): Tilt {
    val g = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(0.01f)
    fun degrees(part: Float) = Math.toDegrees(asin((part / g).coerceIn(-1f, 1f)).toDouble()).toFloat()
    val roll = Math.toDegrees(atan2(gx, gy).toDouble()).toFloat()
    val fromFlat = degrees(hypot(gx, gy))
    val flat = fromFlat < FLAT_BELOW
    val off = if (flat) fromFlat else abs(roll - (roll / 90).roundToInt() * 90f)
    return Tilt(roll, flat, degrees(gx), degrees(gy), off <= LEVEL_WITHIN)
}

class TiltSensor(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? =
        manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var smooth: FloatArray? = null

    val available: Boolean get() = sensor != null
    var tilt by mutableStateOf<Tilt?>(null)
        private set

    fun start() {
        stop()
        if (sensor != null) manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        manager.unregisterListener(this)
        smooth = null
        tilt = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        val now = event.values
        val s = smooth ?: now.copyOf(3).also { smooth = it }
        for (i in 0..2) s[i] += (now[i] - s[i]) * 0.3f
        tilt = tiltOf(s[0], s[1], s[2])
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
