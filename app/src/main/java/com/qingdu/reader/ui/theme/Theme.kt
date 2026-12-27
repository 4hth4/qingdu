package com.qingdu.reader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.qingdu.reader.core.model.AppThemeMode

val Ink = Color(0xFF24332E)
val Forest = Color(0xFF21473D)
val Moss = Color(0xFF617568)
val Paper = Color(0xFFF7F6F2)
val Cream = Color(0xFFEEEBE3)
val Coral = Color(0xFFD98262)
val Muted = Color(0xFF858A84)
val DarkBackground = Color(0xFF141816)
val DarkSurface = Color(0xFF202622)

private val LightColors = lightColorScheme(
    primary = Forest,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE8DF),
    onPrimaryContainer = Forest,
    secondary = Coral,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF4DED2),
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Cream,
    onSurfaceVariant = Moss,
    outline = Color(0xFFDCDDD6),
    surfaceContainer = Color(0xFFF0EFEA),
    surfaceContainerHigh = Color(0xFFEAE9E3)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB6CDBB),
    onPrimary = Color(0xFF17362C),
    primaryContainer = Color(0xFF334A3F),
    onPrimaryContainer = Color(0xFFD5E5D9),
    secondary = Color(0xFFE3AA8E),
    background = DarkBackground,
    onBackground = Color(0xFFE6E8E2),
    surface = DarkBackground,
    onSurface = Color(0xFFE6E8E2),
    surfaceVariant = DarkSurface,
    onSurfaceVariant = Color(0xFFA6AEA7),
    outline = Color(0xFF3C443E),
    surfaceContainer = Color(0xFF1D221F),
    surfaceContainerHigh = Color(0xFF272E29)
)

@Composable
fun QingReaderTheme(mode: AppThemeMode = AppThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
