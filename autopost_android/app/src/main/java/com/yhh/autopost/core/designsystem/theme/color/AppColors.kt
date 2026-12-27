package com.yhh.autopost.core.designsystem.theme.color

import androidx.compose.ui.graphics.Color

/**
 * The raw palette: every colour the app may use, by name. Same idea and names
 * as hamropoints' `AppColors`.
 *
 * Screens should NOT use these directly. They read roles instead:
 *   MaterialTheme.colorScheme.primary      (Material roles, see AppColorSchemes)
 *   AppTheme.extendedColors.success        (our extra roles, see AppExtendedColors)
 * so light / dark mode and a re-brand only touch the theme files.
 *
 * To re-brand: change the values here. Nothing else.
 */
object AppColors {
    // ── Primary: Imperial Burgundy (buttons, active states) ──────────────────
    val primary = Color(0xFF7A1434)
    val primaryHover = Color(0xFF62102A)
    val primaryLightest = Color(0xFFF2E8EB)
    val primaryLightActive = Color(0xFFD6B6C0)

    // ── Brand ramp ────────────────────────────────────────────────────────────
    val deepBurgundy = Color(0xFF5C0A28)
    val plumBurgundy = Color(0xFF8A1C3D)
    val crimsonBerry = Color(0xFFB02E56)
    val softDustyRose = Color(0xFFCBB7C2)
    val lightBlushPink = Color(0xFFE4B6C2)
    val lilacGrey = Color(0xFFEDE7EA)
    val silkFrostWhite = Color(0xFFF7F4F6)

    // ── Neutrals ──────────────────────────────────────────────────────────────
    val white = Color(0xFFFFFFFF)
    val black = Color(0xFF000000)
    val textPrimary = Color(0xFF121212)
    val textSecondary = Color(0xFF6F6E6F)
    val textTertiary = Color(0xFF949294)
    val border = Color(0xFFD8D8D8)
    val borderLight = Color(0xFFF3F3F3)

    // ── Dark-mode neutrals ────────────────────────────────────────────────────
    val darkBackground = Color(0xFF151214)
    val darkSurface = Color(0xFF1E1A1C)
    val darkSurfaceHigh = Color(0xFF2B2629)
    val darkText = Color(0xFFECE6E9)
    val darkTextSecondary = Color(0xFFB5ADB1)
    val darkBorder = Color(0xFF4A4246)
    val primaryOnDark = Color(0xFFFFB1C3)

    // ── Semantic (base + light tint) ──────────────────────────────────────────
    val success = Color(0xFF3FA56B)
    val successLight = Color(0xFFECF6F0)
    val warning = Color(0xFFE2A93B)
    val warningLight = Color(0xFFFCF6EB)
    val error = Color(0xFFD64550)
    val errorLight = Color(0xFFFBECEE)
    val info = Color(0xFF4A6FA5)
    val infoLight = Color(0xFFEDF1F6)

    /** The dim layer behind dialogs and the popup loader. */
    val scrim = Color(0x66000000)

    // ── Social app brands (same in light and dark: they are logos) ───────────
    val tiktokInk = Color(0xFF111111)
    val tiktokCyan = Color(0xFF25F4EE)
    val tiktokRed = Color(0xFFFE2C55)
    val instagramYellow = Color(0xFFFEDA75)
    val instagramOrange = Color(0xFFFA7E1E)
    val instagramPink = Color(0xFFD62976)
    val instagramPurple = Color(0xFF962FBF)
    val instagramBlue = Color(0xFF4F5BD5)
    val facebookBlue = Color(0xFF1877F2)
    val youtubeRed = Color(0xFFFF0000)
    val pinterestRed = Color(0xFFE60023)
    val linkedinBlue = Color(0xFF0A66C2)
    val redditOrange = Color(0xFFFF4500)
}
