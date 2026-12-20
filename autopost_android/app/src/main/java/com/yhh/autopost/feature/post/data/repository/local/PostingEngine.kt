package com.yhh.autopost.feature.post.data.repository.local

import android.os.SystemClock
import com.yhh.autopost.core.util.PackageHelper
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostResultEntity
import com.yhh.autopost.feature.post.domain.entity.PostStatus
import com.yhh.autopost.feature.post.domain.entity.StepLevel
import com.yhh.autopost.feature.post.util.PlatformSpec
import com.yhh.autopost.feature.post.util.PlatformSpecs
import com.yhh.autopost.feature.video.domain.entity.PreparedVideoEntity
import com.yhh.autopost.core.accessibility.data.driver.Selector
import com.yhh.autopost.core.accessibility.data.driver.Selector.Companion.rx
import com.yhh.autopost.core.accessibility.data.driver.UiDriver
import com.yhh.autopost.core.accessibility.data.driver.UiDriver.Companion.pause
import com.yhh.autopost.core.accessibility.data.driver.UiNode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

/** Where the engine reports what it is doing (log + loader + overlay + notification). */
interface RunReporter {
    fun log(level: StepLevel, text: String)

    /** What is happening right now; shown in the loader, the pill and the notification. */
    fun status(headline: String, detail: String? = null, progress: Float? = null)
}

/**
 * Posts one video to one app by reacting to whatever screen is showing.
 * A port of the Mac tool's runner.py `_post_one` "look, then act" loop:
 *
 *   every ~1.5 s: read the screen, then do the FIRST thing that applies
 *     1. caption typed + Post button found → stop (dry run) or tap it (live)
 *     2. the app asks where to share       → pick (e.g. "Video")
 *     3. a caption box                      → type the caption
 *     4. a "Next" button                    → tap it
 *     5. a harmless popup ("Not now", "OK") → tap it away
 *     6. the only text box on screen        → type the caption there
 *     nothing → wait (the app may be processing the video)
 *
 *   and give up when: the app closed, the same action repeats 5 times, or time runs out.
 */
