package com.yhh.autopost.feature.post.data.repository.local

import com.yhh.autopost.core.vision.ScreenTextReader
import com.yhh.autopost.core.accessibility.data.driver.UiDriver
import com.yhh.autopost.core.accessibility.data.service.AccessibilityBridge
import com.yhh.autopost.core.error.AppErrorHandler
import com.yhh.autopost.core.error.PermissionException
import com.yhh.autopost.core.util.DeviceHelper
import com.yhh.autopost.core.util.PackageHelper
import com.yhh.autopost.feature.history.data.repository.local.HistoryStore
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostResultEntity
import com.yhh.autopost.feature.post.domain.entity.RunPhase
import com.yhh.autopost.feature.post.domain.entity.StepLevel
import com.yhh.autopost.feature.post.domain.entity.TaskStatus
import com.yhh.autopost.feature.post.domain.entity.describeMedia
import com.yhh.autopost.feature.media.domain.usecase.PrepareMediaUseCase
import com.yhh.autopost.feature.media.domain.usecase.PrepareMediaUseCaseParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One whole run (the Mac tool's `post` command):
 *   new run folder → prepare the photos / videos → each app in turn, with a pause
 *   between → results. Called by PostForegroundService.
 */
@Singleton
class PostRunner @Inject constructor(
    private val tracker: PostRunTracker,
    private val recorder: RunRecorder,
    private val bridge: AccessibilityBridge,
    private val packages: PackageHelper,
    private val device: DeviceHelper,
    private val prepareMedia: PrepareMediaUseCase,
    private val config: PlatformConfigStore,
    private val history: HistoryStore,
    private val memory: WorkflowMemoryStore,
    private val textReader: ScreenTextReader,
) {
    @Volatile
    private var active: Job? = null

    val isRunning: Boolean get() = active?.isActive == true

    /** The "Stop" button: cancels the run wherever it is (between two steps). */
    fun cancel() {
        active?.cancel()
    }

    suspend fun run(job: PostJobEntity) {
        active = currentCoroutineContext()[Job]
        val runDir = recorder.start()
        val startedAt = System.currentTimeMillis()
        tracker.begin(job, runDir.absolutePath)
        // The History tab: saved now (shows as running) and again at the end, whatever happens.
        val settings = settingsInWords(job)
        history.save(runDir, job, startedAt, settings)
        try {
            execute(job, runDir)
        } finally {
            withContext(NonCancellable) { history.save(runDir, job, startedAt, settings) }
        }
    }

    /** "Who can watch: Only you" for each chosen setting, so the history reads well even if platforms.json changes. */
    private fun settingsInWords(job: PostJobEntity): Map<PlatformId, List<String>> {
        val config = this.config.watch().value
        return job.options.mapValues { (platform, values) ->
            config.platform(platform)?.options.orEmpty().mapNotNull { o ->
                values[o.id]?.let { "${o.label}: ${o.valueLabel(it)}" }
            }
        }.filterValues { it.isNotEmpty() }
    }

    private suspend fun execute(job: PostJobEntity, runDir: File) {
        val driver = bridge.driverOrNull()
        val reporter = Reporter(driver)

        reporter.log(
            StepLevel.STEP,
            "AutoPost run: ${if (job.live) "LIVE (will really post)" else "DRY RUN (stops before Post)"}",
        )
        reporter.log(StepLevel.INFO, "apps: ${job.platforms.joinToString { it.label }}")
        reporter.log(StepLevel.INFO, "media: ${job.media.joinToString { it.name.ifBlank { it.uri } }}")
        reporter.log(StepLevel.INFO, "caption: ${job.fullCaption().replace("\n", " ⏎ ")}")
        job.captionOverrides.filterValues { it.isNotBlank() }.forEach { (platform, _) ->
            reporter.log(StepLevel.INFO, "${platform.label} caption: ${job.fullCaption(platform).replace("\n", " ⏎ ")}")
        }
        reporter.log(StepLevel.INFO, "run folder: $runDir")

        if (driver == null) {
            reporter.log(StepLevel.FAIL, "the accessibility service is off: Setup > 'AutoPost poster'")
            tracker.finish(error = "Accessibility is off. Open Setup and switch on 'AutoPost poster'.")
            return
        }

        try {
            // 1. Photos and videos, in order. Each is checked, and converted / copied only if it must be.
            tracker.phase(RunPhase.PREPARING_MEDIA)
            tracker.media(TaskStatus.RUNNING, "reading")
            reporter.log(StepLevel.STEP, "preparing ${describeMedia(job.photoCount, job.videoCount)}")
            val media = job.media.mapIndexed { index, item ->
                val prefix = if (job.media.size > 1) "${index + 1}/${job.media.size} · " else ""
                var lastMessage = ""
                val prepared = prepareMedia(
                    PrepareMediaUseCaseParams(item.uri) { p ->
                        reporter.status("Preparing ${if (item.isVideo) "the video" else "the photo"}", prefix + p.message, p.fraction)
                        tracker.media(TaskStatus.RUNNING, prefix + p.message)
                        val key = p.message.substringBefore("…")
                        if (key != lastMessage) {
                            lastMessage = key
                            reporter.log(StepLevel.INFO, prefix + p.message)
                        }
                    },
                )
                val how = when {
                    prepared.original -> "the phone's own file, no copy (${prepared.sourceInfo})"
                    prepared.reused -> "reused from an earlier run"
                    prepared.converted -> "converted from ${prepared.sourceInfo}"
                    else -> "used as it is (${prepared.sourceInfo})"
                }
                reporter.log(StepLevel.OK, "${prefix}ready: ${prepared.displayName} ($how)")
                prepared
            }
            tracker.media(TaskStatus.DONE, "${describeMedia(job.photoCount, job.videoCount)} ready")

            // 2. Apps, one after another
            tracker.phase(RunPhase.POSTING)
            job.platforms.forEachIndexed { index, platform ->
                // Pause between apps only after a real post (its upload is still starting); a dry run goes straight on.
                if (index > 0 && job.live && job.gapSeconds > 0) {
                    for (left in job.gapSeconds downTo 1) {
                        reporter.status(
                            "Pause before ${platform.label}",
                            "Next app in ${left}s",
                            1f - left / job.gapSeconds.toFloat(),
                        )
                        delay(1000)
                    }
                }
                // Android can switch the service off mid-run (reinstall, crash, phone settings).
                if (!driver.isConnected) throw PermissionException(ACCESSIBILITY_OFF_MID_RUN)
                waitForUnlockedScreen(reporter)
                tracker.platform(platform, TaskStatus.RUNNING, "working")
                val engine = PostingEngine(driver, packages, recorder, reporter.forPlatform(platform), memory, textReader)
                val spec = config.spec(platform)
                // Reddit's title: caption only, one line, 300 characters (platforms.json captionRules).
                val text = spec.captionRules.shape(job.captionFor(platform), job.tagLine)
                val result = engine.post(spec, media, text, job)
                tracker.result(result)
                recorder.appendResult(result.toJson())
            }
            reporter.log(StepLevel.OK, "run finished")
            tracker.finish()
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                reporter.log(StepLevel.WARN, "stopped by you")
                tracker.finish(cancelled = true)
            }
            throw e
        } catch (e: Exception) {
            val message = AppErrorHandler.getErrorMessage(e)
            reporter.log(StepLevel.FAIL, "run failed: $message")
            recorder.saveDebug(driver, "run_failed")
            recorder.saveLogcat()
            tracker.finish(error = message)
        } finally {
            driver.hideStatus()
            active = null
        }
    }

    /**
     * Taps need a lit, unlocked screen. The overlay keeps the screen on, but if
     * it got locked anyway (power button, smart lock), give the user a minute to
     * unlock it before failing with a clear message.
     */
    private suspend fun waitForUnlockedScreen(reporter: Reporter) {
        if (device.isScreenOnAndUnlocked()) return
        reporter.log(StepLevel.WARN, "the phone is locked: unlock it to continue")
        repeat(UNLOCK_WAIT_SECONDS) {
            delay(1000)
            if (device.isScreenOnAndUnlocked()) return
        }
        throw PermissionException("The phone was locked. Unlock it and keep the screen on during a run.")
    }

    private fun PostResultEntity.toJson(): String = buildJsonObject {
        put("platform", platform.key)
        put("status", status.name.lowercase())
        put("detail", detail)
        put("seconds", seconds)
        put("screenshot", screenshotPath)
        put("time", System.currentTimeMillis())
    }.toString()

    /** Sends every message to log.txt, the live state, and the full-screen loader over other apps. */
    private inner class Reporter(
        private val driver: UiDriver?,
        private val platform: PlatformId? = null,
    ) : RunReporter {
        override fun log(level: StepLevel, text: String) {
            val prefix = platform?.let { "[${it.key}] " }.orEmpty()
            recorder.log("${level.symbol} $prefix$text")
            tracker.step(level, text, platform)
        }

        override fun status(headline: String, detail: String?, progress: Float?) {
            tracker.status(headline, detail, progress)
            // The loader's Stop button = the notification's Stop: cancel the run.
            driver?.showStatus(headline, detail, progress, onStop = this@PostRunner::cancel)
        }

        fun forPlatform(p: PlatformId) = Reporter(driver, p)
    }

    private companion object {
        const val UNLOCK_WAIT_SECONDS = 60
        const val ACCESSIBILITY_OFF_MID_RUN =
            "Accessibility was switched off during the run. Open Setup and switch on 'AutoPost poster' again."
    }
}
