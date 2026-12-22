package com.yhh.autopost.feature.media.presentation.component

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yhh.autopost.core.designsystem.component.media.MediaThumbnail
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.media.domain.entity.DeviceMediaEntity
import com.yhh.autopost.feature.media.domain.entity.MediaAccess
import com.yhh.autopost.feature.media.presentation.util.formatDuration
import com.yhh.autopost.feature.media.presentation.util.mediaPermissions
import com.yhh.autopost.feature.media.presentation.viewmodel.MediaFilter
import com.yhh.autopost.feature.media.presentation.viewmodel.MediaGalleryUiState
import com.yhh.autopost.feature.media.presentation.viewmodel.MediaGalleryViewModel

/**
 * "Choose photos & videos": a grid of what is already on the phone. Tap items
 * in the order they should be posted (the number shows it), then Done.
 * Chosen files are posted as they are, without a copy. "Files" opens Android's
 * own picker for anything else (those files are copied once).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaGallerySheet(
    initial: List<DeviceMediaEntity>,
    maxItems: Int,
    /** Why [maxItems] is lower than usual ("Instagram takes at most 20 in one post"), or null. */
    limitNote: String? = null,
    onDone: (List<DeviceMediaEntity>) -> Unit,
    onBrowseFiles: () -> Unit,
    onDismiss: () -> Unit,
    viewModel: MediaGalleryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askAccess = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refresh()
    }
    LaunchedEffect(Unit) { viewModel.refresh() }
    // Back from Android's Settings: access may have changed there.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    // The selection, in tap order. Starts with what the Post screen already has.
    val selection = remember { mutableStateListOf<DeviceMediaEntity>().apply { addAll(initial) } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppTheme.colors.background,
    ) {
        Column(Modifier.fillMaxHeight(0.94f)) {
            Row(
                Modifier.fillMaxWidth().padding(start = AppSpacing.lg, end = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Photos & videos", style = AppTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onBrowseFiles) {
                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(AppSpacing.xs))
                    Text("Files")
                }
            }
            if (state.access != MediaAccess.NONE) {
                Row(
                    Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    MediaFilter.entries.forEach { f ->
                        FilterChip(
                            selected = state.filter == f,
                            onClick = { viewModel.onFilterChange(f) },
                            label = { Text(f.label) },
                        )
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                GalleryBody(
                    state = state,
                    selection = selection,
                    onToggle = { item -> selection.toggle(item, maxItems) },
                    onAskAccess = { askAccess.launch(mediaPermissions()) },
                    onOpenSettings = { context.openAppSettings() },
                )
            }
            HorizontalDivider(color = AppTheme.colors.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when {
                        selection.isEmpty() -> "Tap items in the order to post them"
                        selection.size >= maxItems -> "${selection.size} selected, the most allowed" +
                            (limitNote?.let { " ($it)" } ?: "")
                        else -> "${selection.size} selected"
                    },
                    style = AppTheme.typography.bodyMedium,
                    color = AppTheme.colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (selection.isNotEmpty()) {
                    TextButton(onClick = { selection.clear() }) { Text("Clear") }
                }
                Button(onClick = { onDone(selection.toList()) }) { Text("Done") }
            }
        }
    }
}

private fun SnapshotStateList<DeviceMediaEntity>.toggle(item: DeviceMediaEntity, max: Int) {
    val at = indexOfFirst { it.uri == item.uri }
    when {
        at >= 0 -> removeAt(at)
        size < max -> add(item)
    }
}

@Composable
private fun GalleryBody(
    state: MediaGalleryUiState,
    selection: List<DeviceMediaEntity>,
    onToggle: (DeviceMediaEntity) -> Unit,
    onAskAccess: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    when {
        state.access == MediaAccess.NONE && !state.isLoading -> AccessPrompt(onAskAccess, onOpenSettings)
        state.isLoading && state.items.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
            CircularProgressIndicator()
        }
        state.error != null -> Message(state.error)
        state.shown.isEmpty() -> Message(
            when (state.filter) {
                MediaFilter.ALL -> "Nothing on this phone yet. Take a photo or video, or use Files."
                MediaFilter.VIDEOS -> "No videos here."
                MediaFilter.PHOTOS -> "No photos here."
            },
        )
        else -> Column {
            if (state.access == MediaAccess.PARTIAL) {
                Surface(
                    color = AppTheme.extendedColors.infoContainer,
                    shape = AppTheme.shapes.medium,
                    modifier = Modifier.padding(horizontal = AppSpacing.lg).padding(bottom = AppSpacing.sm),
                ) {
                    Row(Modifier.padding(start = AppSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Showing only the items you allowed.",
                            style = AppTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onAskAccess) { Text("Allow more") }
                    }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.lg),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                items(state.shown, key = { it.uri }) { item ->
                    val position = selection.indexOfFirst { it.uri == item.uri }
                    MediaTile(item, number = if (position >= 0) position + 1 else null, onClick = { onToggle(item) })
                }
            }
        }
    }
}

/** One grid square. [number]: its place in the selection, or null when not chosen. */
@Composable
private fun MediaTile(item: DeviceMediaEntity, number: Int?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .then(if (number != null) Modifier.border(BorderStroke(3.dp, AppTheme.colors.primary), shape) else Modifier)
            .clickable(onClick = onClick),
    ) {
        MediaThumbnail(item.uri, Modifier.fillMaxSize())
        if (number != null) Box(Modifier.fillMaxSize().background(AppTheme.colors.primary.copy(alpha = 0.18f)))
        if (item.isVideo && item.durationMs > 0) {
            Text(
                formatDuration(item.durationMs),
                style = AppTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        // Selection circle: empty when not chosen, its number when chosen.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .size(22.dp)
                .background(
                    if (number != null) AppTheme.colors.primary else Color.Black.copy(alpha = 0.25f),
                    CircleShape,
                )
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (number != null) Text("$number", style = AppTheme.typography.labelSmall, color = Color.White)
        }
    }
}

@Composable
private fun AccessPrompt(onAskAccess: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(AppSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        Box(
            Modifier.size(64.dp).background(AppTheme.colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(30.dp), tint = AppTheme.colors.primary)
        }
        Text("Let AutoPost see your photos and videos", style = AppTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            "Then you can pick straight from your gallery, and the files are posted as they are: no second copy.",
            style = AppTheme.typography.bodyMedium,
            color = AppTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onAskAccess, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Allow access") }
        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Open app settings")
        }
        Text(
            "If Android doesn't ask again, allow 'Photos and videos' in app settings.",
            style = AppTheme.typography.bodySmall,
            color = AppTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxWidth().padding(AppSpacing.xxl), Alignment.Center) {
        Text(text, style = AppTheme.typography.bodyMedium, color = AppTheme.colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

private fun Context.openAppSettings() {
    runCatching {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
