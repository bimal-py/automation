package com.yhh.autopost.feature.setup.presentation.component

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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckEntity

/** A button under a check, e.g. "Open settings". */
data class SetupAction(val label: String, val onClick: () -> Unit)

@Composable
fun SetupCheckTile(check: SetupCheckEntity, actions: List<SetupAction>) {
    val (icon, tint) = when {
        check.ok -> Icons.Outlined.Check to AppTheme.extendedColors.success
        check.required -> Icons.Outlined.PriorityHigh to AppTheme.colors.error
        else -> Icons.Outlined.Remove to AppTheme.extendedColors.warning
    }
    Row(Modifier.fillMaxWidth().padding(vertical = AppSpacing.sm)) {
        Box(Modifier.size(32.dp).background(tint.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(18.dp), tint = tint)
        }
        Spacer(Modifier.width(AppSpacing.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(check.title, style = AppTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (check.required && !check.ok) {
                    Surface(color = AppTheme.colors.errorContainer, shape = CircleShape) {
                        Text(
                            "required",
                            style = AppTheme.typography.labelSmall,
                            color = AppTheme.colors.error,
                            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xxs),
                        )
                    }
                }
            }
            Text(check.detail, style = AppTheme.typography.bodySmall, color = AppTheme.colors.onSurfaceVariant)
            if (!check.ok && actions.isNotEmpty()) {
                Row(
                    Modifier.padding(top = AppSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    actions.forEach { FilledTonalButton(onClick = it.onClick) { Text(it.label) } }
                }
            }
        }
    }
}
