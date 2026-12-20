package com.yhh.autopost.core.designsystem.theme.extension

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.yhh.autopost.core.designsystem.theme.color.AppColors

/**
 * Colour roles Material 3 does not have (success, warning, info...).
 * The Compose version of Flutter's `ThemeExtension` (hamropoints'
 * `CustomThemeExtension`). Read it with `AppTheme.extendedColors.success`.
 *
 * To add a role: add a field here and give it a light and a dark value.
 */
@Immutable
data class AppExtendedColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val textTertiary: Color,
    val scrim: Color,
) {
    companion object {
        val light = AppExtendedColors(
            success = AppColors.success,
            successContainer = AppColors.successLight,
            warning = AppColors.warning,
            warningContainer = AppColors.warningLight,
            info = AppColors.info,
            infoContainer = AppColors.infoLight,
            textTertiary = AppColors.textTertiary,
            scrim = AppColors.scrim,
        )

        val dark = AppExtendedColors(
            success = Color(0xFF7BD3A0),
            successContainer = Color(0xFF1C3A29),
            warning = Color(0xFFF3C977),
            warningContainer = Color(0xFF3D3019),
            info = Color(0xFF9DB8E0),
            infoContainer = Color(0xFF1F2A3B),
            textTertiary = AppColors.darkTextSecondary,
            scrim = Color(0x99000000),
        )
    }
}

internal val LocalAppExtendedColors = staticCompositionLocalOf { AppExtendedColors.light }
