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

private val PawTagDarkColorScheme = darkColorScheme(
    primary = SunsetCoral,
    onPrimary = Color(0xFF280B04),
    primaryContainer = Color(0xFF4D1E14),
    onPrimaryContainer = SunsetCoralSoft,
    secondary = ElectricTeal,
    onSecondary = Color(0xFF002522),
    secondaryContainer = ElectricTealContainer,
    onSecondaryContainer = Color(0xFFA9FAF2),
    tertiary = PlushLavender,
    onTertiary = Color(0xFF240F47),
    tertiaryContainer = PlushLavenderContainer,
    onTertiaryContainer = Color(0xFFE7D4FF),
    background = TwilightAbyss,
    onBackground = StarlightWhite,
    surface = TwilightSurface,
    onSurface = StarlightWhite,
    surfaceVariant = TwilightCard,
    onSurfaceVariant = MistLavender,
    surfaceContainerLowest = TwilightAbyss,
    surfaceContainerLow = TwilightSurface,
    surfaceContainer = TwilightCard,
    surfaceContainerHigh = TwilightCardElevated,
    surfaceContainerHighest = Color(0xFF352D5A),
    outline = TwilightOutline,
    outlineVariant = Color(0xFF2C254B),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF38050E),
    errorContainer = Color(0xFF5A1624),
    onErrorContainer = Color(0xFFFFD6DC),
)

private val PawTagLightColorScheme = lightColorScheme(
    primary = SunsetCoralDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBD2),
    onPrimaryContainer = Color(0xFF410E03),
    secondary = ElectricTealDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC2F7F2),
    onSecondaryContainer = Color(0xFF002A27),
    tertiary = PlushLavenderDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEBDFFF),
    onTertiaryContainer = Color(0xFF240958),
    background = CloudCanvas,
    onBackground = InkDeep,
    surface = CloudSurface,
    onSurface = InkDeep,
    surfaceVariant = CloudCard,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = CloudSurface,
    surfaceContainerLow = CloudCanvas,
    surfaceContainer = CloudCard,
    surfaceContainerHigh = Color(0xFFE7DFFC),
    surfaceContainerHighest = Color(0xFFDDD2F8),
    outline = CloudOutline,
    outlineVariant = Color(0xFFE8E0F7),
    error = Color(0xFFBA1A3C),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD9),
    onErrorContainer = Color(0xFF410009),
)

val PawTagShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun PawTagTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> PawTagDarkColorScheme
        else -> PawTagLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PawTagTypography,
        shapes = PawTagShapes,
        content = content,
    )
}
