package com.yhh.autopost.feature.history.data.repository.local

import android.content.Context
import com.yhh.autopost.feature.history.data.mapper.RunRecordMapper
import com.yhh.autopost.feature.history.data.model.RunRecordModel
import com.yhh.autopost.feature.history.domain.entity.RunRecordEntity
import com.yhh.autopost.feature.history.domain.repository.HistoryRepository
import com.yhh.autopost.feature.post.data.repository.local.PostRunTracker
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The run history: one run.json per run folder (next to log.txt and the
 * screenshots), in Android/data/com.yhh.autopost/files/runs/<time>/.
 * RunRecorder keeps the newest 30 folders; this class reads and writes run.json.
 */
@Singleton
class HistoryStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    private val tracker: PostRunTracker,
    private val mapper: RunRecordMapper,
) : HistoryRepository {

    private val root: File get() = File(context.getExternalFilesDir(null) ?: context.filesDir, RUNS_FOLDER)
    private val records = MutableStateFlow<List<RunRecordEntity>>(emptyList())
    private val loaded = AtomicBoolean(false)

    override fun watch(): Flow<List<RunRecordEntity>> =
        records.onStart { if (loaded.compareAndSet(false, true)) reload() }

    override suspend fun get(id: String): RunRecordEntity? = withContext(Dispatchers.IO) { read(File(root, id)) }

    override suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        if (File(root, id).absolutePath != tracker.state.value.runDir || !tracker.state.value.isRunning) {
            File(root, id).deleteRecursively()
        }
        reload()
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        val running = tracker.state.value.takeIf { it.isRunning }?.runDir
        root.listFiles()?.filter { it.isDirectory && it.absolutePath != running }?.forEach { it.deleteRecursively() }
        reload()
    }

    /** Called by PostRunner when a run starts and when it ends. */
    suspend fun save(
        folder: File,
        job: PostJobEntity,
        startedAt: Long,
        settings: Map<PlatformId, List<String>>,
    ) = withContext(Dispatchers.IO) {
        val model = mapper.toModel(folder.name, job, tracker.state.value, startedAt, settings)
        runCatching { File(folder, FILE).writeText(json.encodeToString(RunRecordModel.serializer(), model)) }
        reload()
    }

    private suspend fun reload() = withContext(Dispatchers.IO) {
        records.value = root.listFiles()
            ?.filter { it.isDirectory }
            ?.sortedByDescending { it.name }
            ?.mapNotNull(::read)
            .orEmpty()
    }

    private fun read(folder: File): RunRecordEntity? {
        val file = File(folder, FILE)
        if (!file.exists()) return null
        return runCatching {
            val model = json.decodeFromString(RunRecordModel.serializer(), file.readText())
            val state = tracker.state.value
            mapper.toEntity(model, folder.absolutePath, stillRunning = state.isRunning && state.runDir == folder.absolutePath)
        }.getOrNull()
    }

    companion object {
        const val RUNS_FOLDER = "runs"
        private const val FILE = "run.json"
    }
}
