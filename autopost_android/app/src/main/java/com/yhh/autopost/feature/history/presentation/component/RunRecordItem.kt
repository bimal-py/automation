package com.yhh.autopost.feature.history.presentation.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yhh.autopost.core.designsystem.component.media.MediaThumbnail
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.history.domain.entity.RunRecordEntity
import com.yhh.autopost.feature.post.domain.entity.PostStatus
import com.yhh.autopost.feature.post.presentation.component.PlatformBadge
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One run in the History list: picture, time, mode, each app's result, overall outcome. */
@Composable
fun RunRecordItem(record: RunRecordEntity, onClick: () -> Unit) {
    val style = record.outcomeStyle()
    Surface(
        onClick = onClick,
        shape = AppTheme.shapes.extraLarge,
        color = AppTheme.colors.surface,
        border = BorderStroke(1.dp, AppTheme.colors.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(AppSpacing.md), verticalAlignment = Alignment.CenterVertically) {
            Box {
                MediaThumbnail(
                    record.coverUri.orEmpty(),
                    Modifier.size(width = 52.dp, height = 64.dp).clip(RoundedCornerShape(10.dp)),
                    sizePx = 256,
                )
                if (record.media.size > 1) {
                    Text(
                        "${record.media.size}",
                        style = AppTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp),
                    )
                }
            }
            Spacer(Modifier.width(AppSpacing.md))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
                Text(
                    record.mediaTitle,
                    style = AppTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${TIME.format(Date(record.startedAt))} · ${if (record.live) "Live" else "Dry run"}" +
                        (record.durationSeconds?.let { " · ${formatSeconds(it)}" } ?: ""),
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(AppSpacing.xxs))
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    record.platforms.forEach { p ->
                        val result = record.results.firstOrNull { it.platform == p }
                        val alpha = if (result == null || result.status == PostStatus.SKIPPED) 0.35f else 1f
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            border = when (result?.status) {
                                PostStatus.FAILED -> BorderStroke(2.dp, AppTheme.colors.error)
                                else -> null
                            },
                            color = AppTheme.colors.surface.copy(alpha = 0f),
                        ) {
                            PlatformBadge(p, size = 22.dp, modifier = Modifier.padding(1.dp).alpha(alpha))
                        }
                    }
                }
            }
            Spacer(Modifier.width(AppSpacing.sm))
            Surface(color = style.color.copy(alpha = 0.14f), shape = CircleShape) {
                Row(
                    Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(style.icon, null, Modifier.size(14.dp), tint = style.color)
                    Spacer(Modifier.width(AppSpacing.xs))
                    Text(style.label, style = AppTheme.typography.labelSmall, color = style.color)
                }
            }
        }
    }
}

private val TIME = SimpleDateFormat("HH:mm", Locale.getDefault())

/** 95 → "1m 35s", 40 → "40s". */
fun formatSeconds(seconds: Long): String = if (seconds >= 60) "${seconds / 60}m ${seconds % 60}s" else "${seconds}s"
