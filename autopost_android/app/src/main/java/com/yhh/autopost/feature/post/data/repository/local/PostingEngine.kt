package com.yhh.autopost.feature.post.data.repository.local

import android.os.SystemClock
import com.yhh.autopost.core.util.PackageHelper
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostResultEntity
import com.yhh.autopost.feature.post.domain.entity.PostStatus
import com.yhh.autopost.feature.post.domain.entity.StepLevel
import com.yhh.autopost.feature.post.domain.entity.describeMedia
import com.yhh.autopost.feature.post.data.model.LearnedStepModel
import com.yhh.autopost.feature.post.data.model.LearnedWorkflowModel
import com.yhh.autopost.feature.post.data.model.pathKey
import com.yhh.autopost.feature.post.util.PlatformSpecs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.yhh.autopost.feature.post.util.PlatformSpec
import com.yhh.autopost.feature.media.domain.entity.PreparedMediaEntity
import com.yhh.autopost.core.accessibility.data.driver.Selector
import com.yhh.autopost.core.accessibility.data.driver.SharedItem
import com.yhh.autopost.core.accessibility.data.driver.shareType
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
 * Posts the photos / videos to one app by reacting to whatever screen is showing.
 * A port of the Mac tool's runner.py `_post_one` "look, then act" loop:
 *
 *   every ~1.5 s: read the screen, then do the FIRST thing that applies
 *     0. caption typed + Post button found, first time → set the app's chosen
 *        settings (PlatformOptionApplier: "Who can watch", "Allow comments"...)
 *     1. caption typed + Post button found → stop (dry run) or tap it (live)
 *     2. the app asks where to share       → pick (e.g. "Video")
 *     3. a caption box                      → type the caption
 *     4. a "Next" button                    → tap it
 *     5. a harmless popup ("Not now", "OK") → tap it away
 *     6. the only text box on screen        → type the caption there
 *     nothing → wait (the app may be processing the upload)
 *
 *     still nothing for a while → the button that worked on this screen last time
 *        (WorkflowMemoryStore: never Post, never Discard)
 *
 *   and give up when: the app closed, the same action repeats 5 times, or time runs out.
 *
 * Every run that works is remembered (screens + taps). When a run fails, the
 * log says which remembered button did not show up: what the app changed.
 */
