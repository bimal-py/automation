package com.yhh.autopost.feature.setup.presentation.screen

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yhh.autopost.core.designsystem.component.card.AppSectionCard
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckEntity
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckId
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.setup.presentation.component.LearnedCard
import com.yhh.autopost.feature.setup.presentation.component.PlatformConfigCard
import com.yhh.autopost.feature.setup.presentation.component.SetupAction
import com.yhh.autopost.feature.setup.presentation.component.SetupCheckTile
import com.yhh.autopost.feature.setup.presentation.viewmodel.SetupUiState
import com.yhh.autopost.feature.setup.presentation.viewmodel.SetupViewModel
import com.yhh.autopost.feature.media.presentation.util.mediaPermissions

/**
 * Android naming: the `...Screen` composable gets the ViewModel and its state;
 * the private `...Content` composable only draws (easy to preview and test).
 */
@Composable
fun SetupScreen(onBack: (() -> Unit)? = null, viewModel: SetupViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    // Coming back from Android's Settings → check again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    uiState.userMessage?.let { message ->
        LaunchedEffect(message) {
            snackbar.showSnackbar(message)
            viewModel.userMessageShown()
        }
    }
    SetupContent(
        state = uiState,
        snackbar = snackbar,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onMakeEditable = viewModel::onMakeEditableConfig,
        onReload = viewModel::onReloadConfig,
        onReset = viewModel::onResetConfig,
        onForgetLearned = viewModel::onForgetLearned,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupContent(
    state: SetupUiState,
    snackbar: SnackbarHostState,
    onBack: (() -> Unit)?,
    onRefresh: () -> Unit,
    onMakeEditable: () -> Unit,
    onReload: () -> Unit,
    onReset: () -> Unit,
    onForgetLearned: (PlatformId) -> Unit,
) {
    val context = LocalContext.current
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onRefresh()
    }
    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onRefresh()
    }

    fun actionsFor(check: SetupCheckEntity): List<SetupAction> = when (check.id) {
        SetupCheckId.ACCESSIBILITY -> listOf(
            SetupAction("Open accessibility") { context.open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            SetupAction("App info") { context.openAppInfo() },
        )
        SetupCheckId.NOTIFICATIONS -> listOf(
            SetupAction("Allow") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.openAppInfo()
                }
            },
        )
        SetupCheckId.VIDEOS -> listOf(
            SetupAction("Allow") { videoLauncher.launch(mediaPermissions()) },
            SetupAction("App info") { context.openAppInfo() },
        )
        SetupCheckId.BACKGROUND -> listOf(SetupAction("App info") { context.openAppInfo() })
        SetupCheckId.BATTERY -> listOf(
            SetupAction("Don't restrict") { context.askIgnoreBatteryOptimizations() },
            SetupAction("App info") { context.openAppInfo() },
        )
        else -> emptyList()
    }

    val appChecks = setOf(SetupCheckId.APP_TIKTOK, SetupCheckId.APP_INSTAGRAM, SetupCheckId.APP_FACEBOOK, SetupCheckId.APP_YOUTUBE, SetupCheckId.APP_PINTEREST, SetupCheckId.APP_LINKEDIN, SetupCheckId.APP_REDDIT)
    val groups = listOf(
        "Required" to state.checks.filter { it.required },
        "Recommended" to state.checks.filter { !it.required && it.id !in appChecks },
        "Apps" to state.checks.filter { it.id in appChecks },
    ).filter { it.second.isNotEmpty() }

    Scaffold(
        containerColor = AppTheme.colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AppTheme.colors.background),
                title = { Text("Setup", style = AppTheme.typography.headlineSmall) },
                navigationIcon = {
                    // Opened as a tab → no back arrow. Opened from another screen → back arrow.
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
        ) {
            item { ReadinessHeader(state) }
            groups.forEach { (title, checks) ->
                item(key = title) {
                    AppSectionCard(title = title) {
                        Column {
                            if (title == "Apps") AppsReadyNote()
                            checks.forEachIndexed { i, check ->
                                if (i > 0) HorizontalDivider(color = AppTheme.colors.outlineVariant)
                                SetupCheckTile(check, actionsFor(check))
                            }
                        }
                    }
                }
            }
            item(key = "config") {
                PlatformConfigCard(
                    config = state.config,
                    onMakeEditable = onMakeEditable,
                    onReload = onReload,
                    onReset = onReset,
                    onCopyPath = { context.copyText(state.config.editablePath) },
                )
            }
            item(key = "learned") {
                LearnedCard(learned = state.learned, onForget = onForgetLearned)
            }
        }
    }
}

@Composable
private fun ReadinessHeader(state: SetupUiState) {
    val total = state.checks.size
    Surface(
        color = if (state.isReady) AppTheme.extendedColors.successContainer else AppTheme.colors.errorContainer,
        shape = AppTheme.shapes.extraLarge,
    ) {
        Column(Modifier.fillMaxWidth().padding(AppSpacing.lg)) {
            Text(
                when {
                    state.isLoading -> "Checking…"
                    state.isReady -> "Ready to post"
                    else -> "Not ready yet"
                },
                style = AppTheme.typography.titleLarge,
            )
            Text(
                if (state.isReady) "$total checks · ${state.okCount} ok. Anything left is optional." else "Switch on what is marked 'required'.",
                style = AppTheme.typography.bodySmall,
            )
            if (total > 0) {
                LinearProgressIndicator(
                    progress = { state.okCount / total.toFloat() },
                    modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.md),
                    color = if (state.isReady) AppTheme.extendedColors.success else AppTheme.colors.error,
                    trackColor = AppTheme.colors.surface.copy(alpha = 0.6f),
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            }
        }
    }
}

private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun Context.openAppInfo() =
    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))

private fun Context.copyText(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("path", text))
}

@SuppressLint("BatteryLife") // personal tool, installed by hand; not for the Play Store
private fun Context.askIgnoreBatteryOptimizations() =
    open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))

/**
 * AutoPost only posts through apps that are already set up: it never logs in
 * and never answers permission questions for you.
 */
@Composable
private fun AppsReadyNote() {
    Text(
        "Set up each app before posting with it: open it, log in to the account you want to post from, " +
            "and allow it to use your photos and videos (posting once by hand is an easy check). " +
            "AutoPost never logs in for you: if an app shows a log-in screen, it stops and nothing is posted. " +
            "If an app asks for a permission during a post, AutoPost asks you to answer it on the phone. " +
            "Xiaomi, Redmi and POCO phones: turn off \"Close app\" (long-press Back) under Additional settings → " +
            "Gesture shortcuts, or a busy phone may close the app in the middle of a post.",
        style = AppTheme.typography.bodySmall,
        color = AppTheme.colors.onSurfaceVariant,
        modifier = Modifier.padding(bottom = AppSpacing.sm),
    )
}
