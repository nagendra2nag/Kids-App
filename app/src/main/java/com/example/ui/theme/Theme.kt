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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = GuardianPrimaryDark,
    onPrimary = GuardianOnPrimaryDark,
    primaryContainer = GuardianPrimaryContainerDark,
    onPrimaryContainer = GuardianOnPrimaryContainerDark,
    secondary = GuardianSecondaryDark,
    onSecondary = GuardianOnSecondaryDark,
    secondaryContainer = GuardianSecondaryContainerDark,
    onSecondaryContainer = GuardianOnSecondaryContainerDark,
    tertiary = GuardianTertiaryDark,
    onTertiary = GuardianOnTertiaryDark,
    tertiaryContainer = GuardianTertiaryContainerDark,
    onTertiaryContainer = GuardianOnTertiaryContainerDark,
    error = GuardianErrorDark,
    onError = GuardianOnErrorDark,
    errorContainer = GuardianErrorContainerDark,
    onErrorContainer = GuardianOnErrorContainerDark,
    background = GuardianBackgroundDark,
    onBackground = GuardianOnBackgroundDark,
    surface = GuardianSurfaceDark,
    onSurface = GuardianOnSurfaceDark,
    surfaceVariant = GuardianSurfaceVariantDark,
    onSurfaceVariant = GuardianOnSurfaceVariantDark,
    outline = GuardianOutlineDark
)

private val LightColorScheme = lightColorScheme(
    primary = GuardianPrimaryLight,
    onPrimary = GuardianOnPrimaryLight,
    primaryContainer = GuardianPrimaryContainerLight,
    onPrimaryContainer = GuardianOnPrimaryContainerLight,
    secondary = GuardianSecondaryLight,
    onSecondary = GuardianOnSecondaryLight,
    secondaryContainer = GuardianSecondaryContainerLight,
    onSecondaryContainer = GuardianOnSecondaryContainerLight,
    tertiary = GuardianTertiaryLight,
    onTertiary = GuardianOnTertiaryLight,
    tertiaryContainer = GuardianTertiaryContainerLight,
    onTertiaryContainer = GuardianOnTertiaryContainerLight,
    error = GuardianErrorLight,
    onError = GuardianOnErrorLight,
    errorContainer = GuardianErrorContainerLight,
    onErrorContainer = GuardianOnErrorContainerLight,
    background = GuardianBackgroundLight,
    onBackground = GuardianOnBackgroundLight,
    surface = GuardianSurfaceLight,
    onSurface = GuardianOnSurfaceLight,
    surfaceVariant = GuardianSurfaceVariantLight,
    onSurfaceVariant = GuardianOnSurfaceVariantLight,
    outline = GuardianOutlineLight
)

val GuardianShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun KidsAppGuardianTheme(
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
        typography = GuardianTypography,
        shapes = GuardianShapes,
        content = content
    )
}
