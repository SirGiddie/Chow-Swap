package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ForestSage,
    onPrimary = Color.White,
    primaryContainer = SoftMintMist,
    onPrimaryContainer = DeepMoss,
    secondary = Terracotta,
    onSecondary = Color.White,
    secondaryContainer = TerracottaSoft,
    onSecondaryContainer = Color(0xFF421506),
    tertiary = WarmAmber,
    onTertiary = DeepMoss,
    tertiaryContainer = GoldenWheat,
    onTertiaryContainer = Color(0xFF3A2800),
    background = WarmCream,
    onBackground = EspressoInk,
    surface = WarmCream,
    onSurface = EspressoInk,
    surfaceVariant = WarmAlabaster,
    onSurfaceVariant = OliveSlate,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = WarmAlabaster,
    surfaceContainer = Color(0xFFEDE7DC),
    surfaceContainerHigh = SoftStone,
    outline = Color(0xFF7B857C),
    outlineVariant = Color(0xFFD0C9BC),
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorSurface,
    onErrorContainer = Color(0xFF410002)
)

private val DarkColorScheme = darkColorScheme(
    primary = SageGlow,
    onPrimary = Color(0xFF043822),
    primaryContainer = ForestSageLight,
    onPrimaryContainer = SoftMintMist,
    secondary = TerracottaGlow,
    onSecondary = Color(0xFF561E0A),
    secondaryContainer = Color(0xFF833417),
    onSecondaryContainer = TerracottaSoft,
    tertiary = WheatGlow,
    onTertiary = Color(0xFF3E2C00),
    tertiaryContainer = Color(0xFF5B4300),
    onTertiaryContainer = GoldenWheat,
    background = NightMoss,
    onBackground = CreamInk,
    surface = NightMoss,
    onSurface = CreamInk,
    surfaceVariant = NightCanopy,
    onSurfaceVariant = MutedSageInk,
    surfaceContainerLowest = Color(0xFF0B120E),
    surfaceContainerLow = NightCanopy,
    surfaceContainer = NightCard,
    surfaceContainerHigh = Color(0xFF2B3D32),
    outline = Color(0xFF89968B),
    outlineVariant = Color(0xFF3A493E),
    error = ErrorCrimsonDark,
    onError = Color(0xFF690005),
    errorContainer = ErrorContainerDark,
    onErrorContainer = ErrorSurface
)

val PantryShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PantrySwapTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PantryTypography,
        shapes = PantryShapes,
        content = content
    )
}
