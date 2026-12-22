package com.yhh.autopost.feature.post.presentation.screen

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yhh.autopost.core.designsystem.component.loading.LocalPopupLoading
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.media.domain.entity.DeviceMediaEntity
import com.yhh.autopost.feature.media.presentation.component.MediaGallerySheet
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.presentation.component.CaptionSection
import com.yhh.autopost.feature.post.presentation.component.LastRunBanner
import com.yhh.autopost.feature.post.presentation.component.MediaSection
import com.yhh.autopost.feature.post.presentation.component.ModeSelector
import com.yhh.autopost.feature.post.presentation.component.PlatformCustomizeSheet
import com.yhh.autopost.feature.post.presentation.component.PlatformList
import com.yhh.autopost.feature.post.presentation.component.StartProblemDialog
import com.yhh.autopost.feature.post.presentation.component.toLoadingData
import com.yhh.autopost.feature.post.presentation.viewmodel.PostUiState
import com.yhh.autopost.feature.post.presentation.viewmodel.PostViewModel

/** Gets the ViewModel and its state, handles one-time things, then draws [PostContent]. */
@Composable
fun PostScreen(
    onOpenSettings: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenRun: (String) -> Unit,
    viewModel: PostViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val loader = LocalPopupLoading.current

    // One-time message: show it, then tell the ViewModel it was shown.
    uiState.userMessage?.let { message ->
        LaunchedEffect(message) {
            snackbar.showSnackbar(message)
            viewModel.userMessageShown()
        }
    }
    // Back from Android's Settings or from installing an app: check again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    // The popup loader follows the run (hamropoints: showPopupLoading / hidePopupLoading).
    LaunchedEffect(uiState.run) {
        if (uiState.run.isRunning) {
            loader.showPopupLoading(uiState.run.toLoadingData(onStop = viewModel::onStop))
        } else {
            loader.hidePopupLoading()
        }
    }

    PostContent(
        state = uiState,
        snackbar = snackbar,
        actions = PostActions(
            onOpenSettings = onOpenSettings,
            onOpenSetup = onOpenSetup,
            onOpenRun = onOpenRun,
            onClearForm = viewModel::onClearForm,
            onMediaChosen = viewModel::onMediaChosen,
            onMediaPicked = viewModel::onMediaPicked,
            onMediaRemove = viewModel::onMediaRemove,
            onMediaMove = viewModel::onMediaMove,
            onCaptionChange = viewModel::onCaptionChange,
            onHashtagsChange = viewModel::onHashtagsChange,
            onPlatformToggle = viewModel::onPlatformToggle,
            onOptionChange = viewModel::onOptionChange,
            onCaptionOverrideChange = viewModel::onCaptionOverrideChange,
            onResetPlatform = viewModel::onResetPlatform,
            onLiveChange = viewModel::onLiveChange,
            onStart = viewModel::onStart,
            onConfirmLive = viewModel::onConfirmLive,
            onNewRun = viewModel::onNewRun,
            onStartProblemClosed = viewModel::startProblemClosed,
        ),
    )
}

