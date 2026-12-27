package com.yhh.autopost.feature.post.domain.entity

/** One posting run: the Mac tool's posts.toml entry plus its command-line flags. */
data class PostJobEntity(
    /** The photos and videos, in the order they are posted (a carousel's order). */
    val media: List<PostMediaEntity>,
    val caption: String,
    val hashtags: List<String>,
    val platforms: List<PlatformId>,
    /** false = dry run: go all the way to the Post button but don't tap it. */
    val live: Boolean = false,
    /** Give up on one app after this long (`--timeout`). */
    val timeoutSeconds: Int = 180,
    /** After tapping Post, wait at most this long for the app to leave its post screen (`--post-wait`). */
    val postWaitSeconds: Int = 40,
    /** Pause between two apps (`--gap`). */
    val gapSeconds: Int = 5,
    /** Per app: option id → value, from the app's "Customize" popup. Missing = leave as the app has it. */
    val options: Map<PlatformId, Map<String, String>> = emptyMap(),
    /** Per app: its own caption instead of [caption] (hashtags are still added). */
    val captionOverrides: Map<PlatformId, String> = emptyMap(),
    /** Testing only (debug test trigger): try the app even if platforms.json says it can't take these items. */
    val ignoreMediaRules: Boolean = false,
    /** Testing only (debug test trigger): act as if nothing was learned yet (no remembered steps or taps). */
    val ignoreMemory: Boolean = false,
    /** Testing only (debug test trigger): AutoPost doesn't guess; unknown screens go straight to "which numbered button?". */
    val alwaysAsk: Boolean = false,
    /** Testing only (debug test trigger): a dry run leaves the post screen open (no clean-up, no Home). */
    val keepOpen: Boolean = false,
) {
    val photoCount: Int get() = media.count { !it.isVideo }
    val videoCount: Int get() = media.count { it.isVideo }

    /** "Hello test\n\n#test #video" (the Mac tool's `build_caption`), for one app. */
    fun fullCaption(platform: PlatformId? = null): String {
        val text = captionFor(platform)
        return if (tagLine.isEmpty()) text.trim() else "${text.trim()}\n\n$tagLine".trim()
    }

    /** The caption without hashtags: the app's own override, or the shared one. */
    fun captionFor(platform: PlatformId?): String =
        platform?.let { captionOverrides[it] }?.takeIf { it.isNotBlank() } ?: caption

    /** "#test #video". */
    val tagLine: String
        get() = hashtags.map { it.trim().trimStart('#') }.filter { it.isNotEmpty() }.joinToString(" ") { "#$it" }
}

/** One photo or video of a post. */
data class PostMediaEntity(
    /** content:// uri: the phone's own file, or one picked with Android's picker. */
    val uri: String,
    /** e.g. "IMG_4821.mp4", for the history. */
    val name: String,
    val isVideo: Boolean,
)

/** "1 video", "3 photos", "2 photos + 1 video". */
fun describeMedia(photos: Int, videos: Int): String = listOfNotNull(
    photos.takeIf { it > 0 }?.let { "$it photo${if (it == 1) "" else "s"}" },
    videos.takeIf { it > 0 }?.let { "$it video${if (it == 1) "" else "s"}" },
).joinToString(" + ").ifEmpty { "nothing" }
