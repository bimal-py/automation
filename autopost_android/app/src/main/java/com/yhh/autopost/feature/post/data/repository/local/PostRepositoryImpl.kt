package com.yhh.autopost.feature.post.data.repository.local

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.yhh.autopost.feature.post.data.mapper.PostJobMapper
import com.yhh.autopost.feature.post.data.model.PostJobModel
import com.yhh.autopost.feature.post.data.service.PostForegroundService
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostRunStateEntity
import com.yhh.autopost.feature.post.domain.repository.PostRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PostRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tracker: PostRunTracker,
    private val runner: PostRunner,
    private val mapper: PostJobMapper,
    private val json: Json,
) : PostRepository {

    override fun watchRun(): StateFlow<PostRunStateEntity> = tracker.state

    override fun start(job: PostJobEntity) {
        val payload = json.encodeToString(PostJobModel.serializer(), mapper.toModel(job))
        val intent = Intent(context, PostForegroundService::class.java)
            .setAction(PostForegroundService.ACTION_START)
            .putExtra(PostForegroundService.EXTRA_JOB, payload)
        ContextCompat.startForegroundService(context, intent)
    }

    override fun stop() = runner.cancel()

    override fun clear() = tracker.clear()
}
