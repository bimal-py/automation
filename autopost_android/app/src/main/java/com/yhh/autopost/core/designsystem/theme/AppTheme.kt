package com.yhh.autopost.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import com.yhh.autopost.core.designsystem.theme.color.AppColorSchemes
import com.yhh.autopost.core.designsystem.theme.extension.AppExtendedColors
import com.yhh.autopost.core.designsystem.theme.extension.LocalAppExtendedColors
import com.yhh.autopost.core.designsystem.theme.token.AppShapes
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.core.designsystem.theme.typography.AppTypography

/** Light, dark, or follow the phone (hamropoints' theme modes). */
enum class AppThemeMode { SYSTEM, LIGHT, DARK }

/**
 * The one place the look is assembled (hamropoints' `AppThemeBuilder`):
 *
 *   AppColors (palette) ─┬─> AppColorSchemes (Material roles) ─┐
 *                        └─> AppExtendedColors (extra roles)  ─┼─> AppTheme { ... }
 *   AppTypography, AppShapes ─────────────────────────────────┘
 *
 * Wrap the app once: `AppTheme { AppNavHost() }`.
 *
 * @param dynamicColor use the phone's wallpaper colours (Android 12+) instead of the brand.
 */
@Composable
fun AppTheme(
    mode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> AppColorSchemes.dark
        else -> AppColorSchemes.light
    }
    CompositionLocalProvider(
        LocalAppExtendedColors provides if (dark) AppExtendedColors.dark else AppExtendedColors.light,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/**
 * Read the theme anywhere in a composable, like Flutter's `Theme.of(context)`:
 *   AppTheme.colors.primary, AppTheme.extendedColors.success,
 *   AppTheme.typography.bodySmall, AppTheme.spacing.lg
 */
object AppTheme {
    val colors: ColorScheme
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme

    val extendedColors: AppExtendedColors
        @Composable @ReadOnlyComposable
        get() = LocalAppExtendedColors.current

    val typography: Typography
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography

    val shapes: Shapes
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.shapes

    val spacing: AppSpacing get() = AppSpacing
}
