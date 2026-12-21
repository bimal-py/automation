package com.yhh.autopost.feature.post.presentation.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.post.domain.entity.PostRunStateEntity
import com.yhh.autopost.feature.post.domain.entity.PostStatus
import com.yhh.autopost.feature.post.domain.entity.RunPhase

/**
 * After a run: one short line about how it went, "Details" (opens it in
 * History) and ✕ (back to an empty-looking form). The full report lives in History.
 */
@Composable
fun LastRunBanner(run: PostRunStateEntity, onDetails: (() -> Unit)?, onDismiss: () -> Unit) {
    val ok = run.results.count { it.status == PostStatus.POSTED || it.status == PostStatus.DRY_RUN }
    val failed = run.results.count { it.status == PostStatus.FAILED }
    val (icon, color, title) = when {
        run.phase == RunPhase.CANCELLED -> Triple(Icons.Outlined.StopCircle, AppTheme.colors.onSurfaceVariant, "Run stopped")
        run.error != null -> Triple(Icons.Outlined.ErrorOutline, AppTheme.colors.error, "Run failed")
        failed > 0 && ok > 0 -> Triple(Icons.Outlined.WarningAmber, AppTheme.extendedColors.warning, "$ok of ${run.results.size} apps worked")
        failed > 0 || ok == 0 -> Triple(Icons.Outlined.ErrorOutline, AppTheme.colors.error, "No app worked")
        run.live -> Triple(Icons.Outlined.CheckCircle, AppTheme.extendedColors.success, "Posted to $ok app${if (ok == 1) "" else "s"}")
        else -> Triple(Icons.Outlined.CheckCircle, AppTheme.extendedColors.success, "Dry run OK in $ok app${if (ok == 1) "" else "s"}")
    }
    Surface(color = color.copy(alpha = 0.12f), shape = AppTheme.shapes.extraLarge) {
        Row(
            Modifier.fillMaxWidth().padding(start = AppSpacing.lg, top = AppSpacing.sm, bottom = AppSpacing.sm, end = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).background(color.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(20.dp), tint = color)
            }
            Spacer(Modifier.width(AppSpacing.md))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
                Text(title, style = AppTheme.typography.titleSmall)
                Text(
                    run.error ?: run.results.joinToString(" · ") { "${it.platform.label}: ${it.status.label}" },
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            if (onDetails != null) FilledTonalButton(onClick = onDetails) { Text("Details") }
            IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Hide") }
        }
    }
}
