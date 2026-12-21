package com.yhh.autopost.feature.setup.presentation.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import com.yhh.autopost.core.designsystem.component.card.AppSectionCard
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.post.domain.entity.ConfigSource
import com.yhh.autopost.feature.post.domain.entity.PlatformConfigEntity

/**
 * platforms.json: the apps' button names and the settings in each Customize
 * popup. Make an editable copy, change it (on the phone or with adb), Reload.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlatformConfigCard(
    config: PlatformConfigEntity,
    onMakeEditable: () -> Unit,
    onReload: () -> Unit,
    onReset: () -> Unit,
    onCopyPath: () -> Unit,
) {
    val edited = config.source == ConfigSource.EDITED_COPY
    AppSectionCard(
        title = "App settings file",
        subtitle = "Button names and the Customize settings for each app. Change them here when an app renames a button.",
    ) {
        Text(
            if (edited) "Using your edited copy" else "Using the built-in file",
            style = AppTheme.typography.titleSmall,
        )
        config.error?.let {
            Surface(color = AppTheme.colors.errorContainer, shape = AppTheme.shapes.medium) {
                Text(
                    it,
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.onErrorContainer,
                    modifier = Modifier.padding(AppSpacing.md),
                )
            }
        }
        if (edited || config.error != null) {
            Surface(color = AppTheme.colors.surfaceVariant, shape = AppTheme.shapes.medium) {
                Text(
                    "adb pull ${config.editablePath}\nadb push platforms.json ${config.editablePath}",
                    style = AppTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(AppSpacing.md),
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            if (edited) {
                FilledTonalButton(onClick = onReload) { Text("Reload") }
                OutlinedButton(onClick = onCopyPath) { Text("Copy path") }
                TextButton(onClick = onReset) { Text("Use built-in") }
            } else if (config.error != null) {
                // The copy exists but has a mistake: fix it and Reload, or throw it away.
                FilledTonalButton(onClick = onReload) { Text("Reload") }
                TextButton(onClick = onReset) { Text("Delete broken copy") }
            } else {
                FilledTonalButton(onClick = onMakeEditable) { Text("Make editable copy") }
            }
        }
    }
}
