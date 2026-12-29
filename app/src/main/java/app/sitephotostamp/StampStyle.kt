package app.sitephotostamp

import android.content.SharedPreferences
import androidx.core.content.edit
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class TextSize(val label: String, val scale: Float) { SMALL("Small", 0.8f), MEDIUM("Medium", 1f), LARGE("Large", 1.4f) }

enum class DateStyle(val pattern: String) { DAY_FIRST("dd/MM/yyyy"), YEAR_FIRST("yyyy-MM-dd"), MONTH_FIRST("MM/dd/yyyy") }

/** How the stamp is written. The defaults are those of version 1.0. */
data class StampStyle(
    val text: TextSize = TextSize.MEDIUM,
    val date: DateStyle = DateStyle.DAY_FIRST,
    val hours24: Boolean = true,
) {
    val day: DateTimeFormatter get() = DateTimeFormatter.ofPattern(date.pattern, Locale.ENGLISH)
    val dayAndTime: DateTimeFormatter
        get() = DateTimeFormatter.ofPattern(date.pattern + if (hours24) " HH:mm" else " hh:mm a", Locale.ENGLISH)
}

class StampStyleStore(private val prefs: SharedPreferences) {
    fun load() = StampStyle(
        TextSize.entries.firstOrNull { it.name == prefs.getString("stamp_text", null) } ?: TextSize.MEDIUM,
        DateStyle.entries.firstOrNull { it.name == prefs.getString("stamp_date", null) } ?: DateStyle.DAY_FIRST,
        prefs.getBoolean("stamp_24", true),
    )

    fun save(s: StampStyle) = prefs.edit {
        putString("stamp_text", s.text.name)
        putString("stamp_date", s.date.name)
        putBoolean("stamp_24", s.hours24)
    }
}
