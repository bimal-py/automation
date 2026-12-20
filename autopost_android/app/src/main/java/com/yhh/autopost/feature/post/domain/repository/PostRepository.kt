package com.yhh.autopost.feature.post.domain.repository

import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostRunStateEntity
import kotlinx.coroutines.flow.StateFlow

interface PostRepository {
    fun watchRun(): StateFlow<PostRunStateEntity>

    /** Starts the run in a foreground service; follow it with [watchRun]. */
    fun start(job: PostJobEntity)

    /** Stops a running job (the "Stop" button). */
    fun stop()

    /** Forgets a finished run so the screen shows the form again. */
    fun clear()
}
