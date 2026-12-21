package com.yhh.autopost.feature.history.data.model

import kotlinx.serialization.Serializable

/** The JSON form of a run (run.json in the run folder). Readable by hand after `adb pull`. */
@Serializable
data class RunRecordModel(
    val id: String,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val live: Boolean = false,
    /** The photos and videos, in posting order. */
    val media: List<RunMediaModel> = emptyList(),
    /** Older runs (one video only) saved these instead of [media]. */
    val videoName: String = "",
    val videoUri: String = "",
    val caption: String = "",
    val hashtags: List<String> = emptyList(),
    /** App keys: tiktok, instagram, facebook. */
    val platforms: List<String> = emptyList(),
    val options: Map<String, Map<String, String>> = emptyMap(),
    val captionOverrides: Map<String, String> = emptyMap(),
    val settings: Map<String, List<String>> = emptyMap(),
    /** RunOutcome name, e.g. "SUCCESS". */
    val outcome: String = "RUNNING",
    val error: String? = null,
    val results: List<RunResultModel> = emptyList(),
    val steps: List<RunStepModel> = emptyList(),
)

@Serializable
data class RunResultModel(
    val platform: String,
    /** PostStatus name, e.g. "DRY_RUN". */
    val status: String,
    val detail: String = "",
    val seconds: Double = 0.0,
    val screenshot: String? = null,
    val dump: String? = null,
)

@Serializable
data class RunStepModel(
    val time: Long,
    /** StepLevel name, e.g. "OK". */
    val level: String,
    val text: String,
    val platform: String? = null,
)

@Serializable
data class RunMediaModel(
    val uri: String,
    val name: String = "",
    val isVideo: Boolean = true,
)
