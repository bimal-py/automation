package com.yhh.autopost.feature.post.data.repository.local

import com.yhh.autopost.core.error.AppErrorHandler
import com.yhh.autopost.core.error.PermissionException
import com.yhh.autopost.core.util.DeviceHelper
import com.yhh.autopost.core.util.PackageHelper
import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostResultEntity
import com.yhh.autopost.feature.post.domain.entity.RunPhase
import com.yhh.autopost.feature.post.domain.entity.StepLevel
import com.yhh.autopost.feature.post.domain.entity.TaskStatus
import com.yhh.autopost.feature.post.util.PlatformSpecs
import com.yhh.autopost.feature.video.domain.usecase.PrepareVideoUseCase
import com.yhh.autopost.feature.video.domain.usecase.PrepareVideoUseCaseParams
import com.yhh.autopost.core.accessibility.data.driver.UiDriver
import com.yhh.autopost.core.accessibility.data.service.AccessibilityBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One whole run (the Mac tool's `post` command):
 *   new run folder → prepare the video → each app in turn, with a pause
 *   between → results. Called by PostForegroundService.
 */
@Singleton
class PostRunner @Inject constructor(
    private val tracker: PostRunTracker,
    private val recorder: RunRecorder,
    private val bridge: AccessibilityBridge,
    private val packages: PackageHelper,
    private val device: DeviceHelper,
    private val prepareVideo: PrepareVideoUseCase,
) {
    @Volatile private var active: Job? = null

    val isRunning: Boolean get() = active?.isActive == true

    /** The "Stop" button: cancels the run wherever it is (between two steps). */
    fun cancel() {
        active?.cancel()
    }

    suspend fun run(job: PostJobEntity) {
        active = currentCoroutineContext()[Job]
        val runDir = recorder.start()
        tracker.begin(job, runDir.absolutePath)
        val driver = bridge.driverOrNull()
        val reporter = Reporter(driver)

        reporter.log(StepLevel.STEP, "AutoPost run: ${if (job.live) "LIVE (will really post)" else "DRY RUN (stops before Post)"}")
        reporter.log(StepLevel.INFO, "apps: ${job.platforms.joinToString { it.label }}")
        reporter.log(StepLevel.INFO, "caption: ${job.fullCaption().replace("\n", " ⏎ ")}")
        reporter.log(StepLevel.INFO, "run folder: $runDir")

        if (driver == null) {
            reporter.log(StepLevel.FAIL, "the accessibility service is off: Setup > 'AutoPost poster'")
            tracker.finish(error = "Accessibility is off. Open Setup and switch on 'AutoPost poster'.")
            return
        }

        try {
            // 1. Video
            tracker.phase(RunPhase.PREPARING_VIDEO)
            tracker.video(TaskStatus.RUNNING, "reading")
            reporter.log(StepLevel.STEP, "preparing the video")
            var lastMessage = ""
            val video = prepareVideo(
                PrepareVideoUseCaseParams(job.videoUri) { p ->
                    reporter.status("Preparing the video", p.message, p.fraction)
                    tracker.video(TaskStatus.RUNNING, p.message)
                    val key = p.message.substringBefore("…")
                    if (key != lastMessage) {
                        lastMessage = key
                        reporter.log(StepLevel.INFO, p.message)
                    }
                },
            )
            val how = when {
                video.reused -> "reused from an earlier run"
                video.converted -> "converted from ${video.sourceInfo}"
                else -> "used as it is (${video.sourceInfo})"
            }
            tracker.video(TaskStatus.DONE, how)
            reporter.log(StepLevel.OK, "video ready: ${video.displayName} ($how)")

            // 2. Apps, one after another
            tracker.phase(RunPhase.POSTING)
            val text = job.fullCaption()
            job.platforms.forEachIndexed { index, platform ->
                if (index > 0 && job.gapSeconds > 0) {
                    for (left in job.gapSeconds downTo 1) {
                        reporter.status("Pause before ${platform.label}", "Next app in ${left}s", 1f - left / job.gapSeconds.toFloat())
                        delay(1000)
                    }
                }
                waitForUnlockedScreen(reporter)
                tracker.platform(platform, TaskStatus.RUNNING, "working")
                val engine = PostingEngine(driver, packages, recorder, reporter.forPlatform(platform))
                val result = engine.post(PlatformSpecs.of(platform), video, text, job)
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

    /** Sends every message to log.txt, the live state, and the floating pill. */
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
            driver?.showStatus("AutoPost · $headline", detail)
        }

        fun forPlatform(p: PlatformId) = Reporter(driver, p)
    }

    private companion object {
        const val UNLOCK_WAIT_SECONDS = 60
    }
}
