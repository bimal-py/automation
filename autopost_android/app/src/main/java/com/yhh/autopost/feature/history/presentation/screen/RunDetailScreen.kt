package com.yhh.autopost.feature.history.presentation.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yhh.autopost.core.designsystem.component.card.AppSectionCard
import com.yhh.autopost.core.designsystem.component.media.ScreenshotThumb
import com.yhh.autopost.core.designsystem.component.media.MediaThumbnail
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.history.domain.entity.RunRecordEntity
import com.yhh.autopost.feature.history.presentation.component.RunResultRow
import com.yhh.autopost.feature.history.presentation.component.ScreenshotViewer
import com.yhh.autopost.feature.history.presentation.component.formatSeconds
import com.yhh.autopost.feature.history.presentation.component.outcomeStyle
import com.yhh.autopost.feature.history.presentation.viewmodel.RunDetailUiState
import com.yhh.autopost.feature.history.presentation.viewmodel.RunDetailViewModel
import com.yhh.autopost.feature.post.domain.entity.PostStepEntity
import com.yhh.autopost.feature.post.domain.entity.StepLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One run: what happened in each app, screenshots, the settings used, and the full log. */
@Composable
fun RunDetailScreen(onBack: () -> Unit, onOpenPost: () -> Unit, viewModel: RunDetailViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    if (uiState.close) {
        LaunchedEffect(Unit) {
            viewModel.closeHandled()
            onBack()
        }
    }
    if (uiState.openPost) {
        LaunchedEffect(Unit) {
            viewModel.openPostHandled()
            onOpenPost()
        }
    }
    RunDetailContent(
        state = uiState,
        onBack = onBack,
        onToggleImportant = viewModel::onToggleImportant,
        onAskDelete = viewModel::onAskDelete,
        onConfirmDelete = viewModel::onConfirmDelete,
        onPostAgain = viewModel::onPostAgain,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RunDetailContent(
    state: RunDetailUiState,
    onBack: () -> Unit,
    onToggleImportant: () -> Unit,
    onAskDelete: () -> Unit,
    onConfirmDelete: (Boolean) -> Unit,
    onPostAgain: () -> Unit,
) {
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    val record = state.record

    Scaffold(
        containerColor = AppTheme.colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AppTheme.colors.background),
                title = { Text("Run details", style = AppTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (record != null) IconButton(onClick = onAskDelete) { Icon(Icons.Outlined.DeleteOutline, "Delete this run") }
                },
            )
        },
        bottomBar = {
            if (record != null) {
                Surface(color = AppTheme.colors.surface, shadowElevation = 12.dp) {
                    Button(
                        onClick = onPostAgain,
                        shape = AppTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md)
                            .height(52.dp),
                    ) {
                        Icon(Icons.Outlined.Replay, null)
                        Spacer(Modifier.width(AppSpacing.sm))
                        Text("Post again with these settings")
                    }
                }
            }
        },
    ) { padding ->
        when {
            state.isLoading -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            record == null -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
                Text("This run was deleted.", color = AppTheme.colors.onSurfaceVariant)
            }
            else -> Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
            ) {
                SummaryHeader(record)
                ResultsSection(record, onViewScreenshot = { viewing = it })
                PostedSection(record)
                LogSection(record, state.importantOnly, onToggleImportant)
                FilesSection(record)
                Spacer(Modifier.height(AppSpacing.sm))
            }
        }
    }

    viewing?.let { ScreenshotViewer(it, onClose = { viewing = null }) }

    if (state.confirmDelete) {
        AlertDialog(
            onDismissRequest = { onConfirmDelete(false) },
            title = { Text("Delete this run?") },
            text = { Text("Its log and screenshots are deleted from the phone. A post already on the apps is not affected.") },
            confirmButton = { Button(onClick = { onConfirmDelete(true) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { onConfirmDelete(false) }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SummaryHeader(record: RunRecordEntity) {
    val style = record.outcomeStyle()
    Surface(color = style.color.copy(alpha = 0.12f), shape = AppTheme.shapes.extraLarge) {
        Row(Modifier.fillMaxWidth().padding(AppSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(style.color.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(style.icon, null, tint = style.color)
            }
            Spacer(Modifier.width(AppSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(style.label, style = AppTheme.typography.titleLarge)
                Text(
                    listOfNotNull(
                        DATE_TIME.format(Date(record.startedAt)),
                        if (record.live) "Live" else "Dry run",
                        record.durationSeconds?.let(::formatSeconds),
                    ).joinToString(" · "),
                    style = AppTheme.typography.bodySmall,
                    color = AppTheme.colors.onSurfaceVariant,
                )
                record.error?.let {
                    Text(it, style = AppTheme.typography.bodySmall, color = AppTheme.colors.error, modifier = Modifier.padding(top = AppSpacing.xs))
                }
            }
        }
    }
}

@Composable
private fun ResultsSection(record: RunRecordEntity, onViewScreenshot: (String) -> Unit) {
    AppSectionCard(title = "Apps", subtitle = "What happened in each app. Tap a screenshot to see it full size.") {
        if (record.results.isEmpty()) {
            Text("No app was reached in this run.", style = AppTheme.typography.bodyMedium, color = AppTheme.colors.onSurfaceVariant)
        }
        Column {
            record.results.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = AppTheme.colors.outlineVariant)
                RunResultRow(r, record.settings[r.platform].orEmpty())
            }
        }
        val shots = record.results.mapNotNull { r -> r.screenshotPath?.let { r.platform.label to it } }
        if (shots.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                shots.forEach { (label, path) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onViewScreenshot(path) }) {
                            ScreenshotThumb(path, Modifier.height(200.dp))
                        }
                        Text(label, style = AppTheme.typography.labelSmall, color = AppTheme.colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun PostedSection(record: RunRecordEntity) {
    AppSectionCard(title = "What was posted") {
        Text(record.mediaTitle, style = AppTheme.typography.titleSmall)
        if (record.media.isNotEmpty()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
                record.media.forEach { item ->
                    MediaThumbnail(
                        item.uri,
                        Modifier.size(width = 48.dp, height = 64.dp).clip(RoundedCornerShape(8.dp)),
                        sizePx = 256,
                    )
                }
            }
        }
        Text(
            record.caption.ifBlank { "(no caption)" },
            style = AppTheme.typography.bodyMedium,
            color = if (record.caption.isBlank()) AppTheme.colors.onSurfaceVariant else AppTheme.colors.onSurface,
        )
        if (record.hashtags.isNotEmpty()) {
            Text(record.hashtags.joinToString(" ") { "#$it" }, style = AppTheme.typography.bodySmall, color = AppTheme.colors.primary)
        }
        record.captionOverrides.filterValues { it.isNotBlank() }.forEach { (platform, text) ->
            Text("${platform.label}'s own caption: $text", style = AppTheme.typography.bodySmall, color = AppTheme.colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun LogSection(record: RunRecordEntity, importantOnly: Boolean, onToggleImportant: () -> Unit) {
    val context = LocalContext.current
    val steps = if (importantOnly) record.steps.filter { it.level != StepLevel.INFO } else record.steps
    AppSectionCard(
        title = "Activity log",
        subtitle = "${record.steps.size} lines",
        trailing = {
            IconButton(onClick = { context.copyText(record.steps.joinToString("\n") { it.line() }) }) {
                Icon(Icons.Outlined.ContentCopy, "Copy the whole log")
            }
        },
    ) {
        FilterChip(selected = importantOnly, onClick = onToggleImportant, label = { Text("Only important lines") })
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            steps.forEach { LogLine(it) }
        }
    }
}

@Composable
private fun LogLine(step: PostStepEntity) {
    val color: Color = when (step.level) {
        StepLevel.OK -> AppTheme.extendedColors.success
        StepLevel.WARN -> AppTheme.extendedColors.warning
        StepLevel.FAIL -> AppTheme.colors.error
        StepLevel.STEP -> AppTheme.colors.primary
        StepLevel.INFO -> AppTheme.colors.onSurfaceVariant
    }
    Row {
        Text(TIME.format(Date(step.timeMillis)), style = AppTheme.typography.labelSmall, color = AppTheme.colors.onSurfaceVariant, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.width(AppSpacing.sm))
        Text(step.level.symbol, style = AppTheme.typography.labelSmall, color = color, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.width(AppSpacing.sm))
        Text(
            (step.platform?.let { "${it.label}: " }.orEmpty()) + step.text,
            style = AppTheme.typography.bodySmall,
            color = if (step.level == StepLevel.INFO) AppTheme.colors.onSurfaceVariant else AppTheme.colors.onSurface,
        )
    }
}

@Composable
private fun FilesSection(record: RunRecordEntity) {
    val context = LocalContext.current
    AppSectionCard(
        title = "Files",
        subtitle = "Log, screenshots and screen lists (for fixing button names) are in this folder.",
        trailing = {
            IconButton(onClick = { context.copyText(record.folder) }) { Icon(Icons.Outlined.ContentCopy, "Copy folder path") }
        },
    ) {
        Text("adb pull ${record.folder}", style = AppTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
    }
}

private fun PostStepEntity.line() =
    "${TIME.format(Date(timeMillis))} ${level.symbol} ${platform?.let { "[${it.key}] " }.orEmpty()}$text"

private fun Context.copyText(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("AutoPost", text))
}

private val TIME = SimpleDateFormat("HH:mm:ss", Locale.US)
private val DATE_TIME = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())
