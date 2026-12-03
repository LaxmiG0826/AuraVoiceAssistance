package com.aura.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.aura.assistant.domain.model.ThemeMode

private val AuraTeal = Color(0xFF0F6E6E)
private val AuraCyan = Color(0xFF26C6DA)
private val AuraAmber = Color(0xFFFFB300)

private val DarkColors = darkColorScheme(
    primary = AuraCyan,
    onPrimary = Color(0xFF002022),
    secondary = Color(0xFF80CBC4),
    tertiary = AuraAmber,
    background = Color(0xFF0D1216),
    surface = Color(0xFF151D23),
    surfaceVariant = Color(0xFF1E2931),
    onBackground = Color(0xFFE9F0F4),
    onSurface = Color(0xFFE9F0F4)
)

private val LightColors = lightColorScheme(
    primary = AuraTeal,
    onPrimary = Color.White,
    secondary = Color(0xFF00796B),
    tertiary = Color(0xFFD88400),
    background = Color(0xFFF6F9FA),
    surface = Color.White,
    surfaceVariant = Color(0xFFE8F0F2),
    onBackground = Color(0xFF111A1E),
    onSurface = Color(0xFF111A1E)
)

@Composable
fun AuraTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content
    )
}
