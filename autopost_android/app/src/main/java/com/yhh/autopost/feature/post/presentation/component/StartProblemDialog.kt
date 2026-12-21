package com.yhh.autopost.feature.post.presentation.component

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.post.presentation.viewmodel.StartProblem
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckId

/**
 * "Can't start yet", shown right where Post / Start was tapped. Each setting
 * to fix has its own button that opens the exact Android page (Accessibility,
 * App info...), so there's no detour through the Setup screen. When you come
 * back, the screen checks again and fixed items disappear by themselves.
 */
@Composable
fun StartProblemDialog(problem: StartProblem, onClose: () -> Unit, onOpenSetup: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        icon = { Icon(Icons.Outlined.ErrorOutline, null, tint = AppTheme.colors.error) },
        title = { Text("Can't start yet") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
                problem.fixes.forEach { check ->
                    Surface(color = AppTheme.colors.surfaceVariant, shape = AppTheme.shapes.large) {
                        Column(
                            Modifier.fillMaxWidth().padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            Text(check.title, style = AppTheme.typography.titleSmall)
                            Text(check.detail, style = AppTheme.typography.bodySmall, color = AppTheme.colors.onSurfaceVariant)
                            FilledTonalButton(onClick = { context.openFix(check.id) }) {
                                Text(if (check.id == SetupCheckId.ACCESSIBILITY) "Turn on" else "Open settings")
                            }
                        }
                    }
                }
                problem.notes.forEach { Text("• $it", style = AppTheme.typography.bodyMedium) }
            }
        },
        confirmButton = { Button(onClick = onClose) { Text(if (problem.fixes.isEmpty()) "OK" else "Close") } },
        dismissButton = {
            if (problem.fixes.isNotEmpty()) {
                TextButton(onClick = {
                    onClose()
                    onOpenSetup()
                }) { Text("All checks") }
            }
        },
    )
}

/** The Android settings page that fixes [id]. */
private fun Context.openFix(id: SetupCheckId) {
    val intent = when (id) {
        SetupCheckId.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
    }
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