/** Everything the screen can ask for, so [PostContent] doesn't need the ViewModel. */
data class PostActions(
    val onOpenSettings: () -> Unit,
    val onOpenSetup: () -> Unit,
    val onOpenRun: (String) -> Unit,
    val onClearForm: () -> Unit,
    val onMediaChosen: (List<DeviceMediaEntity>) -> Unit,
    val onMediaPicked: (List<String>) -> Unit,
    val onMediaRemove: (String) -> Unit,
    val onMediaMove: (String, Int) -> Unit,
    val onCaptionChange: (String) -> Unit,
    val onHashtagsChange: (String) -> Unit,
    val onPlatformToggle: (PlatformId) -> Unit,
    val onOptionChange: (PlatformId, String, String?) -> Unit,
    val onCaptionOverrideChange: (PlatformId, String) -> Unit,
    val onResetPlatform: (PlatformId) -> Unit,
    val onLiveChange: (Boolean) -> Unit,
    val onStart: () -> Unit,
    val onConfirmLive: (Boolean) -> Unit,
    val onNewRun: () -> Unit,
    val onStartProblemClosed: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostContent(state: PostUiState, snackbar: SnackbarHostState, actions: PostActions) {
    var showGallery by rememberSaveable { mutableStateOf(false) }
    var customizing by rememberSaveable { mutableStateOf<PlatformId?>(null) }
    // "Files": Android's own picker, for anything the grid doesn't show. Photos and videos, several at once.
    val pickFiles = rememberLauncherForActivityResult(
        // Android's picker needs a limit of at least 2; a lower app limit is applied after picking.
        ActivityResultContracts.PickMultipleVisualMedia(state.maxMedia.coerceAtLeast(2)),
    ) { uris -> if (uris.isNotEmpty()) actions.onMediaPicked(uris.map { it.toString() }) }
    val editable = !state.run.isRunning

    // Tapping Start / Post asks Android's own "Allow notifications?" first (once),
    // so progress shows while the other apps are in front. Either answer goes on.
    val context = LocalContext.current
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        actions.onStart()
    }
    val onStart = {
        val needsAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifications &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsAsk) {
            askedNotifications = true
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            actions.onStart()
        }
    }

    Scaffold(
        containerColor = AppTheme.colors.background,
        topBar = {
            PostTopBar(
                canClear = state.hasInput && editable,
                onClear = actions.onClearForm,
                onOpenSettings = actions.onOpenSettings,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.lg)
                .padding(top = AppSpacing.xs, bottom = AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            if (!state.accessibilityOn) AccessibilityBanner(actions.onOpenSetup)

            if (state.run.isFinished) {
                LastRunBanner(
                    run = state.run,
                    onDetails = state.lastRunId?.let { id -> { actions.onOpenRun(id) } },
                    onDismiss = actions.onNewRun,
                )
            }

            MediaSection(
                media = state.media,
                enabled = editable,
                onAdd = { showGallery = true },
                onRemove = actions.onMediaRemove,
                onMove = actions.onMediaMove,
                maxItems = state.maxMedia,
            )
            CaptionSection(
                caption = state.caption,
                hashtags = state.hashtags,
                tags = state.hashtagList,
                enabled = editable,
                onCaptionChange = actions.onCaptionChange,
                onHashtagsChange = actions.onHashtagsChange,
            )
            PlatformList(
                selected = state.platforms,
                summaryOf = state::customizationSummary,
                mediaProblemOf = state::mediaProblem,
                notInstalled = state.notInstalled,
                enabled = editable,
                onToggle = actions.onPlatformToggle,
                onCustomize = { customizing = it },
            )
            ModeSelector(live = state.live, enabled = editable, onLiveChange = actions.onLiveChange)
            // At the end of the form, not stuck to the screen: you reach it after filling everything in.
            StartButton(state, onStart)
        }
    }

    if (showGallery) {
        MediaGallerySheet(
            initial = state.media,
            maxItems = state.maxMedia,
            limitNote = state.mediaLimitNote,
            onDone = {
                actions.onMediaChosen(it)
                showGallery = false
            },
            onBrowseFiles = {
                showGallery = false
                pickFiles.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onDismiss = { showGallery = false },
        )
    }

    customizing?.let { platform ->
        PlatformCustomizeSheet(
            platform = platform,
            options = state.config.platform(platform)?.options.orEmpty(),
            values = state.activeOptions(platform),
            captionOverride = state.captionOverrides[platform].orEmpty(),
            mainCaption = state.caption,
            onOptionChange = { id, value -> actions.onOptionChange(platform, id, value) },
            onCaptionChange = { actions.onCaptionOverrideChange(platform, it) },
            onReset = { actions.onResetPlatform(platform) },
            onDismiss = { customizing = null },
        )
    }

    state.startProblem?.let { problem ->
        StartProblemDialog(problem, onClose = actions.onStartProblemClosed, onOpenSetup = actions.onOpenSetup)
    }

    if (state.confirmLive) {
        AlertDialog(
            onDismissRequest = { actions.onConfirmLive(false) },
            icon = { Icon(Icons.AutoMirrored.Outlined.Send, null) },
            title = { Text("Really post?") },
            text = {
                Text(
                    "This publicly posts ${state.mediaSummary} to " +
                        state.usablePlatforms.joinToString { it.label } + ".",
                )
            },
            confirmButton = { Button(onClick = { actions.onConfirmLive(true) }) { Text("Post") } },
            dismissButton = { TextButton(onClick = { actions.onConfirmLive(false) }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostTopBar(canClear: Boolean, onClear: () -> Unit, onOpenSettings: () -> Unit) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = AppTheme.colors.background),
        navigationIcon = {
            IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
        },
        title = { Text("New post", style = AppTheme.typography.titleLarge) },
        actions = {
            // Empties the form for the next post. Ticked apps and their settings stay.
            if (canClear) TextButton(onClick = onClear) { Text("Clear") }
        },
    )
}

@Composable
private fun AccessibilityBanner(onOpenSetup: () -> Unit) {
    Surface(color = AppTheme.colors.errorContainer, shape = AppTheme.shapes.large) {
        Row(
            Modifier.padding(start = AppSpacing.md, top = AppSpacing.xs, bottom = AppSpacing.xs, end = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.TouchApp, null, Modifier.size(20.dp), tint = AppTheme.colors.error)
            Spacer(Modifier.width(AppSpacing.sm))
            Column(Modifier.weight(1f)) {
                Text("Accessibility is off", style = AppTheme.typography.titleSmall)
                Text("Needed to tap and type in the other apps.", style = AppTheme.typography.bodySmall)
            }
            TextButton(onClick = onOpenSetup) { Text("Fix") }
        }
    }
}

/** The Start / Post button, as the last thing in the form. */
@Composable
private fun StartButton(state: PostUiState, onStart: () -> Unit) {
    val apps = state.usablePlatforms.size
    val label = when {
        state.run.isRunning -> "Running…"
        state.media.isEmpty() -> "Add photos or videos first"
        state.platforms.isEmpty() -> "Tick at least one app"
        apps == 0 -> "No ticked app can take these"
        state.live -> "Post to $apps app${if (apps == 1) "" else "s"}"
        else -> "Start dry run · $apps app${if (apps == 1) "" else "s"}"
    }
    Button(
        onClick = onStart,
        enabled = state.canStart,
        shape = AppTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.xs).height(52.dp),
    ) {
        Icon(if (state.live) Icons.AutoMirrored.Outlined.Send else Icons.Outlined.PlayArrow, null, Modifier.size(20.dp))
        Spacer(Modifier.width(AppSpacing.sm))
        Text(label, style = AppTheme.typography.labelLarge)
    }
}
