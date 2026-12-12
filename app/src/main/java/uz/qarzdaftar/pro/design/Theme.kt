package uz.qarzdaftar.pro.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.qarzdaftar.pro.data.ThemeMode

val Navy = Color(0xFF0B2545)
val NavyLight = Color(0xFF13315C)
val Sky = Color(0xFF4FC3F7)
val Positive = Color(0xFF2E7D32)
val Negative = Color(0xFFC62828)
val Warning = Color(0xFFEF8F00)

@Immutable
data class FinanceColors(val positive: Color, val negative: Color, val warning: Color, val info: Color)

val LocalFinanceColors = staticCompositionLocalOf { FinanceColors(Positive, Negative, Warning, Sky) }

private val Light = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E3F7),
    onPrimaryContainer = Color(0xFF001B3D),
    secondary = Color(0xFF0277BD),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8F1FD),
    onSecondaryContainer = Color(0xFF002233),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF151C24),
    surface = Color.White,
    onSurface = Color(0xFF151C24),
    surfaceVariant = Color(0xFFE8EDF3),
    onSurfaceVariant = Color(0xFF5A6573),
    surfaceContainer = Color(0xFFF0F3F7),
    surfaceContainerHigh = Color(0xFFE9EDF2),
    outline = Color(0xFFC3CAD3),
    outlineVariant = Color(0xFFE1E6EC),
    error = Negative,
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA9C7FF),
    onPrimary = Color(0xFF002F65),
    primaryContainer = NavyLight,
    onPrimaryContainer = Color(0xFFD6E3F7),
    secondary = Sky,
    onSecondary = Color(0xFF003549),
    secondaryContainer = Color(0xFF004D67),
    onSecondaryContainer = Color(0xFFC2E8FF),
    background = Color(0xFF0E141B),
    onBackground = Color(0xFFE1E6EC),
    surface = Color(0xFF151C24),
    onSurface = Color(0xFFE1E6EC),
    surfaceVariant = Color(0xFF232C37),
    onSurfaceVariant = Color(0xFFA9B4C2),
    surfaceContainer = Color(0xFF1A222C),
    surfaceContainerHigh = Color(0xFF212A35),
    outline = Color(0xFF3D4856),
    outlineVariant = Color(0xFF2B3440),
    error = Color(0xFFFF8A80),
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun QarzProTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val fin = if (dark) FinanceColors(Color(0xFF81C784), Color(0xFFFF8A80), Color(0xFFFFB74D), Sky)
    else FinanceColors(Positive, Negative, Warning, Color(0xFF0277BD))
    androidx.compose.runtime.CompositionLocalProvider(LocalFinanceColors provides fin) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppTypography, shapes = AppShapes, content = content)
    }
}

object AppColors {
    val finance: FinanceColors @Composable get() = LocalFinanceColors.current
}
