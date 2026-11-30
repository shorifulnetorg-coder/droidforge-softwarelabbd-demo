package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val UserLightColorScheme = lightColorScheme(
    primary = NexoraEmerald,
    onPrimary = Color.White,
    primaryContainer = NexoraMintContainer,
    onPrimaryContainer = NexoraOnMint,
    secondary = NexoraTealBright,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F7F1),
    onSecondaryContainer = NexoraOnMint,
    tertiary = NexoraSeenBlue,
    background = NexoraLightBg,
    onBackground = Color(0xFF111B21),
    surface = NexoraLightSurface,
    onSurface = Color(0xFF111B21),
    surfaceVariant = NexoraLightSurfaceVariant,
    onSurfaceVariant = Color(0xFF54656F),
    error = NexoraDangerRed
)

private val UserDarkColorScheme = darkColorScheme(
    primary = NexoraTealBright,
    onPrimary = Color(0xFF04261E),
    primaryContainer = NexoraSentBubbleDark,
    onPrimaryContainer = Color(0xFFD9FDD3),
    secondary = NexoraOnlineGreen,
    onSecondary = Color(0xFF04261E),
    secondaryContainer = Color(0xFF163832),
    onSecondaryContainer = Color(0xFFD9FDD3),
    tertiary = NexoraSeenBlue,
    background = NexoraDarkBg,
    onBackground = Color(0xFFE9EDEF),
    surface = NexoraDarkSurface,
    onSurface = Color(0xFFE9EDEF),
    surfaceVariant = NexoraDarkSurfaceVariant,
    onSurfaceVariant = Color(0xFF8696A0),
    error = NexoraDangerRed
)

private val AdminDarkColorScheme = darkColorScheme(
    primary = AdminPurplePrimary,
    onPrimary = Color.White,
    primaryContainer = AdminPurpleSoft,
    onPrimaryContainer = AdminTextPrimary,
    secondary = AdminBlueSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF172B5E),
    onSecondaryContainer = AdminTextPrimary,
    tertiary = AdminCyanAccent,
    background = AdminNavyBg,
    onBackground = AdminTextPrimary,
    surface = AdminNavySurface,
    onSurface = AdminTextPrimary,
    surfaceVariant = AdminNavyCard,
    onSurfaceVariant = AdminTextMuted,
    outline = AdminBorderSubtle,
    error = NexoraDangerRed
)

@Composable
fun NexoraUserTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) UserDarkColorScheme else UserLightColorScheme,
        typography = NexoraTypography,
        content = content
    )
}

@Composable
fun NexoraAdminTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AdminDarkColorScheme,
        typography = NexoraTypography,
        content = content
    )
}
