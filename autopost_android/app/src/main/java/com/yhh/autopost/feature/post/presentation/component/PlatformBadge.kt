package com.yhh.autopost.feature.post.presentation.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yhh.autopost.core.designsystem.theme.color.AppColors
import com.yhh.autopost.feature.post.domain.entity.PlatformId

/** A small app-icon-like square in the app's own colours (not the real logo). */
@Composable
fun PlatformBadge(id: PlatformId, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val background: Brush = when (id) {
        PlatformId.TIKTOK -> SolidColor(AppColors.tiktokInk)
        PlatformId.INSTAGRAM -> Brush.linearGradient(
            listOf(AppColors.instagramYellow, AppColors.instagramOrange, AppColors.instagramPink, AppColors.instagramPurple, AppColors.instagramBlue),
        )
        PlatformId.FACEBOOK -> SolidColor(AppColors.facebookBlue)
        PlatformId.YOUTUBE -> SolidColor(AppColors.youtubeRed)
        PlatformId.PINTEREST -> SolidColor(AppColors.pinterestRed)
        PlatformId.LINKEDIN -> SolidColor(AppColors.linkedinBlue)
        PlatformId.REDDIT -> SolidColor(AppColors.redditOrange)
    }
    Box(
        modifier.size(size).background(background, RoundedCornerShape(size * 0.28f)),
        contentAlignment = Alignment.Center,
    ) {
        val glyph = size * 0.55f
        when (id) {
            PlatformId.TIKTOK -> Box {
                // The cyan / red offset look, drawn with a plain music note.
                Icon(Icons.Outlined.MusicNote, null, Modifier.offset((-1.5).dp, (-1.5).dp).size(glyph), tint = AppColors.tiktokCyan)
                Icon(Icons.Outlined.MusicNote, null, Modifier.offset(1.5.dp, 1.5.dp).size(glyph), tint = AppColors.tiktokRed)
                Icon(Icons.Outlined.MusicNote, null, Modifier.size(glyph), tint = Color.White)
            }
            PlatformId.INSTAGRAM -> Icon(Icons.Outlined.CameraAlt, null, Modifier.size(glyph), tint = Color.White)
            PlatformId.YOUTUBE -> Icon(Icons.Filled.PlayArrow, null, Modifier.size(glyph), tint = Color.White)
            PlatformId.FACEBOOK, PlatformId.PINTEREST, PlatformId.LINKEDIN, PlatformId.REDDIT -> Text(
                when (id) {
                    PlatformId.FACEBOOK -> "f"
                    PlatformId.PINTEREST -> "P"
                    PlatformId.REDDIT -> "r/"
                    else -> "in"
                },
                color = Color.White,
                style = TextStyle(fontSize = (size.value * 0.6f).sp, fontWeight = FontWeight.Black),
            )
        }
    }
}
