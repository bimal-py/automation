package com.yhh.autopost.feature.media.domain.repository

import com.yhh.autopost.feature.media.domain.entity.DeviceMediaEntity
import com.yhh.autopost.feature.media.domain.entity.MediaAccess
import com.yhh.autopost.feature.media.domain.entity.MediaProgressEntity
import com.yhh.autopost.feature.media.domain.entity.PreparedMediaEntity

interface MediaRepository {
    /** Name, type and size of one file, e.g. one picked with Android's picker. */
    suspend fun describe(uri: String): DeviceMediaEntity

    /** Whether AutoPost may list the phone's photos and videos. */
    fun access(): MediaAccess

    /** The phone's photos and videos, newest first (AutoPost's own copies left out). */
    suspend fun deviceMedia(): List<DeviceMediaEntity>

    /**
     * Makes [sourceUri] safe for TikTok / Instagram / Facebook. A phone photo or
     * video that is fine as it is goes out as it is (no copy); otherwise it is
     * converted and saved once in Movies/AutoPost or Pictures/AutoPost.
     * Throws VideoException.
     */
    suspend fun prepare(sourceUri: String, onProgress: (MediaProgressEntity) -> Unit): PreparedMediaEntity
}
