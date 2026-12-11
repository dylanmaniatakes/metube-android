package cc.tngg.metube

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Red = Color(0xFFE5484D)

private val Scheme = darkColorScheme(
    primary = Red,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF5C1B1E),
    onPrimaryContainer = Color(0xFFFFDAD8),
    secondary = Color(0xFF9AA4AE),
    onSecondary = Color(0xFF12161A),
    background = Color(0xFF0F1113),
    onBackground = Color(0xFFE8EAED),
    surface = Color(0xFF0F1113),
    onSurface = Color(0xFFE8EAED),
    surfaceVariant = Color(0xFF1C2126),
    onSurfaceVariant = Color(0xFFAEB6BE),
    surfaceContainer = Color(0xFF161A1E),
    surfaceContainerHigh = Color(0xFF1C2126),
    outline = Color(0xFF353C44),
    outlineVariant = Color(0xFF272D34),
    error = Color(0xFFFF8A80),
)

@Composable
fun MeTubeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Scheme,
        typography = Typography(),
        content = content,
    )
}
