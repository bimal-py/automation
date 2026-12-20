package com.yhh.autopost.feature.post.presentation.component

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.post.domain.entity.PostRunStateEntity
import com.yhh.autopost.feature.post.domain.entity.PostStatus
import com.yhh.autopost.feature.post.domain.entity.RunPhase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The Mac tool's summary table, plus screenshots and the full log. */
@Composable
fun RunResultsCard(run: PostRunStateEntity, onNewRun: () -> Unit) {
    var showLog by rememberSaveable { mutableStateOf(false) }
    val clock = SimpleDateFormat("HH:mm:ss", Locale.US)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(AppSpacing.lg), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            Text(
                when {
                    run.phase == RunPhase.CANCELLED -> "Stopped"
                    run.error != null -> "Run failed"
                    run.live -> "Live run finished"
                    else -> "Dry run finished"
                },
                style = AppTheme.typography.titleMedium,
            )
            run.error?.let { Text(it, color = AppTheme.colors.error, style = AppTheme.typography.bodySmall) }

            run.results.forEach { r ->
                HorizontalDivider()
                val color = when (r.status) {
                    PostStatus.POSTED, PostStatus.DRY_RUN -> AppTheme.extendedColors.success
                    PostStatus.FAILED -> AppTheme.colors.error
                    PostStatus.SKIPPED -> AppTheme.colors.onSurfaceVariant
                }
                Row {
                    Text(r.platform.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("${r.status.label} · ${"%.0f".format(r.seconds)}s", color = color)
                }
                Text(r.detail, style = AppTheme.typography.bodySmall)
                r.screenshotPath?.let { ScreenshotThumb(it) }
            }

            run.runDir?.let {
                HorizontalDivider()
                Text("Run folder (log.txt, screenshots, screen dumps):", style = AppTheme.typography.labelSmall)
                Text(it, style = AppTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                Text(
                    "On the Mac: adb pull /sdcard/Android/data/com.yhh.autopost/files/runs",
                    style = AppTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = AppTheme.colors.onSurfaceVariant,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                TextButton(onClick = { showLog = !showLog }) { Text(if (showLog) "Hide log" else "Show log") }
                TextButton(onClick = onNewRun) { Text("New run") }
            }
            if (showLog) {
                Column(Modifier.horizontalScroll(rememberScrollState())) {
                    run.steps.forEach { s ->
                        val prefix = s.platform?.let { "[${it.key}] " }.orEmpty()
                        Text(
                            "${clock.format(Date(s.timeMillis))} ${s.level.symbol} $prefix${s.text}",
                            style = AppTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}
