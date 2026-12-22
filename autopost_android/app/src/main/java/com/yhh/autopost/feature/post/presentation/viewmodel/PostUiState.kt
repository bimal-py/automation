package com.yhh.autopost.feature.post.presentation.viewmodel

import com.yhh.autopost.feature.media.domain.entity.DeviceMediaEntity
import com.yhh.autopost.feature.post.domain.entity.PlatformConfigEntity
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostRunStateEntity
import com.yhh.autopost.feature.post.domain.entity.describeMedia
import com.yhh.autopost.feature.setup.domain.entity.SetupCheckEntity

/**
 * The "Can't start yet" popup, shown when Post / Start is tapped.
 * [fixes]: settings to switch on, each with a button to the right Android page.
 * [notes]: other reasons, e.g. none of the ticked apps is installed.
 */
data class StartProblem(val fixes: List<SetupCheckEntity>, val notes: List<String>)

/**
 * Everything the Post screen shows: the form + the current / last run.
 *
 * One-time things (a snackbar message, the Start problem popup) are also plain fields,
 * as Google's architecture guide recommends: the screen shows them, then tells
 * the ViewModel "done" ([PostViewModel.userMessageShown]) so they are cleared.
 */
data class PostUiState(
    /** The photos and videos, in posting order (from the grid, or Android's picker). */
    val media: List<DeviceMediaEntity> = emptyList(),
    val caption: String = "",
    val hashtags: String = "",
    val platforms: Set<PlatformId> = PlatformId.entries.toSet(),
    /** platforms.json: which settings each app offers, and what media it takes. */
    val config: PlatformConfigEntity = PlatformConfigEntity(),
    /** Per app: option id → value. Missing = leave the app's default. */
    val optionValues: Map<PlatformId, Map<String, String>> = emptyMap(),
    /** Per app: its own caption. */
    val captionOverrides: Map<PlatformId, String> = emptyMap(),
    /** false = dry run (stops before the Post button). */
    val live: Boolean = false,
    /** The "Really post publicly?" dialog is open. */
    val confirmLive: Boolean = false,
    /** The accessibility service is running. */
    val accessibilityOn: Boolean = false,
    val run: PostRunStateEntity = PostRunStateEntity(),
    /** Snackbar text to show once. */
    val userMessage: String? = null,
    /** Why Start was refused, shown in a popup (instead of jumping to Setup). */
    val startProblem: StartProblem? = null,
    /** Apps that are not on this phone: marked in the list, skipped in a run. */
    val notInstalled: Set<PlatformId> = emptySet(),
) {
    val photoCount: Int get() = media.count { !it.isVideo }
    val videoCount: Int get() = media.count { it.isVideo }

    /** Ticked apps on this phone, with the most items each takes in one post (platforms.json "maxItems"). */
    private val itemLimits: List<Pair<PlatformId, Int>>
        get() = PlatformId.entries.filter { it in platforms && it !in notInstalled }
            .mapNotNull { p -> config.platform(p)?.media?.maxItems?.let { p to it.coerceIn(1, MAX_MEDIA) } }

    /** Most items that can be picked: the lowest limit among the ticked apps. */
    val maxMedia: Int get() = itemLimits.minOfOrNull { it.second } ?: MAX_MEDIA

    /** "Instagram takes at most 20 in one post", or null when only the overall limit applies. */
    val mediaLimitNote: String?
        get() = itemLimits.minByOrNull { it.second }?.takeIf { it.second < MAX_MEDIA }
            ?.let { (p, n) -> "${p.label} takes at most $n in one post" }

    /** "2 photos + 1 video". */
    val mediaSummary: String get() = describeMedia(photoCount, videoCount)

    /** Ticked apps that can take the chosen items (in the fixed TikTok → Instagram → Facebook order). */
    val usablePlatforms: List<PlatformId>
        get() = PlatformId.entries.filter { it in platforms && mediaProblem(it) == null }

    val canStart: Boolean get() = media.isNotEmpty() && usablePlatforms.isNotEmpty() && !run.isRunning

    /** Something is filled in, so "Clear" makes sense. */
    val hasInput: Boolean get() = media.isNotEmpty() || caption.isNotBlank() || hashtags.isNotBlank()

    /** The finished run's id in History (its folder name). */
    val lastRunId: String? get() = run.runDir?.takeIf { run.isFinished }?.substringAfterLast('/')

    /** "test, travel" or "#test #travel" → [test, travel]. */
    val hashtagList: List<String>
        get() = hashtags.split(Regex("[\\s,]+")).map { it.trim().trimStart('#') }.filter { it.isNotEmpty() }

    /** Why [platform] can't take the chosen items ("can't mix photos and videos"), or null if it can. */
    fun mediaProblem(platform: PlatformId): String? =
        config.platform(platform)?.media?.problem(photoCount, videoCount)

    /** The chosen values that the app still offers (an edited platforms.json may have dropped some). */
    fun activeOptions(platform: PlatformId): Map<String, String> {
        val offered = config.platform(platform)?.options.orEmpty().map { it.id }.toSet()
        return optionValues[platform].orEmpty().filterKeys { it in offered }
    }

    /** "Only you · Allow comments: off · own caption", or null when nothing is customized. */
    fun customizationSummary(platform: PlatformId): String? {
        val options = config.platform(platform)?.options.orEmpty()
        val chosen = activeOptions(platform)
        val parts = options.mapNotNull { o ->
            chosen[o.id]?.let { v -> if (o.choices.isNotEmpty()) o.valueLabel(v) else "${o.label}: ${o.valueLabel(v).lowercase()}" }
        } + listOfNotNull("own caption".takeIf { !captionOverrides[platform].isNullOrBlank() })
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    companion object {
        /** Most items in one post for any app (TikTok's photo mode takes 35); each app may allow fewer ([maxMedia]). */
        const val MAX_MEDIA = 35
    }
}
