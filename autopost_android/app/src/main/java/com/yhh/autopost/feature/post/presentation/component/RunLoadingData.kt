package com.yhh.autopost.feature.post.presentation.component

import com.yhh.autopost.core.designsystem.component.loading.LoadingTask
import com.yhh.autopost.core.designsystem.component.loading.LoadingTaskStatus
import com.yhh.autopost.core.designsystem.component.loading.PopupLoadingData
import com.yhh.autopost.feature.post.domain.entity.PostRunStateEntity
import com.yhh.autopost.feature.post.domain.entity.TaskStatus

/** The run → what the popup loader shows: headline, detail, and one row per task. */
fun PostRunStateEntity.toLoadingData(onStop: () -> Unit): PopupLoadingData {
    val tasks = buildList {
        add(LoadingTask("Prepare the photos and videos", media.toLoading(), mediaNote))
        platforms.forEach { add(LoadingTask(it.platform.label, it.status.toLoading(), it.note)) }
    }
    val lastLine = steps.lastOrNull()?.let { "${it.level.symbol} ${it.text}" }
    return PopupLoadingData(
        message = (if (live) "Posting · " else "Dry run · ") + headline.ifBlank { "starting" },
        detail = detail.ifBlank { lastLine },
        progress = progress,
        tasks = tasks,
        onCancel = onStop,
    )
}

private fun TaskStatus.toLoading() = when (this) {
    TaskStatus.WAITING -> LoadingTaskStatus.WAITING
    TaskStatus.RUNNING -> LoadingTaskStatus.RUNNING
    TaskStatus.DONE -> LoadingTaskStatus.DONE
    TaskStatus.FAILED -> LoadingTaskStatus.FAILED
    TaskStatus.SKIPPED -> LoadingTaskStatus.SKIPPED
}
