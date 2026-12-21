package com.yhh.autopost.feature.post.data.repository.local

import android.content.Context
import com.yhh.autopost.feature.post.data.model.LearnedAnswerModel
import com.yhh.autopost.feature.post.data.model.LearnedStepModel
import com.yhh.autopost.feature.post.data.model.LearnedWorkflowModel
import com.yhh.autopost.feature.post.data.model.WorkflowMemoryModel
import com.yhh.autopost.feature.post.data.model.pathKey
import com.yhh.autopost.feature.post.domain.entity.LearnedStepEntity
import com.yhh.autopost.feature.post.domain.entity.LearnedWorkflowEntity
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.repository.WorkflowMemoryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AutoPost's memory of what worked: after every successful run, the screens it
 * went through and what it tapped on each are saved per app and per kind
 * (video / photos), in learned/workflows.json next to the runs folder.
 *
 * The posting engine uses it two ways:
 *  - stuck on a screen where none of the platforms.json words match, it tries
 *    the button that worked on that screen last time (never Post, never Discard)
 *  - when a run fails, it says which remembered button did not show up this
 *    time ("TikTok may have changed this"), so the fix is easy to find
 * And when a run works by a different path than before, the old path is kept
 * as "previous", so Setup can show what the app changed.
 */
@Singleton
class WorkflowMemoryStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) : WorkflowMemoryRepository {

    private val file: File
        get() = File(File(context.getExternalFilesDir(null) ?: context.filesDir, "learned"), "workflows.json")

    private val _all = MutableStateFlow(load())
    private val all: StateFlow<WorkflowMemoryModel> = _all.asStateFlow()

    private val _entities = MutableStateFlow(all.value.workflows.mapNotNull { it.toEntity() })

    override fun watch(): Flow<List<LearnedWorkflowEntity>> = _entities.asStateFlow()

    /** The path that worked last time for [platform] and [kind], or null if nothing was learned yet. */
    fun recall(platform: PlatformId, kind: String): LearnedWorkflowModel? =
        all.value.workflows.firstOrNull { it.app == platform.key && it.kind == kind }

    /**
     * Saves the path of a run that worked. Same path as before: one more
     * success. A different path: the app changed; the old one is kept as previous.
     */
    @Synchronized
    fun remember(platform: PlatformId, kind: String, appVersion: String, steps: List<LearnedStepModel>) {
        if (steps.isEmpty()) return
        val old = recall(platform, kind)
        val now = System.currentTimeMillis()
        val samePath = old != null && old.steps.pathKey() == steps.pathKey()
        val updated = when {
            old == null -> LearnedWorkflowModel(platform.key, kind, appVersion, now, 1, steps)
            samePath -> old.copy(appVersion = appVersion, updatedAt = now, successes = old.successes + 1, steps = steps)
            else -> LearnedWorkflowModel(
                app = platform.key,
                kind = kind,
                appVersion = appVersion,
                updatedAt = now,
                successes = 1,
                steps = steps,
                previousSteps = old.steps,
                changedAt = now,
            )
        }
        save(all.value.copy(workflows = all.value.workflows.filterNot { it.app == platform.key && it.kind == kind } + updated))
    }

    /** The answer that got [platform]'s post through when it asked [question] before, or null. */
    fun answerFor(platform: PlatformId, question: String): LearnedAnswerModel? =
        all.value.answers.firstOrNull { it.app == platform.key && same(it.question, question) }

    /** Saves the answer the person gave, or counts one more use of a known one. */
    @Synchronized
    fun rememberAnswer(platform: PlatformId, question: String, button: String, choices: List<String>) {
        val old = answerFor(platform, question)
        val updated = if (old != null && old.button.equals(button, ignoreCase = true)) {
            old.copy(used = old.used + 1)
        } else {
            LearnedAnswerModel(platform.key, question, button, choices, System.currentTimeMillis())
        }
        val others = all.value.answers.filterNot { it.app == platform.key && same(it.question, question) }
        save(all.value.copy(answers = others + updated))
    }

    @Synchronized
    override fun forget(platform: PlatformId) {
        save(
            all.value.copy(
                workflows = all.value.workflows.filterNot { it.app == platform.key },
                answers = all.value.answers.filterNot { it.app == platform.key },
            ),
        )
    }

    /** Same question, ignoring case, quotes and punctuation (apps change “curly” quotes). */
    private fun same(a: String, b: String) = normal(a) == normal(b)

    private fun normal(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private fun save(model: WorkflowMemoryModel) {
        _all.value = model
        _entities.value = model.workflows.mapNotNull { it.toEntity() }
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(WorkflowMemoryModel.serializer(), model))
        }
    }

    private fun load(): WorkflowMemoryModel = runCatching {
        json.decodeFromString(WorkflowMemoryModel.serializer(), file.readText())
    }.getOrDefault(WorkflowMemoryModel())

    private fun LearnedWorkflowModel.toEntity(): LearnedWorkflowEntity? {
        val platform = PlatformId.entries.firstOrNull { it.key == app } ?: return null
        return LearnedWorkflowEntity(
            platform = platform,
            kind = kind,
            appVersion = appVersion,
            updatedAt = updatedAt,
            successes = successes,
            steps = steps.map { LearnedStepEntity(it.screen, it.action, it.label) },
            previousSteps = previousSteps.map { LearnedStepEntity(it.screen, it.action, it.label) },
            changedAt = changedAt,
        )
    }
}
