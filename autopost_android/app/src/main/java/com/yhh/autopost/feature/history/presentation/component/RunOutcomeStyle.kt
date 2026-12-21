package com.yhh.autopost.feature.history.presentation.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.feature.history.domain.entity.RunOutcome
import com.yhh.autopost.feature.history.domain.entity.RunRecordEntity

/** How an outcome looks: icon, colour and words. One place, so the list and the details match. */
data class OutcomeStyle(val icon: ImageVector, val color: Color, val label: String)

@Composable
fun RunRecordEntity.outcomeStyle(): OutcomeStyle = when (outcome) {
    RunOutcome.RUNNING -> OutcomeStyle(Icons.Outlined.HourglassTop, AppTheme.extendedColors.info, "Running")
    RunOutcome.SUCCESS -> OutcomeStyle(
        Icons.Outlined.CheckCircle,
        AppTheme.extendedColors.success,
        if (live) "Posted" else "Dry run OK",
    )
    RunOutcome.PARTIAL -> OutcomeStyle(Icons.Outlined.WarningAmber, AppTheme.extendedColors.warning, "$okCount of ${results.size} OK")
    RunOutcome.FAILED -> OutcomeStyle(Icons.Outlined.ErrorOutline, AppTheme.colors.error, "Failed")
    RunOutcome.CANCELLED -> OutcomeStyle(Icons.Outlined.StopCircle, AppTheme.colors.onSurfaceVariant, "Stopped")
    RunOutcome.INTERRUPTED -> OutcomeStyle(Icons.Outlined.LinkOff, AppTheme.colors.onSurfaceVariant, "Interrupted")
}
