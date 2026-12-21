package com.yhh.autopost.feature.post.presentation.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yhh.autopost.core.designsystem.component.card.AppSectionCard
import com.yhh.autopost.core.designsystem.theme.AppTheme

/** Dry run (stops before Post) or Live (really posts), with one line on what it does. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModeSelector(live: Boolean, enabled: Boolean, onLiveChange: (Boolean) -> Unit) {
    AppSectionCard(title = "Mode") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !live,
                onClick = { onLiveChange(false) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                icon = { Icon(Icons.Outlined.Science, null, Modifier.size(16.dp)) },
            ) { Text("Dry run", style = AppTheme.typography.labelLarge) }
            SegmentedButton(
                selected = live,
                onClick = { onLiveChange(true) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                icon = { Icon(Icons.Outlined.Public, null, Modifier.size(16.dp)) },
            ) { Text("Live", style = AppTheme.typography.labelLarge) }
        }
        Text(
            if (live) {
                "Taps the final Post / Share button. Posts are public right away."
            } else {
                "Goes up to the Post button, takes a screenshot and stops. Nothing is posted."
            },
            style = AppTheme.typography.bodySmall,
            color = if (live) AppTheme.extendedColors.warning else AppTheme.colors.onSurfaceVariant,
        )
    }
}
