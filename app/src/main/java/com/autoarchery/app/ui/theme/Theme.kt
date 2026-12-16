package com.autoarchery.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColorScheme = lightColorScheme(
    primary = SessionAccent,
    onPrimary = SessionAccentOn,
    primaryContainer = SessionAccentContainer,
    onPrimaryContainer = SessionAccentOnContainer,
    secondary = EditedBlue,
    onSecondary = EditedBlueOn,
    secondaryContainer = EditedBlueContainer,
    onSecondaryContainer = EditedBlueOnContainer,
    tertiary = PendingOrange,
    onTertiary = PendingOrangeOn,
    tertiaryContainer = PendingOrangeContainer,
    onTertiaryContainer = PendingOrangeOnContainer,
    background = LightSurface,
    onBackground = LightOnSurface,
    surfaceContainerLow = androidx.compose.ui.graphics.Color.White,
    surfaceContainer = androidx.compose.ui.graphics.Color.White,
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFFE8F1F3),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color.White,
    outlineVariant = androidx.compose.ui.graphics.Color(0xFFD0DFE6),
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkSessionAccent,
    onPrimary = DarkSessionAccentOn,
    primaryContainer = DarkSessionAccentContainer,
    onPrimaryContainer = DarkSessionAccentOnContainer,
    secondary = DarkEditedBlue,
    onSecondary = DarkEditedBlueOn,
    secondaryContainer = DarkEditedBlueContainer,
    onSecondaryContainer = DarkEditedBlueOnContainer,
    tertiary = DarkPendingOrange,
    onTertiary = DarkPendingOrangeOn,
    tertiaryContainer = DarkPendingOrangeContainer,
    onTertiaryContainer = DarkPendingOrangeOnContainer,
    background = DarkSurface,
    onBackground = DarkOnSurface,
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF17232D),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFF192C37),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF203642),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF203642),
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
)

@Composable
fun AutoArcheryTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
