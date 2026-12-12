package uz.qarzdaftar.voice.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Green = Color(0xFF0F7A4D)
val GreenDark = Color(0xFF0B5C3A)
val DebtRed = Color(0xFFC62828)
val PaidGreen = Color(0xFF2E7D32)

private val Light = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE8DA),
    onPrimaryContainer = Color(0xFF002113),
    secondary = Color(0xFF4E6355),
    background = Color(0xFFF4F6F5),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE6ECE8),
    error = DebtRed,
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7FD6A6),
    onPrimary = Color(0xFF003920),
    primaryContainer = GreenDark,
    onPrimaryContainer = Color(0xFFCFE8DA),
    background = Color(0xFF111413),
    surface = Color(0xFF191C1B),
    error = Color(0xFFFF8A80),
)

@Composable
fun QarzTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
