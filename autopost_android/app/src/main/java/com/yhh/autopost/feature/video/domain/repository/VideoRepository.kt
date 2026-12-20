package com.yhh.autopost.feature.video.domain.repository

import com.yhh.autopost.feature.video.domain.entity.PreparedVideoEntity
import com.yhh.autopost.feature.video.domain.entity.VideoProgressEntity

interface VideoRepository {
    /** The picked file's name, e.g. "IMG_4821.MOV" ("video" if unknown). */
    suspend fun displayName(uri: String): String

    /**
     * Makes [sourceUri] safe for TikTok / Instagram / Facebook: converts it if
     * needed and puts it in Movies/AutoPost. Throws VideoException.
     */
    suspend fun prepare(sourceUri: String, onProgress: (VideoProgressEntity) -> Unit): PreparedVideoEntity
}
