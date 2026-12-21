package com.yhh.autopost.feature.history.presentation.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.post.domain.entity.PostResultEntity
import com.yhh.autopost.feature.post.domain.entity.PostStatus
import com.yhh.autopost.feature.post.presentation.component.PlatformBadge

/** One app's result: badge, what happened, and a coloured status pill. */
@Composable
fun RunResultRow(result: PostResultEntity, settings: List<String> = emptyList()) {
    Row(Modifier.padding(vertical = AppSpacing.sm), verticalAlignment = Alignment.Top) {
        PlatformBadge(result.platform, size = 34.dp)
        Spacer(Modifier.width(AppSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(result.platform.label, style = AppTheme.typography.titleSmall)
            Text(result.detail, style = AppTheme.typography.bodySmall, color = AppTheme.colors.onSurfaceVariant)
            if (settings.isNotEmpty()) {
                Text(
                    settings.joinToString(" · "),
                    style = AppTheme.typography.labelSmall,
                    color = AppTheme.colors.primary,
                    modifier = Modifier.padding(top = AppSpacing.xxs),
                )
            }
        }
        Spacer(Modifier.width(AppSpacing.sm))
        StatusPill(result.status, result.seconds)
    }
}

@Composable
fun StatusPill(status: PostStatus, seconds: Double? = null) {
    val color: Color = when (status) {
        PostStatus.POSTED, PostStatus.DRY_RUN -> AppTheme.extendedColors.success
        PostStatus.FAILED -> AppTheme.colors.error
        PostStatus.SKIPPED -> AppTheme.colors.onSurfaceVariant
    }
    Surface(color = color.copy(alpha = 0.14f), shape = CircleShape) {
        Text(
            status.label + (seconds?.let { " · ${it.toInt()}s" }.orEmpty()),
            style = AppTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xxs),
        )
    }
}
