package com.yhh.autopost.core.designsystem.component.loading

/** What the popup loader shows: the main message plus the list of things being worked on. */
data class PopupLoadingData(
    val message: String,
    val detail: String? = null,
    /** 0..1 for a filling ring, null for a spinning one. */
    val progress: Float? = null,
    val tasks: List<LoadingTask> = emptyList(),
    val cancelLabel: String = "Stop",
    val onCancel: (() -> Unit)? = null,
)

data class LoadingTask(val label: String, val status: LoadingTaskStatus, val note: String? = null)

enum class LoadingTaskStatus { WAITING, RUNNING, DONE, FAILED, SKIPPED }
