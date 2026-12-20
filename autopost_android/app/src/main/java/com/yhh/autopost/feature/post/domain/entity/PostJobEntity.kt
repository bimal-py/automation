package com.yhh.autopost.feature.post.domain.entity

/** One posting run: the Mac tool's posts.toml entry plus its command-line flags. */
data class PostJobEntity(
    /** The video picked in the app (content:// uri). */
    val videoUri: String,
    val caption: String,
    val hashtags: List<String>,
    val platforms: List<PlatformId>,
    /** false = dry run: go all the way to the Post button but don't tap it. */
    val live: Boolean = false,
    /** Give up on one app after this long (`--timeout`). */
    val timeoutSeconds: Int = 180,
    /** After tapping Post, wait this long before checking (`--post-wait`). */
    val postWaitSeconds: Int = 40,
    /** Pause between two apps (`--gap`). */
    val gapSeconds: Int = 30,
) {
    /** "Hello test\n\n#test #video" (the Mac tool's `build_caption`). */
    fun fullCaption(): String {
        val tags = hashtags.map { it.trim().trimStart('#') }.filter { it.isNotEmpty() }
            .joinToString(" ") { "#$it" }
        return if (tags.isEmpty()) caption.trim() else "${caption.trim()}\n\n$tags".trim()
    }
}
