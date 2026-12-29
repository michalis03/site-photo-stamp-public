package app.sitephotostamp

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The self-timer. [left] is the seconds to go, or null when it is not running. */
class Countdown {
    private val handler = Handler(Looper.getMainLooper())
    var left by mutableStateOf<Int?>(null)
        private set

    fun start(seconds: Int, onDone: () -> Unit) {
        cancel()
        left = seconds
        fun tick() {
            val now = (left ?: return) - 1
            left = now.takeIf { it > 0 }
            if (now > 0) handler.postDelayed(::tick, 1000) else onDone()
        }
        handler.postDelayed(::tick, 1000)
    }

    fun cancel() {
        handler.removeCallbacksAndMessages(null)
        left = null
    }
}
