package com.yhh.autopost.feature.history.presentation.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yhh.autopost.core.designsystem.theme.AppTheme
import com.yhh.autopost.core.designsystem.theme.token.AppSpacing
import com.yhh.autopost.feature.history.domain.entity.RunRecordEntity
import com.yhh.autopost.feature.history.presentation.component.RunRecordItem
import com.yhh.autopost.feature.history.presentation.viewmodel.HistoryFilter
import com.yhh.autopost.feature.history.presentation.viewmodel.HistoryUiState
import com.yhh.autopost.feature.history.presentation.viewmodel.HistoryViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** The History tab: every dry run and post, grouped by day. Tap one for its details. */
@Composable
fun HistoryScreen(onOpenRun: (String) -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HistoryContent(
        state = uiState,
        onOpenRun = onOpenRun,
        onFilter = viewModel::onFilter,
        onAskClear = viewModel::onAskClear,
        onConfirmClear = viewModel::onConfirmClear,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryContent(
    state: HistoryUiState,
    onOpenRun: (String) -> Unit,
    onFilter: (HistoryFilter) -> Unit,
    onAskClear: () -> Unit,
    onConfirmClear: (Boolean) -> Unit,
) {
    Scaffold(
        containerColor = AppTheme.colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AppTheme.colors.background),
                title = {
                    Column {
                        Text("History", style = AppTheme.typography.headlineSmall)
                        Text(
                            "Last ${state.records.size} run${if (state.records.size == 1) "" else "s"} · kept up to 30",
                            style = AppTheme.typography.labelMedium,
                            color = AppTheme.colors.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (state.records.isNotEmpty()) {
                        IconButton(onClick = onAskClear) { Icon(Icons.Outlined.DeleteSweep, "Delete all history") }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                state.records.isEmpty() -> EmptyHistory()
                else -> {
                    Row(
                        Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        HistoryFilter.entries.forEach { f ->
                            FilterChip(selected = state.filter == f, onClick = { onFilter(f) }, label = { Text(f.label) })
                        }
                    }
                    val groups = state.visible.groupBy { dayLabel(it.startedAt) }
                    if (groups.isEmpty()) {
                        Box(Modifier.fillMaxSize(), Alignment.Center) {
                            Text("Nothing here for this filter.", color = AppTheme.colors.onSurfaceVariant)
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        groups.forEach { (day, records) ->
                            item(key = "day-$day") {
                                Text(
                                    day.uppercase(),
                                    style = AppTheme.typography.labelMedium,
                                    color = AppTheme.colors.primary,
                                    modifier = Modifier.padding(top = AppSpacing.sm, bottom = AppSpacing.xxs),
                                )
                            }
                            items(records, key = RunRecordEntity::id) { record ->
                                RunRecordItem(record, onClick = { onOpenRun(record.id) })
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.confirmClear) {
        AlertDialog(
            onDismissRequest = { onConfirmClear(false) },
            title = { Text("Delete all history?") },
            text = { Text("Every run's log and screenshots are deleted from the phone. Posts already on the apps are not affected.") },
            confirmButton = { Button(onClick = { onConfirmClear(true) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { onConfirmClear(false) }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun EmptyHistory() {
    Column(
        Modifier.fillMaxSize().padding(AppSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(72.dp).background(AppTheme.colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.History, null, Modifier.size(34.dp), tint = AppTheme.colors.primary)
        }
        Text(
            "No runs yet",
            style = AppTheme.typography.titleMedium,
            modifier = Modifier.padding(top = AppSpacing.lg),
        )
        Text(
            "Every dry run and post shows up here, with what happened in each app, screenshots and the full log.",
            style = AppTheme.typography.bodyMedium,
            color = AppTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.xs),
        )
    }
}

/** "Today", "Yesterday", or "Mon, 15 Dec". */
private fun dayLabel(millis: Long): String {
    val day = Calendar.getInstance().apply { timeInMillis = millis }
    val today = Calendar.getInstance()
    fun sameDay(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        sameDay(day, today) -> "Today"
        sameDay(day, yesterday) -> "Yesterday"
        else -> SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(millis))
    }
}
