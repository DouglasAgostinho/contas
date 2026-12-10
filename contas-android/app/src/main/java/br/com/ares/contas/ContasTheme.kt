package br.com.ares.contas

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Blue = Color(0xFF3E85DC)
private val BlueLight = Color(0xFFEAF2FF)
private val Ink = Color(0xFF17243A)
private val Muted = Color(0xFF64748B)

private val LightColors = lightColorScheme(
    primary = Blue, onPrimary = Color(0xFF101D32), primaryContainer = BlueLight,
    onPrimaryContainer = Ink, secondary = Color(0xFF55749E),
    background = Color(0xFFF6F8FC), onBackground = Ink,
    surface = Color.White, onSurface = Ink, surfaceVariant = BlueLight,
    onSurfaceVariant = Muted,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFAAC7FF), onPrimary = Color(0xFF003064),
    primaryContainer = Color(0xFF164987), onPrimaryContainer = Color(0xFFD7E3FF),
    secondary = Color(0xFFB4C8E8), background = Color(0xFF111923),
    onBackground = Color(0xFFE1E8F2), surface = Color(0xFF17212D),
    onSurface = Color(0xFFE1E8F2), surfaceVariant = Color(0xFF26374A),
    onSurfaceVariant = Color(0xFFC0CCDA),
)

@Composable
fun ContasTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(colorScheme = colorScheme, content = content)
}
