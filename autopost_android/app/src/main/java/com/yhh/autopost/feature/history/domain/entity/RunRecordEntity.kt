package com.yhh.autopost.feature.history.domain.entity

import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostMediaEntity
import com.yhh.autopost.feature.post.domain.entity.describeMedia
import com.yhh.autopost.feature.post.domain.entity.PostResultEntity
import com.yhh.autopost.feature.post.domain.entity.PostStatus
import com.yhh.autopost.feature.post.domain.entity.PostStepEntity

/** One past run, as the History tab shows it. Saved as run.json in the run's folder. */
data class RunRecordEntity(
    /** The run folder's name, e.g. "2026-12-21_12-40-05". */
    val id: String,
    val startedAt: Long,
    val finishedAt: Long?,
    val live: Boolean,
    /** The photos and videos, in posting order. */
    val media: List<PostMediaEntity>,
    val caption: String,
    val hashtags: List<String>,
    val platforms: List<PlatformId>,
    /** Per app: option id → value, as chosen in Customize. */
    val options: Map<PlatformId, Map<String, String>>,
    val captionOverrides: Map<PlatformId, String>,
    /** Per app: the chosen settings in words, e.g. ["Who can watch: Only you"]. */
    val settings: Map<PlatformId, List<String>>,
    val outcome: RunOutcome,
    val error: String?,
    val results: List<PostResultEntity>,
    /** The full log of the run. */
    val steps: List<PostStepEntity>,
    /** The folder with log.txt, screenshots and screen dumps. */
    val folder: String,
) {
    val durationSeconds: Long? get() = finishedAt?.let { (it - startedAt) / 1000 }
    val okCount: Int get() = results.count { it.status == PostStatus.POSTED || it.status == PostStatus.DRY_RUN }

    /** The first item, shown as the run's picture. */
    val coverUri: String? get() = media.firstOrNull()?.uri

    /** "IMG_4821.mp4" for one item, "3 photos + 1 video" for several. */
    val mediaTitle: String
        get() = when (media.size) {
            0 -> "Nothing chosen"
            1 -> media.first().name.ifBlank { if (media.first().isVideo) "Video" else "Photo" }
            else -> describeMedia(media.count { !it.isVideo }, media.count { it.isVideo })
        }
}

enum class RunOutcome {
    /** Still going on right now. */
    RUNNING,

    /** Every app that ran worked. */
    SUCCESS,

    /** Some apps worked, some failed. */
    PARTIAL,
    FAILED,

    /** You pressed Stop. */
    CANCELLED,

    /** The app was closed or crashed in the middle; it never finished. */
    INTERRUPTED,
}
