package com.yhh.autopost.feature.post.presentation.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yhh.autopost.core.designsystem.component.card.AppSectionCard
import com.yhh.autopost.core.designsystem.component.media.MediaThumbnail
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.media.domain.entity.DeviceMediaEntity
import com.yhh.autopost.feature.media.presentation.util.formatDuration
import com.yhh.autopost.feature.post.domain.entity.describeMedia
import com.yhh.autopost.feature.post.presentation.viewmodel.PostUiState

private val TILE = 84.dp

/**
 * "Photos & videos": the chosen items in posting order (a carousel's order),
 * each with its number. Tap an item to move it or take it out; "+" adds more.
 */
@Composable
fun MediaSection(
    media: List<DeviceMediaEntity>,
    enabled: Boolean,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onMove: (uri: String, by: Int) -> Unit,
    /** Most items allowed for the ticked apps: the + tile hides at this count. */
    maxItems: Int = PostUiState.MAX_MEDIA,
) {
    val photos = media.count { !it.isVideo }
    val videos = media.count { it.isVideo }
    AppSectionCard(
        title = "Photos & videos",
        subtitle = when {
            media.isEmpty() -> "From your gallery, posted as they are"
            media.size == 1 -> describeMedia(photos, videos)
            else -> "${describeMedia(photos, videos)} · posted in this order"
        },
        trailing = if (media.isNotEmpty()) {
            { TextButton(onClick = onAdd, enabled = enabled) { Text("Edit") } }
        } else {
            null
        },
    ) {
        if (media.isEmpty()) {
            EmptyMedia(enabled, onAdd)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                itemsIndexed(media, key = { _, item -> item.uri }) { index, item ->
                    MediaTile(
                        item = item,
                        number = index + 1,
                        showNumber = media.size > 1,
                        enabled = enabled,
                        canMoveEarlier = index > 0,
                        canMoveLater = index < media.lastIndex,
                        onRemove = { onRemove(item.uri) },
                        onMove = { by -> onMove(item.uri, by) },
                    )
                }
                if (media.size < maxItems) {
                    item { AddTile(enabled, onAdd) }
                }
            }
            if (media.any { it.fromPicker }) {
                Text(
                    "Items from Files are copied once to AutoPost's folder before posting.",
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EmptyMedia(enabled: Boolean, onAdd: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(AppTheme.shapes.medium)
            .dashedBorder(AppTheme.colors.primary.copy(alpha = 0.4f), 12.dp)
            .clickable(enabled = enabled, onClick = onAdd)
            .padding(horizontal = AppSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).background(AppTheme.colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.size(22.dp), tint = AppTheme.colors.primary)
        }
        Spacer(Modifier.width(AppSpacing.md))
        Column {
            Text("Add photos or videos", style = AppTheme.typography.titleSmall)
            Text(
                "One, or several for a carousel",
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MediaTile(
    item: DeviceMediaEntity,
    number: Int,
    showNumber: Boolean,
    enabled: Boolean,
    canMoveEarlier: Boolean,
    canMoveLater: Boolean,
    onRemove: () -> Unit,
    onMove: (Int) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .size(TILE)
                .clip(AppTheme.shapes.medium)
                .clickable(enabled = enabled) { menu = true },
        ) {
            MediaThumbnail(item.uri, Modifier.fillMaxSize(), sizePx = 256)
            if (showNumber) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(18.dp)
                        .background(AppTheme.colors.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$number", style = AppTheme.typography.labelSmall, color = AppTheme.colors.onPrimary)
                }
            }
            if (item.isVideo) {
                Row(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Videocam, null, Modifier.size(12.dp), tint = Color.White)
                    if (item.durationMs > 0) {
                        Spacer(Modifier.width(2.dp))
                        Text(formatDuration(item.durationMs), style = AppTheme.typography.labelSmall, color = Color.White)
                    }
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (canMoveEarlier) {
                DropdownMenuItem(
                    text = { Text("Move earlier") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) },
                    onClick = { menu = false; onMove(-1) },
                )
            }
            if (canMoveLater) {
                DropdownMenuItem(
                    text = { Text("Move later") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) },
                    onClick = { menu = false; onMove(1) },
                )
            }
            DropdownMenuItem(
                text = { Text("Remove") },
                leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                onClick = { menu = false; onRemove() },
            )
        }
    }
}

@Composable
private fun AddTile(enabled: Boolean, onAdd: () -> Unit) {
    Box(
        Modifier
            .size(TILE)
            .clip(AppTheme.shapes.medium)
            .dashedBorder(AppTheme.colors.outline, 12.dp)
            .clickable(enabled = enabled, onClick = onAdd),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Add, "Add more", tint = AppTheme.colors.onSurfaceVariant)
    }
}

/** A thin dashed rounded outline, drawn behind the content. */
private fun Modifier.dashedBorder(color: Color, radius: Dp): Modifier = drawBehind {
    drawRoundRect(
        color = color,
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
    )
}