class PostingEngine(
    private val driver: UiDriver,
    private val packages: PackageHelper,
    private val recorder: RunRecorder,
    private val report: RunReporter,
    private val memory: WorkflowMemoryStore,
) {
    private val settings = PlatformOptionApplier(driver, report)

    /** What worked last time for this app and kind of post (null: nothing learned yet). */
    private var recalled: LearnedWorkflowModel? = null

    /** This run's path so far, saved to the memory if the run works. */
    private val learnedSteps = ArrayList<LearnedStepModel>()

    /** Every button label seen in this run (lower case), to tell what is missing compared to last time. */
    private val labelsSeen = HashSet<String>()

    suspend fun post(
        spec: PlatformSpec,
        media: List<PreparedMediaEntity>,
        text: String,
        job: PostJobEntity,
    ): PostResultEntity {
        val started = SystemClock.elapsedRealtime()
        val result = try {
            postOnce(spec, media, text, job)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(spec, "unexpected error: ${e.message ?: e::class.java.simpleName}")
        }
        return result.copy(seconds = (SystemClock.elapsedRealtime() - started) / 1000.0)
    }

    private suspend fun postOnce(
        spec: PlatformSpec,
        media: List<PreparedMediaEntity>,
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

        // Can this app take these items in one post? (platforms.json "media")
        val photos = media.count { !it.isVideo }
        val videos = media.count { it.isVideo }
        val chosen = describeMedia(photos, videos)
        spec.media.problem(photos, videos)?.let { why ->
            if (job.ignoreMediaRules) {
                report.log(StepLevel.WARN, "$name $why ($chosen chosen), trying anyway (test run)")
            } else {
                report.log(StepLevel.WARN, "$name $why ($chosen chosen), skipping")
                return PostResultEntity(spec.id, PostStatus.SKIPPED, "$why ($chosen chosen)")
            }
        }

        val items = media.map { SharedItem(it.uri, it.mime) }
        val type = shareType(items.map { it.mime })
        // Also ask with the general type ("image/*"): some share screens only list that
        // (Instagram's several-items screen), and would be missed with "image/jpeg".
        val general = items.map { if (it.mime.startsWith("video/")) "video/*" else "image/*" }.distinct()
        val offered = (listOf(type) + general).distinct()
            .flatMap { packages.shareTargets(pkg, it, multiple = items.size > 1) }
            .distinct()
        // One video: the app's video screen (Instagram: Reels). Photos or several items: its post screen.
        val preferred = when {
            items.size > 1 -> spec.multiShareComponents
            videos == 1 -> spec.shareComponents
            else -> spec.photoShareComponents
        }
        // Several items: Android may not list a screen that takes them (Instagram's multi-photo
        // screen only shows up for the shell). Named in platforms.json and present: open it directly.
        val unlisted = if (items.size > 1 && preferred.none { it in offered }) {
            preferred.firstOrNull(packages::hasActivity)
        } else {
            null
        }
        val component = preferred.firstOrNull { it in offered } ?: unlisted
        if (unlisted != null) report.log(StepLevel.INFO, "${unlisted.substringAfterLast('.')} is not listed by Android for this type; opening it directly")
        report.log(StepLevel.INFO, "share screen: ${component?.substringAfterLast('.') ?: "app default"}")
        if (component == null) {
            report.log(StepLevel.INFO, "$name offers: ${offered.joinToString { it.substringAfterLast('.') }.ifEmpty { "nothing for this type" }}")
        }

        report.log(StepLevel.STEP, "opening $name with $chosen attached ($type)")
        report.status("$name · opening the app with $chosen")
        driver.home()
        pause()
        driver.share(items, pkg, component)
        pause(2500, 4000)

        // Apps take a different path for each of these, so each is remembered on its own.
        val kind = when {
            items.size == 1 && videos == 0 -> "photo"
            items.size == 1 -> "video"
            videos == 0 -> "photos"
            else -> "mixed"
        }
        val appVersion = packages.versionName(pkg)
        recalled = memory.recall(spec.id, kind)
        recalled?.let {
            report.log(
                StepLevel.INFO,
                "remembered from ${day(it.updatedAt)} (${it.successes} run(s) OK): ${path(it.steps)}",
            )
        }
        var idleLoops = 0

        val timeoutMs = job.timeoutSeconds * 1000L
        val end = SystemClock.elapsedRealtime() + timeoutMs
        val openedAt = SystemClock.elapsedRealtime()
        val home = packages.homePackage()
        var typed = false
        var settingsDone = false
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
            if (!driver.isConnected) {
                return fail(spec, "accessibility was switched off during the run (reinstall, crash, or the phone turned it off)")
            }

            // Which screen are we on? Log it once each time it changes.
            val current = driver.currentPackage()
            seenApp = seenApp || current == pkg
            if (home != null && current == home && (seenApp || SystemClock.elapsedRealtime() - openedAt > 10_000)) {
                return fail(spec, "the app closed and the phone is on the home screen (often: it could not read the photos / video)")
            }
            val onScreen = driver.nodes()
            val buttonsNow = driver.screenButtons(limit = 40, onScreen = onScreen)
            buttonsNow.forEach { labelsSeen += it.lowercase() }
            fun learn(action: String, label: String) {
                val last = learnedSteps.lastOrNull()
                if (last?.action == action && last.label == label) return // the same tap again (it did not take)
                learnedSteps += LearnedStepModel(driver.screenName(), buttonsNow.take(8), action, label)
            }
            val screen = "$current/${driver.screenName()}"
            if (screen != lastScreen) {
                lastScreen = screen
                lastWaitNote = null
                val buttons = driver.screenButtons(onScreen = onScreen).joinToString().ifEmpty { "(none yet)" }
                report.log(StepLevel.INFO, "screen: ${driver.screenName()}  buttons: $buttons")
            }

            var action: String? = null
            val postButton = if (typed) driver.find(spec.postButton, onScreen) else null

            // The post screen is reached: set the app's chosen settings once, then look again.
            if (postButton != null && !settingsDone) {
                settingsDone = true
                val problem = settings.apply(spec, job.options[spec.id].orEmpty())
                if (problem != null) return fail(spec, problem)
                if (job.options[spec.id].orEmpty().isNotEmpty()) learn("settings", "settings")
                continue
            }

            if (postButton != null) {
                if (!postButton.isEnabled) {
                    waitNote("'${postButton.label}' is greyed out, $name is still processing the upload")
                    delay(2000)
                    continue
                }
                driver.hideKeyboard()
                val button = driver.find(spec.postButton) ?: postButton
                val (shot, dump) = recorder.saveDebug(driver, "${spec.id.key}_ready")
                report.log(StepLevel.OK, "ready to post: caption typed, '${button.label}' button found")
                learn("post", button.label)
                if (!job.live) {
                    report.log(StepLevel.OK, "DRY RUN: stopped before tapping '${button.label}'. Nothing was posted.")
                    rememberPath(spec, kind, appVersion)
                    driver.home()
                    return PostResultEntity(spec.id, PostStatus.DRY_RUN, "stopped before '${button.label}'", 0.0, shot, dump)
                }
                report.log(StepLevel.STEP, "tapping '${button.label}' (LIVE)")
                driver.click(button)
                return afterPost(spec, pkg, name, job, kind, appVersion)
            }

            val choose = driver.find(spec.choose, onScreen)
            val caption = if (!typed && choose == null) driver.find(spec.captionField, onScreen) else null
            val next = if (choose == null && caption == null) driver.find(spec.nextButton, onScreen) else null
            val dismiss = if (choose == null && caption == null && next == null) driver.find(spec.dismiss, onScreen) else null
            val anyBox = if (!typed && choose == null && caption == null && next == null && dismiss == null) {
                driver.find(spec.textBox, onScreen)
            } else {
                null
            }

            when {
                choose != null -> {
                    action = "tap '${choose.label}' (the app asks where to share)"
                    learn("choose", choose.label)
                    driver.click(choose)
                }
                caption != null -> {
                    learn("caption", "caption")
                    typed = typeCaption(spec, caption, text)
                    if (!typed) return fail(spec, "caption did not appear in the text field")
                    action = "type caption"
                }
                next != null -> {
                    action = "tap '${next.label}' (go to the next screen)"
                    learn("next", next.label)
                    driver.click(next)
                }
                dismiss != null -> {
                    action = "tap '${dismiss.label}' (close a popup)"
                    learn("dismiss", dismiss.label)
                    driver.click(dismiss)
                }
                anyBox != null -> {
                    // Last resort: the only text box on a screen with nothing else to do.
                    report.log(StepLevel.WARN, "no caption box found by name, using the only text box on screen")
                    learn("caption", "caption")
                    typed = typeCaption(spec, anyBox, text)
                    if (!typed) return fail(spec, "caption did not appear in the text field")
                    action = "type caption (generic box)"
                }
                // platforms.json has no word for this screen: after a short wait, try what worked here last time.
                idleLoops >= 2 -> {
                    val remembered = rememberedTap(onScreen, buttonsNow)
                    val question = if (remembered == null) findQuestion(onScreen, pkg) else null
                    if (remembered != null) {
                        val (step, node) = remembered
                        action = "tap '${step.label}' (remembered: it worked on this screen on ${day(recalled?.updatedAt ?: 0)})"
                        learn(step.action, step.label)
                        driver.click(node)
                    } else if (question != null) {
                        // A question before our Post tap may be about something else (even an
                        // earlier post), so it is never answered for the person and never remembered.
                        val tapped = askPerson(spec, pkg, name, question, beforePost = true)
                            ?: return fail(spec, "$name asked $question before the post screen and it was not answered within ${ANSWER_WAIT_SECONDS}s")
                        action = "you answered '$tapped'"
                    }
                }
            }
            idleLoops = if (action == null) idleLoops + 1 else 0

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
                    "caption done, waiting for the ${names(spec.postButton)} button (the app may still be processing or checking the upload)"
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

    /**
     * After the live Post tap. Posted only when the app has left its post
     * screen AND is not asking anything. A question ("Confirm that Everyone
     * can see your post") is answered from platforms.json "confirm", or with
     * the answer the person gave last time. A new question is never guessed:
     * the person answers it on the phone, and that answer is remembered once
     * the post goes through.
     */
    private suspend fun afterPost(
        spec: PlatformSpec,
        pkg: String,
        name: String,
        job: PostJobEntity,
        kind: String,
        appVersion: String,
    ): PostResultEntity {
        val limitMs = job.postWaitSeconds * 1000L
        var waitFrom = SystemClock.elapsedRealtime()
        var clearChecks = 0
        var personAnswer: Pair<AppQuestion, String>? = null
        val answeredByUs = HashSet<String>()
        while (SystemClock.elapsedRealtime() - waitFrom < limitMs) {
            delay(1000)
            currentCoroutineContext().ensureActive()
            val now = driver.nodes()
            val onPostScreen = driver.find(spec.postButton, now) != null && driver.find(spec.captionField, now) != null
            val question = if (onPostScreen) null else findQuestion(now, pkg)
            when {
                onPostScreen -> {
                    clearChecks = 0
                    personAnswer?.let { (q, tapped) ->
                        // e.g. "Change": the app went back to the post screen. The post is theirs to finish.
                        val (shot, dump) = recorder.saveDebug(driver, "${spec.id.key}_after")
                        report.log(StepLevel.WARN, "you tapped '$tapped', so $name went back to the post screen. NOT posted: it is open on the phone for you.")
                        return PostResultEntity(spec.id, PostStatus.FAILED, "not posted: you chose '$tapped' when $name asked “${q.title}”", 0.0, shot, dump)
                    }
                    val left = (limitMs - (SystemClock.elapsedRealtime() - waitFrom)) / 1000
                    report.status("$name · posting", "Waiting for $name to take the post. Gives up in ${left}s")
                }
                question != null -> {
                    clearChecks = 0
                    if (question.title in answeredByUs) continue // our tap is still closing it
                    val fromJson = question.answerFrom(spec.confirm)
                    val learned = memory.answerFor(spec.id, question.title)
                    val fromMemory = learned?.let { a -> question.buttons.firstOrNull { it.label.equals(a.button, ignoreCase = true) } }
                    val answer = fromJson ?: fromMemory
                    if (answer != null) {
                        val why = if (fromJson != null) "from platforms.json" else "your answer from ${day(learned?.learnedAt ?: 0)}"
                        report.log(StepLevel.STEP, "$name asks “${question.title}” → tap '${answer.label}' ($why)")
                        driver.click(answer)
                        if (fromJson == null) memory.rememberAnswer(spec.id, question.title, answer.label, question.labels)
                        answeredByUs += question.title
                    } else {
                        val tapped = askPerson(spec, pkg, name, question)
                            ?: return fail(
                                spec,
                                "$name asked “${question.title}” (${question.labels.joinToString(" / ")}) and it was not answered " +
                                    "within ${ANSWER_WAIT_SECONDS}s. NOT posted: the question is still open on the phone.",
                            )
                        report.log(StepLevel.INFO, "you tapped '$tapped'")
                        personAnswer = question to tapped
                    }
                    waitFrom = SystemClock.elapsedRealtime()
                }
                else -> clearChecks++
            }
            if (clearChecks < 2) continue // gone for two checks in a row: not just between two screens

            val seconds = (SystemClock.elapsedRealtime() - waitFrom) / 1000
            report.log(StepLevel.OK, "posted: $name left the post screen (${seconds}s) and uploads in the background")
            personAnswer?.let { (q, tapped) ->
                val button = q.labels.firstOrNull { it.equals(tapped, ignoreCase = true) }
                if (button != null) {
                    memory.rememberAnswer(spec.id, q.title, button, q.labels)
                    report.log(StepLevel.OK, "learned: next time $name asks “${q.title}”, AutoPost taps '$button' by itself")
                }
            }
            pause(1500, 2500) // let the app show its upload progress for the screenshot
            val (after, afterDump) = recorder.saveDebug(driver, "${spec.id.key}_after")
            rememberPath(spec, kind, appVersion)
            driver.home()
            return PostResultEntity(spec.id, PostStatus.POSTED, "posted", 0.0, after, afterDump)
        }
        return fail(spec, "$name did not finish the post within ${job.postWaitSeconds}s after tapping Post (still on its post screen)")
    }

    /**
     * A new question: let touches through our loader, ask the person to answer
     * on the phone, and wait. Returns the button they tapped, or null if nobody
     * answered in time (the question is then left open, never answered for them).
     */
    private suspend fun askPerson(
        spec: PlatformSpec,
        pkg: String,
        name: String,
        question: AppQuestion,
        beforePost: Boolean = false,
    ): String? {
        val choices = question.labels.joinToString(" or ") { "'$it'" }
        report.log(
            StepLevel.WARN,
            if (beforePost) {
                "$name asks “${question.title}” ($choices) before AutoPost reached the post screen. " +
                    "It may be about another post, so AutoPost won't answer it. Answer it on the phone."
            } else {
                "$name asks something new: “${question.title}” ($choices). AutoPost won't guess. " +
                    "Answer it on the phone; if the post goes through, AutoPost remembers your answer."
            },
        )
        recorder.saveDebug(driver, "${spec.id.key}_question")
        val askedAt = SystemClock.uptimeMillis()
        val until = SystemClock.elapsedRealtime() + ANSWER_WAIT_SECONDS * 1000L
        driver.letPersonTap(true)
        try {
            while (SystemClock.elapsedRealtime() < until) {
                val left = (until - SystemClock.elapsedRealtime()) / 1000
                report.status("$name is asking you", "“${question.title}” Tap $choices on the phone. ${left}s")
                delay(500)
                val still = findQuestion(driver.nodes(), pkg)
                if (still?.title != question.title) return driver.lastTapSince(askedAt) ?: "(not seen)"
            }
            return null
        } finally {
            driver.letPersonTap(false)
        }
    }

    /**
     * A remembered tap for the screen showing now: a step from the last run
     * that worked, on a screen with the same name or mostly the same buttons,
     * whose button is on screen now. Never Post / Share, never Discard / Delete.
     */
    private fun rememberedTap(onScreen: List<UiNode>, buttonsNow: List<String>): Pair<LearnedStepModel, UiNode>? {
        val steps = recalled?.steps ?: return null
        val screenName = driver.screenName()
        val now = buttonsNow.map { it.lowercase() }.toSet()
        return steps.asSequence()
            .filter { it.action in REPLAYABLE && isSafeToReplay(it.label) }
            .filter { step ->
                val before = step.seen.map { it.lowercase() }.toSet()
                step.screen == screenName || (before.isNotEmpty() && (before intersect now).size * 2 >= before.size)
            }
            .mapNotNull { step ->
                onScreen.firstOrNull { n ->
                    n.isVisible && (n.text.equals(step.label, ignoreCase = true) || n.desc.equals(step.label, ignoreCase = true))
                }?.let { step to it }
            }
            .firstOrNull()
    }

    private fun isSafeToReplay(label: String): Boolean {
        val l = label.lowercase()
        return PlatformSpecs.UNSAFE_DISMISS_WORDS.none { it in l } && !NEVER_REPLAY.matches(l)
    }

    /** Saves this run's path; says so if the app's steps changed since last time. */
    private fun rememberPath(spec: PlatformSpec, kind: String, appVersion: String) {
        val before = recalled
        val now = learnedSteps.toList()
        when {
            before == null -> report.log(StepLevel.INFO, "learned ${spec.id.label}'s steps for $kind: ${path(now)}")
            before.steps.pathKey() != now.pathKey() ->
                report.log(
                    StepLevel.WARN,
                    "${spec.id.label}'s steps changed since ${day(before.updatedAt)}: was ${path(before.steps)}, now ${path(now)}. Remembered the new ones.",
                )
        }
        memory.remember(spec.id, kind, appVersion, now)
    }

    private suspend fun fail(spec: PlatformSpec, why: String): PostResultEntity {
        val (shot, dump) = recorder.saveDebug(driver, "${spec.id.key}_failed")
        recorder.saveLogcat("${spec.id.key}_logcat")
        report.log(StepLevel.FAIL, "${spec.id.label} FAILED: $why")
        // What did the app show last time that it did not show now? That is likely what changed.
        recalled?.let { last ->
            val missing = last.steps
                .filter { it.action in REPLAYABLE || it.action == "post" }
                .filter { it.label.lowercase() !in labelsSeen }
            if (missing.isNotEmpty()) {
                report.log(
                    StepLevel.WARN,
                    "compared with the run that worked on ${day(last.updatedAt)} (${spec.id.label} ${last.appVersion}): " +
                        missing.joinToString { "'${it.label}' on ${it.screen}" } +
                        " did not show up this time. ${spec.id.label} may have changed it: put the new word in platforms.json.",
                )
            }
        }
        shot?.let { report.log(StepLevel.INFO, "screen saved: $it") }
        dump?.let { report.log(StepLevel.INFO, "button list: $it") }
        return PostResultEntity(spec.id, PostStatus.FAILED, why, 0.0, shot, dump)
    }

    /** "'Post'/'Share now'" from the selectors, for messages. */
    private fun names(selectors: List<Selector>) = selectors.firstOrNull()?.describe() ?: "post"

    /** "Video → Next → caption → Post". */
    private fun path(steps: List<LearnedStepModel>) =
        steps.joinToString(" → ") { if (it.action == "caption" || it.action == "settings") it.action else it.label }

    private fun day(millis: Long) = SimpleDateFormat("d MMM HH:mm", Locale.US).format(Date(millis))

    private companion object {
        /** Remembered steps that may be tapped again when the rules find nothing. */
        val REPLAYABLE = setOf("choose", "next", "dismiss")

        /** How long a new question waits for the person's answer. */
        const val ANSWER_WAIT_SECONDS = 120

        /** Never tapped from memory: that would post. */
        val NEVER_REPLAY = Regex("^(post|post now|share|share now|publish)$")
    }
}
