package com.yhh.autopost.feature.setup.presentation.screen

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckId
import com.yhh.autopost.feature.setup.presentation.viewmodel.SetupUiState
import com.yhh.autopost.feature.setup.presentation.viewmodel.SetupViewModel
import com.yhh.autopost.feature.setup.presentation.component.SetupAction
import com.yhh.autopost.feature.setup.presentation.component.SetupCheckTile

/**
 * Android naming: the `...Screen` composable gets the ViewModel and its state;
 * the private `...Content` composable only draws (easy to preview and test).
 */
@Composable
fun SetupScreen(onBack: () -> Unit, viewModel: SetupViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Coming back from Android's Settings → check again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    SetupContent(uiState, onBack, onRefresh = viewModel::refresh)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupContent(state: SetupUiState, onBack: () -> Unit, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onRefresh()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Setup") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            if (state.isLoading) item { LinearProgressIndicator() }
            item {
                Text(
                    if (state.isReady) "Ready to post." else "Switch on what is marked 'required'.",
                    style = AppTheme.typography.titleMedium,
                )
            }
            items(state.checks, key = { it.id }) { check ->
                val actions = when (check.id) {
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
                    SetupCheckId.BACKGROUND -> listOf(
                        SetupAction("App info") { context.openAppInfo() },
                    )
                    SetupCheckId.BATTERY -> listOf(
                        SetupAction("Don't restrict") { context.askIgnoreBatteryOptimizations() },
                        SetupAction("App info") { context.openAppInfo() },
                    )
                    else -> emptyList()
                }
                SetupCheckTile(check, actions)
            }
        }
    }
}

private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun Context.openAppInfo() =
    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))

@SuppressLint("BatteryLife") // personal tool, installed by hand; not for the Play Store
private fun Context.askIgnoreBatteryOptimizations() =
    open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
