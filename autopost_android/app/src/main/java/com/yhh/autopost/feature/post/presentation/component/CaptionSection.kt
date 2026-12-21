package com.yhh.autopost.feature.post.presentation.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yhh.autopost.core.designsystem.component.card.AppSectionCard
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing

/** Caption + hashtags, with the hashtags shown as they will be posted. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaptionSection(
    caption: String,
    hashtags: String,
    tags: List<String>,
    enabled: Boolean,
    onCaptionChange: (String) -> Unit,
    onHashtagsChange: (String) -> Unit,
) {
    AppSectionCard(
        title = "Caption",
        trailing = {
            if (caption.isNotEmpty()) {
                Text("${caption.length}", style = AppTheme.typography.labelSmall, color = AppTheme.colors.onSurfaceVariant)
            }
        },
    ) {
        OutlinedTextField(
            value = caption,
            onValueChange = onCaptionChange,
            placeholder = { Text("Write a caption…") },
            enabled = enabled,
            minLines = 3,
            maxLines = 8,
            textStyle = AppTheme.typography.bodyMedium,
            shape = AppTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = hashtags,
            onValueChange = onHashtagsChange,
            placeholder = { Text("Hashtags: travel, nepal, food") },
            leadingIcon = { Icon(Icons.Outlined.Tag, null) },
            enabled = enabled,
            singleLine = true,
            textStyle = AppTheme.typography.bodyMedium,
            shape = AppTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        if (tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                tags.forEach { tag ->
                    Surface(color = AppTheme.colors.primaryContainer, shape = AppTheme.shapes.small) {
                        Text(
                            "#$tag",
                            style = AppTheme.typography.labelSmall,
                            color = AppTheme.colors.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xxs),
                        )
                    }
                }
            }
        }
        Text(
            "Used for every app, unless an app has its own (tap its settings icon below).",
            style = AppTheme.typography.bodySmall,
            color = AppTheme.colors.onSurfaceVariant,
        )
    }
}
