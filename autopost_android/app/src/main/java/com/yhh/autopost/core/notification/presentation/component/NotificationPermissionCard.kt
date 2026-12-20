package com.yhh.autopost.core.notification.presentation.component

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.notification.presentation.viewmodel.NotificationPermissionViewModel

/**
 * hamropoints' `NotificationPermissionCard`: shown only while notifications are off.
 * On first open it also asks by itself once, so the user does not have to find the card.
 */
@Composable
fun NotificationPermissionCard(
    modifier: Modifier = Modifier,
    viewModel: NotificationPermissionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refresh()
    }
    // Back from system Settings: the user may have switched it on there.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.isLoaded, uiState.isGranted) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            uiState.isLoaded && !uiState.isGranted && !askedOnce
        ) {
            askedOnce = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    if (!uiState.isLoaded || uiState.isGranted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = AppTheme.colors.primaryContainer),
    ) {
        Column(Modifier.padding(AppTheme.spacing.lg)) {
            Text("Turn on notifications", style = AppTheme.typography.titleSmall)
            Text(
                "AutoPost shows what it is doing and tells you when posting is done.",
                style = AppTheme.typography.bodySmall,
            )
            TextButton(onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                Text("Allow")
            }
        }
    }
}
