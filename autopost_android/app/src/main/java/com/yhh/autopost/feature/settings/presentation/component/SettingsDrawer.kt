package com.yhh.autopost.feature.settings.presentation.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.settings.domain.entity.ThemeMode
import com.yhh.autopost.feature.settings.presentation.viewmodel.SettingsUiState
import com.yhh.autopost.feature.settings.presentation.viewmodel.SettingsViewModel

/** The side drawer opened from the gear next to "New post". */
@Composable
fun SettingsDrawer(onClose: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsDrawerContent(
        state = state,
        onClose = onClose,
        onThemeModeChange = viewModel::onThemeModeChange,
        onWallpaperColorsChange = viewModel::onWallpaperColorsChange,
    )
}

private data class ThemeChoice(val mode: ThemeMode, val label: String, val icon: ImageVector)

private val THEME_CHOICES = listOf(
    ThemeChoice(ThemeMode.SYSTEM, "System", Icons.Outlined.BrightnessAuto),
    ThemeChoice(ThemeMode.LIGHT, "Light", Icons.Outlined.LightMode),
    ThemeChoice(ThemeMode.DARK, "Dark", Icons.Outlined.DarkMode),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsDrawerContent(
    state: SettingsUiState,
    onClose: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onWallpaperColorsChange: (Boolean) -> Unit,
) {
    ModalDrawerSheet(drawerContainerColor = AppTheme.colors.surface) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(
                Modifier.fillMaxWidth().padding(start = AppSpacing.xl, end = AppSpacing.sm, top = AppSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Settings", style = AppTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = "Close") }
            }

            SectionLabel("Appearance")
            Column(Modifier.padding(horizontal = AppSpacing.xl)) {
                Text("Theme", style = AppTheme.typography.titleSmall)
                Spacer(Modifier.height(AppSpacing.sm))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    THEME_CHOICES.forEachIndexed { index, choice ->
                        SegmentedButton(
                            selected = state.settings.themeMode == choice.mode,
                            onClick = { onThemeModeChange(choice.mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, THEME_CHOICES.size),
                            icon = { Icon(choice.icon, null, Modifier.size(16.dp)) },
                        ) { Text(choice.label, style = AppTheme.typography.labelLarge) }
                    }
                }
                Spacer(Modifier.height(AppSpacing.xs))
                Text(
                    "System follows the phone's dark mode.",
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.onSurfaceVariant,
                )
            }
            if (state.wallpaperColorsAvailable) {
                Spacer(Modifier.height(AppSpacing.sm))
                ListItem(
                    headlineContent = { Text("Wallpaper colours") },
                    supportingContent = { Text("Use your wallpaper's colours instead of burgundy") },
                    leadingContent = { Icon(Icons.Outlined.Palette, null) },
                    trailingContent = {
                        Switch(checked = state.settings.wallpaperColors, onCheckedChange = onWallpaperColorsChange)
                    },
                    colors = ListItemDefaults.colors(containerColor = AppTheme.colors.surface),
                    modifier = Modifier.padding(horizontal = AppSpacing.sm),
                )
            }

            HorizontalDivider(Modifier.padding(horizontal = AppSpacing.xl, vertical = AppSpacing.md))
            SectionLabel("About")
            ListItem(
                headlineContent = { Text("AutoPost") },
                supportingContent = { Text("Version ${appVersion()}") },
                leadingContent = { Icon(Icons.Outlined.Info, null) },
                colors = ListItemDefaults.colors(containerColor = AppTheme.colors.surface),
                modifier = Modifier.padding(horizontal = AppSpacing.sm),
            )
            Spacer(Modifier.height(AppSpacing.lg))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = AppTheme.typography.labelLarge,
        color = AppTheme.colors.primary,
        modifier = Modifier.padding(start = AppSpacing.xl, top = AppSpacing.lg, bottom = AppSpacing.sm),
    )
}

/** "1.0", read from the installed app. */
@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty()
    }
}
