package com.yhh.autopost.core.designsystem.component.loading

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing

/**
 * hamropoints' `PopupLoadingCard`: a dimmed screen with a card in the middle.
 * On top of the spinner and message it lists each task and how far it got,
 * so you can see what is being worked on.
 */
@Composable
fun PopupLoadingCard(data: PopupLoadingData) {
    // Swallow taps and the back button while busy, like a modal barrier.
    BackHandler(enabled = true) {}
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppTheme.extendedColors.scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 2.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .padding(AppSpacing.xl)
                .widthIn(max = 420.dp)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(AppSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (data.progress != null) {
                    CircularProgressIndicator(progress = { data.progress.coerceIn(0f, 1f) })
                } else {
                    CircularProgressIndicator()
                }
                Spacer(Modifier.height(AppSpacing.lg))
                Text(
                    data.message,
                    style = AppTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                data.detail?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text(
                        it,
                        style = AppTheme.typography.bodySmall,
                        color = AppTheme.colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (data.tasks.isNotEmpty()) {
                    Spacer(Modifier.height(AppSpacing.lg))
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                        data.tasks.forEach { TaskRow(it) }
                    }
                }
                data.onCancel?.let { cancel ->
                    Spacer(Modifier.height(AppSpacing.lg))
                    OutlinedButton(onClick = cancel) { Text(data.cancelLabel) }
                }
            }
        }
    }
}

@Composable
private fun TaskRow(task: LoadingTask) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            when (task.status) {
                LoadingTaskStatus.RUNNING -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                LoadingTaskStatus.DONE -> Icon(Icons.Filled.CheckCircle, null, tint = AppTheme.extendedColors.success)
                LoadingTaskStatus.FAILED -> Icon(Icons.Filled.Error, null, tint = AppTheme.colors.error)
                LoadingTaskStatus.SKIPPED -> Icon(Icons.Filled.RemoveCircleOutline, null, tint = AppTheme.colors.onSurfaceVariant)
                LoadingTaskStatus.WAITING -> Icon(Icons.Outlined.Schedule, null, tint = AppTheme.colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(AppSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                task.label,
                style = AppTheme.typography.bodyMedium,
                fontWeight = if (task.status == LoadingTaskStatus.RUNNING) FontWeight.SemiBold else FontWeight.Normal,
            )
            task.note?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
