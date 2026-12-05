package com.contextbridge.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Brand palette: indigo (primary) + teal (secondary), matching the app icon. */
private val Light = lightColorScheme(
    primary = Color(0xFF4F46E5), onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF), onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0D9488), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1), onSecondaryContainer = Color(0xFF042F2E),
    tertiary = Color(0xFF7C3AED),
    background = Color(0xFFF8F7FF), surface = Color(0xFFF8F7FF),
    surfaceVariant = Color(0xFFECEBF7), onSurfaceVariant = Color(0xFF46455A),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA5B4FC), onPrimary = Color(0xFF1E1B4B),
    primaryContainer = Color(0xFF3730A3), onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF5EEAD4), onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF115E59), onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = Color(0xFFC4B5FD),
    background = Color(0xFF0F0E1A), surface = Color(0xFF0F0E1A),
    surfaceVariant = Color(0xFF26243A), onSurfaceVariant = Color(0xFFC9C7DC),
)

@Composable
fun ContextBridgeTheme(mode: com.contextbridge.settings.ThemeMode = com.contextbridge.settings.ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        com.contextbridge.settings.ThemeMode.SYSTEM -> isSystemInDarkTheme()
        com.contextbridge.settings.ThemeMode.LIGHT -> false
        com.contextbridge.settings.ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
