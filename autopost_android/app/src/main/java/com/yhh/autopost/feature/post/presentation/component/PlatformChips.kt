package com.yhh.autopost.feature.post.presentation.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.post.domain.entity.PlatformId

@Composable
fun PlatformChips(selected: Set<PlatformId>, enabled: Boolean, onToggle: (PlatformId) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        PlatformId.entries.forEach { id ->
            FilterChip(
                selected = id in selected,
                onClick = { onToggle(id) },
                label = { Text(id.label) },
                enabled = enabled,
            )
        }
    }
}
