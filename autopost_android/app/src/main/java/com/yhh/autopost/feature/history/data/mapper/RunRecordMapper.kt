package com.yhh.autopost.feature.history.data.mapper

import com.yhh.autopost.feature.history.data.model.RunMediaModel
import com.yhh.autopost.feature.history.data.model.RunRecordModel
import com.yhh.autopost.feature.history.data.model.RunResultModel
import com.yhh.autopost.feature.history.data.model.RunStepModel
import com.yhh.autopost.feature.history.domain.entity.RunOutcome
import com.yhh.autopost.feature.history.domain.entity.RunRecordEntity
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostMediaEntity
import com.yhh.autopost.feature.post.domain.entity.PostResultEntity
import com.yhh.autopost.feature.post.domain.entity.PostRunStateEntity
import com.yhh.autopost.feature.post.domain.entity.PostStatus
import com.yhh.autopost.feature.post.domain.entity.PostStepEntity
import com.yhh.autopost.feature.post.domain.entity.RunPhase
import com.yhh.autopost.feature.post.domain.entity.StepLevel
import javax.inject.Inject

class RunRecordMapper @Inject constructor() {

    /** The job + the live run state → what is written to run.json. */
    fun toModel(
        id: String,
        job: PostJobEntity,
        state: PostRunStateEntity,
        startedAt: Long,
        settings: Map<PlatformId, List<String>>,
    ): RunRecordModel {
        val finished = !state.isRunning && state.phase != RunPhase.IDLE
        return RunRecordModel(
            id = id,
            startedAt = startedAt,
            finishedAt = if (finished) System.currentTimeMillis() else null,
            live = job.live,
            media = job.media.map { RunMediaModel(it.uri, it.name, it.isVideo) },
            caption = job.caption,
            hashtags = job.hashtags,
            platforms = job.platforms.map { it.key },
            options = job.options.mapKeys { it.key.key },
            captionOverrides = job.captionOverrides.mapKeys { it.key.key },
            settings = settings.mapKeys { it.key.key },
            outcome = (if (finished) outcomeOf(state) else RunOutcome.RUNNING).name,
            error = state.error,
            results = state.results.map {
                RunResultModel(it.platform.key, it.status.name, it.detail, it.seconds, it.screenshotPath, it.dumpPath)
            },
            steps = state.steps.map { RunStepModel(it.timeMillis, it.level.name, it.text, it.platform?.key) },
        )
    }

    /** [stillRunning]: false turns a run that never finished (app closed) into INTERRUPTED. */
    fun toEntity(m: RunRecordModel, folder: String, stillRunning: Boolean): RunRecordEntity {
        val outcome = enumOr(m.outcome, RunOutcome.FAILED).let {
            if (it == RunOutcome.RUNNING && !stillRunning) RunOutcome.INTERRUPTED else it
        }
        return RunRecordEntity(
            id = m.id,
            startedAt = m.startedAt,
            finishedAt = m.finishedAt,
            live = m.live,
            media = m.media.map { PostMediaEntity(it.uri, it.name, it.isVideo) }.ifEmpty {
                // A run saved before photos were possible: one video.
                listOfNotNull(m.videoUri.takeIf { it.isNotBlank() }?.let { PostMediaEntity(it, m.videoName, true) })
            },
            caption = m.caption,
            hashtags = m.hashtags,
            platforms = m.platforms.mapNotNull(::platformOf),
            options = m.options.mapNotNull { (k, v) -> platformOf(k)?.let { it to v } }.toMap(),
            captionOverrides = m.captionOverrides.mapNotNull { (k, v) -> platformOf(k)?.let { it to v } }.toMap(),
            settings = m.settings.mapNotNull { (k, v) -> platformOf(k)?.let { it to v } }.toMap(),
            outcome = outcome,
            error = m.error,
            results = m.results.mapNotNull { r ->
                val platform = platformOf(r.platform) ?: return@mapNotNull null
                PostResultEntity(platform, enumOr(r.status, PostStatus.FAILED), r.detail, r.seconds, r.screenshot, r.dump)
            },
            steps = m.steps.map {
                PostStepEntity(it.time, enumOr(it.level, StepLevel.INFO), it.text, it.platform?.let(::platformOf))
            },
            folder = folder,
        )
    }

    private fun outcomeOf(state: PostRunStateEntity): RunOutcome {
        val ok = state.results.count { it.status == PostStatus.POSTED || it.status == PostStatus.DRY_RUN }
        val failed = state.results.count { it.status == PostStatus.FAILED }
        return when {
            state.phase == RunPhase.CANCELLED -> RunOutcome.CANCELLED
            state.error != null -> RunOutcome.FAILED
            failed > 0 && ok > 0 -> RunOutcome.PARTIAL
            failed > 0 || ok == 0 -> RunOutcome.FAILED
            else -> RunOutcome.SUCCESS
        }
    }

    private fun platformOf(key: String) = PlatformId.entries.firstOrNull { it.key == key }

    private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback
}
