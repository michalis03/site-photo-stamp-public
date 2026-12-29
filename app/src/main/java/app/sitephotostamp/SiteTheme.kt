package app.sitephotostamp

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Near-black with one safety orange, for sunlight and dusty screens. */
private val Colors = darkColorScheme(
    primary = Color(0xFFFF9A3C),
    onPrimary = Color(0xFF1E1000),
    primaryContainer = Color(0xFF5A3000),
    onPrimaryContainer = Color(0xFFFFDDBF),
    secondary = Color(0xFFD5D9DD),
    onSecondary = Color(0xFF1B1E21),
    secondaryContainer = Color(0xFF363B40),
    onSecondaryContainer = Color(0xFFF4F5F6),
    tertiary = Color(0xFF4CE07A),
    onTertiary = Color(0xFF00210B),
    background = Color(0xFF0F1113),
    onBackground = Color(0xFFF4F5F6),
    surface = Color(0xFF0F1113),
    onSurface = Color(0xFFF4F5F6),
    surfaceVariant = Color(0xFF2A2E32),
    onSurfaceVariant = Color(0xFFD5D9DD),
    surfaceContainerLowest = Color(0xFF0B0D0E),
    surfaceContainerLow = Color(0xFF17191C),
    surfaceContainer = Color(0xFF1D2023),
    surfaceContainerHigh = Color(0xFF24282B),
    surfaceContainerHighest = Color(0xFF2E3236),
    outline = Color(0xFF969CA2),
    outlineVariant = Color(0xFF4B5157),
)

@Composable
fun SiteTheme(content: @Composable () -> Unit) = MaterialTheme(Colors) { Surface(content = content) }
