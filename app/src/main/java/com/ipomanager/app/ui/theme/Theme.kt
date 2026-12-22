package com.ipomanager.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ipomanager.app.data.prefs.ThemeMode

val GainGreen = Color(0xFF1B7F4B)
val LossRed = Color(0xFFB3261E)
val WarnAmber = Color(0xFF9A6400)
val InfoBlue = Color(0xFF1F4E79)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F4E79),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4F2),
    onPrimaryContainer = Color(0xFF0C2740),
    secondary = Color(0xFF2E6F6A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3ECE9),
    onSecondaryContainer = Color(0xFF0B3330),
    tertiary = Color(0xFF6B5A2E),
    surface = Color(0xFFF8F9FB),
    surfaceVariant = Color(0xFFEDF0F4),
    onSurface = Color(0xFF1A1C1F),
    onSurfaceVariant = Color(0xFF44474C),
    background = Color(0xFFF3F5F8),
    error = Color(0xFFB3261E),
    outline = Color(0xFF8E9196),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9CC4EA),
    onPrimary = Color(0xFF0B2942),
    primaryContainer = Color(0xFF234A6B),
    onPrimaryContainer = Color(0xFFD4E7FA),
    secondary = Color(0xFF9AD4CE),
    onSecondary = Color(0xFF073B37),
    surface = Color(0xFF171A1E),
    surfaceVariant = Color(0xFF23272C),
    onSurface = Color(0xFFE3E5E8),
    onSurfaceVariant = Color(0xFFC1C4C9),
    background = Color(0xFF101316),
    error = Color(0xFFF2B8B5),
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun AppTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
