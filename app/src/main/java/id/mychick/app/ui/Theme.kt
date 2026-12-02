package id.mychick.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Warna aplikasi myChick. */
object MC {
    val Green = Color(0xFF2E7D32)
    val GreenSoft = Color(0xFFE3F1E4)
    val Amber = Color(0xFFB26A00)
    val AmberSoft = Color(0xFFFFF0D6)
    val Red = Color(0xFFC62828)
    val RedSoft = Color(0xFFFDE7E7)
    val Blue = Color(0xFF1565C0)
    val BlueSoft = Color(0xFFE5F0FB)
    val Ink = Color(0xFF1B2A1C)
    val Muted = Color(0xFF5E6B5F)
    val Line = Color(0xFFD9E0D9)
    val Surface = Color(0xFFF6F8F5)
    val Card = Color(0xFFFFFFFF)
}

private val scheme = lightColorScheme(
    primary = MC.Green,
    onPrimary = Color.White,
    secondary = MC.Blue,
    error = MC.Red,
    background = MC.Surface,
    surface = MC.Card,
    onBackground = MC.Ink,
    onSurface = MC.Ink,
    outline = MC.Line
)

@Composable
fun MyChickTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
