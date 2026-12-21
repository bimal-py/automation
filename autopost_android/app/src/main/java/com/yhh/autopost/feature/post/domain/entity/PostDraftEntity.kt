package com.yhh.autopost.feature.post.domain.entity

/** A filled-in form handed to the Post tab, e.g. by "Post again" in History. */
data class PostDraftEntity(
    /** The items that can be used again (gallery files; files from Android's picker can't). */
    val media: List<PostMediaEntity>,
    /** How many of the old items had to be left out. */
    val droppedMedia: Int,
    val caption: String,
    val hashtags: List<String>,
    val platforms: Set<PlatformId>,
    val options: Map<PlatformId, Map<String, String>>,
    val captionOverrides: Map<PlatformId, String>,
)
