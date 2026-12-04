package com.auyang.sleepsounds.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DeepNight = Color(0xFF101828)
private val Moonlight = Color(0xFFE8ECFF)
private val SoftLavender = Color(0xFFB8B5FF)
private val QuietBlue = Color(0xFF405677)

private val DarkColors = darkColorScheme(
    primary = SoftLavender,
    secondary = Moonlight,
    background = DeepNight,
    surface = Color(0xFF18233A),
)

private val LightColors = lightColorScheme(
    primary = QuietBlue,
    secondary = Color(0xFF53647F),
    background = Color(0xFFF7F8FC),
    surface = Color.White,
)

@Composable
fun SleepSoundsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}

