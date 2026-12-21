package com.yhh.autopost.feature.post.presentation.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yhh.autopost.core.designsystem.component.card.AppSectionCard
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.post.domain.entity.PlatformId

/**
 * "Post to": one row per app. Tap the row to tick it; the sliders icon opens
 * that app's own settings (privacy, comments, its own caption...).
 * A row also says when the app is missing, or can't take the chosen items.
 */
@Composable
fun PlatformList(
    selected: Set<PlatformId>,
    summaryOf: (PlatformId) -> String?,
    mediaProblemOf: (PlatformId) -> String?,
    notInstalled: Set<PlatformId>,
    enabled: Boolean,
    onToggle: (PlatformId) -> Unit,
    onCustomize: (PlatformId) -> Unit,
) {
    AppSectionCard(
        title = "Post to",
        subtitle = "One after another, in this order",
        trailing = {
            Text(
                "${selected.size}/${PlatformId.entries.size}",
                style = AppTheme.typography.labelMedium,
                color = AppTheme.colors.onSurfaceVariant,
            )
        },
        contentPadding = PaddingValues(start = AppSpacing.lg, end = AppSpacing.xs, top = AppSpacing.md, bottom = AppSpacing.xs),
    ) {
        Column {
            PlatformId.entries.forEachIndexed { index, id ->
                if (index > 0) HorizontalDivider(color = AppTheme.colors.outlineVariant.copy(alpha = 0.6f))
                PlatformRow(
                    id = id,
                    checked = id in selected,
                    summary = summaryOf(id),
                    problem = when {
                        id in notInstalled -> "Not installed on this phone · skipped"
                        else -> mediaProblemOf(id)?.let { "Skipped: $it" }
                    },
                    enabled = enabled,
                    onToggle = { onToggle(id) },
                    onCustomize = { onCustomize(id) },
                )
            }
        }
    }
}

@Composable
private fun PlatformRow(
    id: PlatformId,
    checked: Boolean,
    summary: String?,
    problem: String?,
    enabled: Boolean,
    onToggle: () -> Unit,
    onCustomize: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlatformBadge(id, Modifier.alpha(if (checked) 1f else 0.45f), size = 32.dp)
        Spacer(Modifier.width(AppSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(id.label, style = AppTheme.typography.titleSmall)
            Text(
                problem ?: summary ?: "App's own defaults",
                style = AppTheme.typography.bodySmall,
                color = when {
                    problem != null && checked -> AppTheme.extendedColors.warning
                    summary != null && problem == null -> AppTheme.colors.primary
                    else -> AppTheme.colors.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onCustomize, enabled = enabled) {
            Icon(Icons.Outlined.Tune, "${id.label} settings", tint = AppTheme.colors.onSurfaceVariant)
        }
        Checkbox(checked = checked, onCheckedChange = { onToggle() }, enabled = enabled)
    }
}
