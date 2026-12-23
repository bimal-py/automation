package com.yhh.autopost.feature.post.presentation.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.post.domain.entity.OptionType
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PlatformOptionEntity

/**
 * One app's own settings. The list comes from platforms.json, so a setting
 * added to that file shows up here without changing the app.
 *
 * "Default" means AutoPost doesn't touch it; On / Off / a choice is set on
 * the app's post screen right before Post (in dry runs too).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlatformCustomizeSheet(
    platform: PlatformId,
    options: List<PlatformOptionEntity>,
    values: Map<String, String>,
    captionOverride: String,
    mainCaption: String,
    onOptionChange: (optionId: String, value: String?) -> Unit,
    onCaptionChange: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppTheme.colors.background,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlatformBadge(platform, size = 44.dp)
                Spacer(Modifier.width(AppSpacing.md))
                Column(Modifier.weight(1f)) {
                    Text("${platform.label} settings", style = AppTheme.typography.titleLarge)
                    Text(
                        "Set on ${platform.label}'s post screen, just before Post.",
                        style = AppTheme.typography.bodySmall,
                        color = AppTheme.colors.onSurfaceVariant,
                    )
                }
            }

            SheetBlock("Caption for ${platform.label}") {
                OutlinedTextField(
                    value = captionOverride,
                    onValueChange = onCaptionChange,
                    placeholder = {
                        Text(mainCaption.ifBlank { "Same as the main caption" }, maxLines = 2)
                    },
                    minLines = 2,
                    maxLines = 6,
                    shape = AppTheme.shapes.large,
                    supportingText = { Text("Leave empty to use the main caption. Hashtags are still added.") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            SheetBlock("On ${platform.label}'s post screen") {
                if (options.isEmpty()) {
                    Text(
                        "No settings for ${platform.label} yet. Add them to platforms.json (Setup > App settings file).",
                        style = AppTheme.typography.bodyMedium,
                        color = AppTheme.colors.onSurfaceVariant,
                    )
                }
                options.forEachIndexed { index, option ->
                    if (index > 0) HorizontalDivider(color = AppTheme.colors.outlineVariant)
                    OptionRow(option, values[option.id]) { onOptionChange(option.id, it) }
                }
            }

            Surface(color = AppTheme.extendedColors.infoContainer, shape = AppTheme.shapes.large) {
                Row(Modifier.padding(AppSpacing.md)) {
                    Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), tint = AppTheme.extendedColors.info)
                    Spacer(Modifier.width(AppSpacing.sm))
                    Text(
                        "AutoPost finds these by their names on ${platform.label}'s screen (English). " +
                            "Try a dry run first: if ${platform.label} words one differently, that app stops " +
                            "with a screenshot instead of posting without it.",
                        style = AppTheme.typography.bodySmall,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onReset) { Text("Reset") }
                Spacer(Modifier.weight(1f))
                Button(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("Done") }
            }
            Spacer(Modifier.height(AppSpacing.md))
        }
    }
}

@Composable
private fun SheetBlock(title: String, content: @Composable () -> Unit) {
    Surface(color = AppTheme.colors.surface, shape = AppTheme.shapes.extraLarge) {
        Column(Modifier.padding(AppSpacing.lg), verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            Text(title.uppercase(), style = AppTheme.typography.labelMedium, color = AppTheme.colors.primary)
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun OptionRow(option: PlatformOptionEntity, value: String?, onChange: (String?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Column {
            Text(option.label, style = AppTheme.typography.titleSmall)
            if (option.description.isNotBlank()) {
                Text(option.description, style = AppTheme.typography.bodySmall, color = AppTheme.colors.onSurfaceVariant)
            }
        }
        when (option.type) {
            OptionType.SWITCH -> {
                val choices = listOf(null to "Default", PlatformOptionEntity.ON to "On", PlatformOptionEntity.OFF to "Off")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    choices.forEachIndexed { i, (v, label) ->
                        SegmentedButton(
                            selected = value == v,
                            onClick = { onChange(v) },
                            shape = SegmentedButtonDefaults.itemShape(i, choices.size),
                        ) { Text(label) }
                    }
                }
            }
            OptionType.CHOICE -> FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                FilterChip(selected = value == null, onClick = { onChange(null) }, label = { Text("Default") })
                option.choices.forEach { c ->
                    FilterChip(selected = value == c.value, onClick = { onChange(c.value) }, label = { Text(c.label) })
                }
            }
            // Empty = Default (nothing set).
            OptionType.TEXT -> OutlinedTextField(
                value = value.orEmpty(),
                onValueChange = { onChange(it.ifBlank { null }) },
                placeholder = { Text("Default") },
                singleLine = true,
                shape = AppTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
