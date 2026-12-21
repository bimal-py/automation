package com.yhh.autopost.core.designsystem.theme.typography

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Text styles (hamropoints' `typography/`). Screens use the Material names:
 * `AppTheme.typography.titleMedium`, `bodySmall`...
 *
 * Every size is written out here (not Material's defaults), a little tighter
 * than Material's because AutoPost is a dense tool screen. Change a size here
 * and every screen follows.
 *
 * The phone's own "Font size" setting still applies on top, but AppTheme caps
 * it (see [MAX_FONT_SCALE]) so the biggest setting can't break the layout.
 *
 * To use a custom font: put the .ttf files in res/font/ and set [AppFontFamily]
 * to `FontFamily(Font(R.font.my_font_regular), Font(R.font.my_font_bold, FontWeight.Bold))`.
 */
val AppFontFamily: FontFamily = FontFamily.Default

/** The largest phone font scale the app follows (1.0 = normal). */
const val MAX_FONT_SCALE = 1.3f

/** The smallest; tiny text is hard to read on a phone held at arm's length. */
const val MIN_FONT_SCALE = 0.9f

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: TextUnit = 0.sp) =
    TextStyle(fontFamily = AppFontFamily, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking)

val AppTypography = Typography(
    // Screen titles: "AutoPost", "Setup".
    headlineSmall = style(24, 30, FontWeight.Bold),
    // Sheet titles: "Choose a video", "TikTok settings".
    titleLarge = style(20, 26, FontWeight.SemiBold),
    // Card titles, the video name.
    titleMedium = style(16, 22, FontWeight.SemiBold),
    // Row titles: "TikTok", a setup check.
    titleSmall = style(14, 20, FontWeight.SemiBold),
    bodyLarge = style(15, 22),
    bodyMedium = style(14, 20),
    // Explanations under a title.
    bodySmall = style(12, 17),
    // Buttons.
    labelLarge = style(14, 20, FontWeight.SemiBold, 0.1.sp),
    // Section headers ("POST TO"), chips.
    labelMedium = style(12, 16, FontWeight.SemiBold, 0.5.sp),
    // Badges: durations, "required", status pills.
    labelSmall = style(11, 14, FontWeight.Medium, 0.3.sp),
)

/** Styles that are not Material roles. */
object AppTextStyles {
    /** Logs and file paths. */
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp)
}