class PostingEngine(
    private val driver: UiDriver,
    private val packages: PackageHelper,
    private val recorder: RunRecorder,
    private val report: RunReporter,
) {
    private val genericTextBox = listOf(Selector(className = rx(PlatformSpecs.TEXT_BOX)))

    suspend fun post(spec: PlatformSpec, video: PreparedVideoEntity, text: String, job: PostJobEntity): PostResultEntity {
        val started = SystemClock.elapsedRealtime()
        val result = try {
            postOnce(spec, video, text, job)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(spec, "unexpected error: ${e.message ?: e::class.java.simpleName}")
        }
        return result.copy(seconds = (SystemClock.elapsedRealtime() - started) / 1000.0)
    }

    private suspend fun postOnce(
        spec: PlatformSpec,
        video: PreparedVideoEntity,
        text: String,
        job: PostJobEntity,
    ): PostResultEntity {
        val name = spec.id.label
        report.log(StepLevel.STEP, "checking $name")
        val pkg = spec.packages.firstOrNull(packages::isInstalled)
        if (pkg == null) {
            report.log(StepLevel.WARN, "not installed (looked for ${spec.packages.joinToString()}), skipping")
            return PostResultEntity(spec.id, PostStatus.SKIPPED, "not installed")
        }
        report.log(StepLevel.INFO, "app: $pkg")

        val offered = packages.shareTargets(pkg, video.mime)
        val component = spec.shareComponents.firstOrNull { it in offered }
        report.log(StepLevel.INFO, "share screen: ${component?.substringAfterLast('.') ?: "app default"}")

        report.log(StepLevel.STEP, "opening $name with the video attached (${video.mime})")
        report.status("$name · opening the app with the video")
        driver.home()
        pause()
        driver.share(video.uri, video.mime, pkg, component)
        pause(2500, 4000)

        val timeoutMs = job.timeoutSeconds * 1000L
        val end = SystemClock.elapsedRealtime() + timeoutMs
        val openedAt = SystemClock.elapsedRealtime()
        val home = packages.homePackage()
        var typed = false
        var seenApp = false
        var lastAction: String? = null
        var repeats = 0
        var lastScreen: String? = null
        var lastWaitNote: String? = null

        fun waitNote(msg: String) {
            report.status("$name · waiting", msg)
            val key = msg.substringBefore(". Gives up")
            if (key != lastWaitNote) {
                lastWaitNote = key
                report.log(StepLevel.INFO, key)
            }
        }

        while (SystemClock.elapsedRealtime() < end) {
            currentCoroutineContext().ensureActive()

            // Which screen are we on? Log it once each time it changes.
            val current = driver.currentPackage()
            seenApp = seenApp || current == pkg
            if (home != null && current == home && (seenApp || SystemClock.elapsedRealtime() - openedAt > 10_000)) {
                return fail(spec, "the app closed and the phone is on the home screen (often: it could not read the video)")
            }
            val onScreen = driver.nodes()
            val screen = "$current/${driver.screenName()}"
            if (screen != lastScreen) {
                lastScreen = screen
                lastWaitNote = null
                val buttons = driver.screenButtons(onScreen = onScreen).joinToString().ifEmpty { "(none yet)" }
                report.log(StepLevel.INFO, "screen: ${driver.screenName()}  buttons: $buttons")
            }

            var action: String? = null
            val postButton = if (typed) driver.find(spec.postButton, onScreen) else null

            if (postButton != null) {
                if (!postButton.isEnabled) {
                    waitNote("'${postButton.label}' is greyed out, $name is still processing the video")
                    delay(2000)
                    continue
                }
                driver.hideKeyboard()
                val button = driver.find(spec.postButton) ?: postButton
                val (shot, dump) = recorder.saveDebug(driver, "${spec.id.key}_ready")
                report.log(StepLevel.OK, "ready to post: caption typed, '${button.label}' button found")
                if (!job.live) {
                    report.log(StepLevel.OK, "DRY RUN: stopped before tapping '${button.label}'. Nothing was posted.")
                    driver.home()
                    return PostResultEntity(spec.id, PostStatus.DRY_RUN, "stopped before '${button.label}'", 0.0, shot, dump)
                }
                report.log(StepLevel.STEP, "tapping '${button.label}' (LIVE)")
                driver.click(button)
                for (left in job.postWaitSeconds downTo 1) {
                    report.status("$name · uploading", "Keep the phone on. Checking again in ${left}s", 1f - left / job.postWaitSeconds.toFloat())
                    delay(1000)
                }
                val (after, afterDump) = recorder.saveDebug(driver, "${spec.id.key}_after")
                val now = driver.nodes()
                if (driver.find(spec.postButton, now) != null && driver.find(spec.captionField, now) != null) {
                    return fail(spec, "still on the post screen after tapping '${button.label}'")
                }
                report.log(StepLevel.OK, "posted")
                driver.home()
                return PostResultEntity(spec.id, PostStatus.POSTED, "posted", 0.0, after, afterDump)
            }

            val choose = driver.find(spec.choose, onScreen)
            val caption = if (!typed && choose == null) driver.find(spec.captionField, onScreen) else null
            val next = if (choose == null && caption == null) driver.find(spec.nextButton, onScreen) else null
            val dismiss = if (choose == null && caption == null && next == null) driver.find(spec.dismiss, onScreen) else null
            val anyBox = if (!typed && choose == null && caption == null && next == null && dismiss == null) {
                driver.find(genericTextBox, onScreen)
            } else {
                null
            }

            when {
                choose != null -> {
                    action = "tap '${choose.label}' (the app asks where to share)"
                    driver.click(choose)
                }
                caption != null -> {
                    typed = typeCaption(spec, caption, text)
                    if (!typed) return fail(spec, "caption did not appear in the text field")
                    action = "type caption"
                }
                next != null -> {
                    action = "tap '${next.label}' (go to the next screen)"
                    driver.click(next)
                }
                dismiss != null -> {
                    action = "tap '${dismiss.label}' (close a popup)"
                    driver.click(dismiss)
                }
                anyBox != null -> {
                    // Last resort: the only text box on a screen with nothing else to do.
                    report.log(StepLevel.WARN, "no caption box found by name, using the only text box on screen")
                    typed = typeCaption(spec, anyBox, text)
                    if (!typed) return fail(spec, "caption did not appear in the text field")
                    action = "type caption (generic box)"
                }
            }

            if (action != null) {
                lastWaitNote = null
                if (!action.startsWith("type caption")) {
                    report.log(StepLevel.STEP, action)
                    report.status("$name · ${action.substringBefore(" (")}")
                }
                repeats = if (action == lastAction) repeats + 1 else 0
                lastAction = action
                if (repeats >= 4) return fail(spec, "stuck repeating: $action")
                pause()
            } else {
                val left = (end - SystemClock.elapsedRealtime()) / 1000
                val appSays = driver.statusText(onScreen)
                val msg = if (typed) {
                    "caption done, waiting for the ${names(spec.postButton)} button (the app may still be processing or checking the video)"
                } else {
                    "nothing to tap yet, waiting for the screen to change"
                }
                waitNote("$msg${if (appSays.isNotEmpty()) ". App says: $appSays" else ""}. Gives up in ${left}s")
                delay(1500)
            }
        }

        val what = if (typed) "the ${names(spec.postButton)} button never appeared" else "nothing to tap"
        return fail(spec, "timed out after ${job.timeoutSeconds}s: $what")
    }

    private suspend fun typeCaption(spec: PlatformSpec, box: UiNode, text: String): Boolean {
        val preview = text.replace("\n", " ⏎ ")
        report.log(StepLevel.STEP, "typing caption: \"${preview.take(60)}${if (preview.length > 60) "…" else ""}\"")
        report.status("${spec.id.label} · typing the caption", preview.take(60))
        val ok = driver.typeInto(box, text)
        if (ok) {
            report.log(StepLevel.OK, "caption is in the box")
            report.status("${spec.id.label} · closing the keyboard")
            driver.hideKeyboard()
        }
        return ok
    }

    private suspend fun fail(spec: PlatformSpec, why: String): PostResultEntity {
        val (shot, dump) = recorder.saveDebug(driver, "${spec.id.key}_failed")
        recorder.saveLogcat("${spec.id.key}_logcat")
        report.log(StepLevel.FAIL, "${spec.id.label} FAILED: $why")
        shot?.let { report.log(StepLevel.INFO, "screen saved: $it") }
        dump?.let { report.log(StepLevel.INFO, "button list: $it") }
        return PostResultEntity(spec.id, PostStatus.FAILED, why, 0.0, shot, dump)
    }

    /** "'Post'/'Share now'" from the selectors, for messages. */
    private fun names(selectors: List<Selector>) = selectors.firstOrNull()?.describe() ?: "post"
}
