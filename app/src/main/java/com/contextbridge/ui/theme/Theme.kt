package com.contextbridge.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.contextbridge.settings.AccentTheme
import com.contextbridge.settings.ThemeMode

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

/** Accent palettes: light primary, light container, dark primary, dark container. */
private class Accent(val lp: Long, val lc: Long, val lon: Long, val dp: Long, val dc: Long, val don: Long)

private fun accentOf(a: AccentTheme) = when (a) {
    AccentTheme.INDIGO -> null
    AccentTheme.TEAL -> Accent(0xFF0F766E, 0xFFCCFBF1, 0xFF042F2E, 0xFF5EEAD4, 0xFF115E59, 0xFFCCFBF1)
    AccentTheme.ROSE -> Accent(0xFFE11D48, 0xFFFFE4E6, 0xFF4C0519, 0xFFFDA4AF, 0xFF9F1239, 0xFFFFE4E6)
    AccentTheme.AMBER -> Accent(0xFFB45309, 0xFFFEF3C7, 0xFF451A03, 0xFFFCD34D, 0xFF92400E, 0xFFFEF3C7)
    AccentTheme.FOREST -> Accent(0xFF15803D, 0xFFDCFCE7, 0xFF052E16, 0xFF86EFAC, 0xFF166534, 0xFFDCFCE7)
}

@Composable
fun ContextBridgeTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    accent: AccentTheme = AccentTheme.INDIGO,
    amoled: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    var scheme = if (dark) Dark else Light
    accentOf(accent)?.let { a ->
        scheme = if (dark) scheme.copy(primary = Color(a.dp), onPrimary = Color(a.lon),
            primaryContainer = Color(a.dc), onPrimaryContainer = Color(a.don),
            secondaryContainer = Color(a.dc), onSecondaryContainer = Color(a.don))
        else scheme.copy(primary = Color(a.lp), onPrimary = Color.White, primaryContainer = Color(a.lc), onPrimaryContainer = Color(a.lon),
            secondaryContainer = Color(a.lc), onSecondaryContainer = Color(a.lon))
    }
    if (dark && amoled) scheme = scheme.copy(
        background = Color.Black, surface = Color.Black, surfaceVariant = Color(0xFF17171C),
        surfaceContainer = Color(0xFF0B0B0E), surfaceContainerLow = Color(0xFF070709), surfaceContainerHigh = Color(0xFF121216),
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
