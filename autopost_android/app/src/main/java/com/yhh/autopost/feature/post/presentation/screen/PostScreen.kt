package com.yhh.autopost.feature.post.presentation.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yhh.autopost.core.designsystem.component.loading.LocalPopupLoading
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.presentation.component.PlatformChips
import com.yhh.autopost.feature.post.presentation.component.RunResultsCard
import com.yhh.autopost.feature.post.presentation.component.toLoadingData
import com.yhh.autopost.feature.post.presentation.viewmodel.PostUiState
import com.yhh.autopost.feature.post.presentation.viewmodel.PostViewModel
import com.yhh.autopost.core.notification.presentation.component.NotificationPermissionCard

/** Gets the ViewModel and its state, handles one-time things, then draws [PostContent]. */
@Composable
fun PostScreen(onOpenSetup: () -> Unit, viewModel: PostViewModel = hiltViewModel()) {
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
    if (uiState.openSetup) {
        LaunchedEffect(Unit) {
            viewModel.setupOpened()
            onOpenSetup()
        }
    }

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
            onOpenSetup = onOpenSetup,
            onVideoPicked = viewModel::onVideoPicked,
            onCaptionChange = viewModel::onCaptionChange,
            onHashtagsChange = viewModel::onHashtagsChange,
            onPlatformToggle = viewModel::onPlatformToggle,
            onLiveChange = viewModel::onLiveChange,
            onStart = viewModel::onStart,
            onConfirmLive = viewModel::onConfirmLive,
            onNewRun = viewModel::onNewRun,
        ),
    )
}

/** Everything the screen can ask for, so [PostContent] doesn't need the ViewModel. */
data class PostActions(
    val onOpenSetup: () -> Unit,
    val onVideoPicked: (String) -> Unit,
    val onCaptionChange: (String) -> Unit,
    val onHashtagsChange: (String) -> Unit,
    val onPlatformToggle: (PlatformId) -> Unit,
    val onLiveChange: (Boolean) -> Unit,
    val onStart: () -> Unit,
    val onConfirmLive: (Boolean) -> Unit,
    val onNewRun: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostContent(state: PostUiState, snackbar: SnackbarHostState, actions: PostActions) {
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { actions.onVideoPicked(it.toString()) }
    }
    val editable = !state.run.isRunning
    val spacing = AppTheme.spacing

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AutoPost") },
                actions = { IconButton(onClick = actions.onOpenSetup) { Icon(Icons.Filled.Settings, "Setup") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            if (!state.accessibilityOn) {
                Card(colors = CardDefaults.cardColors(containerColor = AppTheme.colors.errorContainer)) {
                    Column(Modifier.padding(spacing.lg)) {
                        Text("Accessibility is off", style = AppTheme.typography.titleSmall)
                        Text(
                            "AutoPost needs it to tap and type in TikTok, Instagram and Facebook.",
                            style = AppTheme.typography.bodySmall,
                        )
                        TextButton(onClick = actions.onOpenSetup) { Text("Open setup") }
                    }
                }
            }
            NotificationPermissionCard()

            if (state.run.isFinished) {
                RunResultsCard(state.run, onNewRun = actions.onNewRun)
            }

            // 1. Video
            OutlinedButton(
                onClick = { pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                enabled = editable,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.VideoLibrary, null)
                Spacer(Modifier.width(spacing.sm))
                Text(if (state.videoUri == null) "Pick a video" else state.videoName)
            }

            // 2. Caption + hashtags
            OutlinedTextField(
                value = state.caption,
                onValueChange = actions.onCaptionChange,
                label = { Text("Caption") },
                enabled = editable,
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.hashtags,
                onValueChange = actions.onHashtagsChange,
                label = { Text("Hashtags") },
                placeholder = { Text("travel, nepal, food") },
                enabled = editable,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // 3. Apps
            Text("Post to", style = AppTheme.typography.labelLarge)
            PlatformChips(state.platforms, editable, actions.onPlatformToggle)

            // 4. Dry run / live
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (state.live) "LIVE: really post" else "Dry run", style = AppTheme.typography.titleSmall)
                    Text(
                        if (state.live) {
                            "Taps the final Post / Share button. Posts are public."
                        } else {
                            "Goes all the way to the Post button, takes a screenshot, and stops."
                        },
                        style = AppTheme.typography.bodySmall,
                        color = AppTheme.colors.onSurfaceVariant,
                    )
                }
                Switch(checked = state.live, onCheckedChange = actions.onLiveChange, enabled = editable)
            }

            Button(onClick = actions.onStart, enabled = state.canStart, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.live) "Post now" else "Start dry run")
            }
        }
    }

    if (state.confirmLive) {
        AlertDialog(
            onDismissRequest = { actions.onConfirmLive(false) },
            title = { Text("Really post?") },
            text = {
                Text(
                    "This will publicly post the video to " +
                        state.platforms.sortedBy { it.ordinal }.joinToString { it.label } + ".",
                )
            },
            confirmButton = { TextButton(onClick = { actions.onConfirmLive(true) }) { Text("Post") } },
            dismissButton = { TextButton(onClick = { actions.onConfirmLive(false) }) { Text("Cancel") } },
        )
    }
}
