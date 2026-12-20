package com.yhh.autopost.core.designsystem.theme.color

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme

/**
 * Maps the palette onto Material 3 roles (hamropoints' `AppColorSchemes`).
 * Every Material component (Button, Card, TextField, Switch...) reads these
 * roles, so this file is the Compose version of Flutter's ThemeData colours.
 */
object AppColorSchemes {
    val light: ColorScheme = lightColorScheme(
        primary = AppColors.primary,
        onPrimary = AppColors.white,
        primaryContainer = AppColors.primaryLightest,
        onPrimaryContainer = AppColors.primaryHover,
        secondary = AppColors.crimsonBerry,
        onSecondary = AppColors.white,
        secondaryContainer = AppColors.lilacGrey,
        onSecondaryContainer = AppColors.deepBurgundy,
        tertiary = AppColors.plumBurgundy,
        onTertiary = AppColors.white,
        background = AppColors.silkFrostWhite,
        onBackground = AppColors.textPrimary,
        surface = AppColors.white,
        onSurface = AppColors.textPrimary,
        surfaceVariant = AppColors.lilacGrey,
        onSurfaceVariant = AppColors.textSecondary,
        surfaceContainerLowest = AppColors.white,
        surfaceContainerLow = AppColors.white,
        surfaceContainer = AppColors.silkFrostWhite,
        surfaceContainerHigh = AppColors.lilacGrey,
        surfaceContainerHighest = AppColors.lilacGrey,
        outline = AppColors.border,
        outlineVariant = AppColors.borderLight,
        error = AppColors.error,
        onError = AppColors.white,
        errorContainer = AppColors.errorLight,
        onErrorContainer = AppColors.error,
        scrim = AppColors.black,
    )

    val dark: ColorScheme = darkColorScheme(
        primary = AppColors.primaryOnDark,
        onPrimary = AppColors.deepBurgundy,
        primaryContainer = AppColors.primaryHover,
        onPrimaryContainer = AppColors.primaryLightest,
        secondary = AppColors.lightBlushPink,
        onSecondary = AppColors.deepBurgundy,
        secondaryContainer = AppColors.darkSurfaceHigh,
        onSecondaryContainer = AppColors.darkText,
        tertiary = AppColors.softDustyRose,
        onTertiary = AppColors.deepBurgundy,
        background = AppColors.darkBackground,
        onBackground = AppColors.darkText,
        surface = AppColors.darkSurface,
        onSurface = AppColors.darkText,
        surfaceVariant = AppColors.darkSurfaceHigh,
        onSurfaceVariant = AppColors.darkTextSecondary,
        surfaceContainerLowest = AppColors.darkBackground,
        surfaceContainerLow = AppColors.darkSurface,
        surfaceContainer = AppColors.darkSurface,
        surfaceContainerHigh = AppColors.darkSurfaceHigh,
        surfaceContainerHighest = AppColors.darkSurfaceHigh,
        outline = AppColors.darkBorder,
        outlineVariant = AppColors.darkSurfaceHigh,
        error = AppColors.error,
        onError = AppColors.white,
        scrim = AppColors.black,
    )
}
