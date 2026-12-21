package com.yhh.autopost.feature.post.domain.repository

import com.yhh.autopost.feature.post.domain.entity.PlatformConfigEntity
import kotlinx.coroutines.flow.StateFlow

/** platforms.json: the apps' button names and the settings each app offers. */
interface PlatformConfigRepository {
    fun watch(): StateFlow<PlatformConfigEntity>

    /** Reads the file again (after editing the copy on the phone). */
    suspend fun reload(): PlatformConfigEntity

    /** Copies the built-in file to the phone's app folder so it can be edited; returns its path. */
    suspend fun makeEditableCopy(): String

    /** Deletes the edited copy: back to the built-in file. */
    suspend fun removeEditableCopy()
}
