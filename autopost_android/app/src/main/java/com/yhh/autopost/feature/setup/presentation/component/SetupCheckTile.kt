package com.yhh.autopost.feature.setup.presentation.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckEntity

/** A button under a check, e.g. "Open settings". */
data class SetupAction(val label: String, val onClick: () -> Unit)

@Composable
fun SetupCheckTile(check: SetupCheckEntity, actions: List<SetupAction>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(AppSpacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    check.ok -> Icon(Icons.Filled.CheckCircle, null, tint = AppTheme.extendedColors.success)
                    check.required -> Icon(Icons.Filled.Error, null, tint = AppTheme.colors.error)
                    else -> Icon(Icons.Filled.Info, null, tint = AppTheme.extendedColors.warning)
                }
                Spacer(Modifier.width(AppSpacing.md))
                Text(check.title, style = AppTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (check.required && !check.ok) {
                    Text("required", style = AppTheme.typography.labelSmall, color = AppTheme.colors.error)
                }
            }
            Text(
                check.detail,
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.onSurfaceVariant,
                modifier = Modifier.padding(top = AppSpacing.xs),
            )
            if (!check.ok && actions.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    actions.forEach { TextButton(onClick = it.onClick) { Text(it.label) } }
                }
            }
        }
    }
}
