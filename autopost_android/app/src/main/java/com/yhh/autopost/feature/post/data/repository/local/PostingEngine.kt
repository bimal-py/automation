package com.yhh.autopost.feature.post.data.repository.local

import android.os.SystemClock
import com.yhh.autopost.core.vision.ScreenTextReader
import com.yhh.autopost.core.vision.ScreenWords
import com.yhh.autopost.core.util.PackageHelper
import com.yhh.autopost.feature.post.domain.entity.OptionType
import com.yhh.autopost.feature.post.domain.entity.PostJobEntity
import com.yhh.autopost.feature.post.domain.entity.PostResultEntity
import com.yhh.autopost.feature.post.domain.entity.PostStatus
import com.yhh.autopost.feature.post.domain.entity.StepLevel
import com.yhh.autopost.feature.post.domain.entity.describeMedia
import com.yhh.autopost.feature.post.data.model.LearnedStepModel
import com.yhh.autopost.feature.post.data.model.LearnedWorkflowModel
import com.yhh.autopost.feature.post.data.model.TaughtTapModel
import com.yhh.autopost.feature.post.data.model.pathKey
import com.yhh.autopost.feature.post.util.PlatformSpecs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.yhh.autopost.feature.post.util.PlatformSpec
import com.yhh.autopost.feature.post.util.CommunityPickSpec
import com.yhh.autopost.feature.post.util.FlairPickSpec
import com.yhh.autopost.feature.media.domain.entity.PreparedMediaEntity
import com.yhh.autopost.core.accessibility.data.driver.Selector
import com.yhh.autopost.core.accessibility.data.driver.SharedItem
import com.yhh.autopost.core.accessibility.data.driver.shareType
import com.yhh.autopost.core.accessibility.data.driver.UiDriver
import com.yhh.autopost.core.accessibility.data.driver.UiDriver.Companion.pause
import com.yhh.autopost.core.accessibility.data.driver.UiNode
import com.yhh.autopost.core.accessibility.data.driver.ProgressOverlay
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
    private val textReader: ScreenTextReader,
) {
    private val settings = PlatformOptionApplier(driver, report)

    /** The final Post button under a new name: learned before, or found / confirmed in this run. */
    private var postAliases: List<TaughtTapModel> = emptyList()

    /** The screen the advisor last looked at (so each screen is read once), and its guesses to ask about. */
    private var advisedKey: String? = null
    private var pendingGuess: Guess? = null

    /** Per screen: buttons already tapped on a guess (not suggested twice). */
    private val triedByScreen = HashMap<String, MutableSet<String>>()

    /** Testing only: memory ignored and nothing saved ([PostJobEntity.ignoreMemory]). */
    private var testNoMemory = false

    /** Testing only: no guessing at all, so unknown screens go straight to the button question ([PostJobEntity.alwaysAsk]). */
    private var testAlwaysAsk = false

    /** What worked last time for this app and kind of post (null: nothing learned yet). */
    private var recalled: LearnedWorkflowModel? = null

    /** This run's path so far, saved to the memory if the run works. */
    private val learnedSteps = ArrayList<LearnedStepModel>()

    /** Every button label seen in this run (lower case), to tell what is missing compared to last time. */
    private val labelsSeen = HashSet<String>()

    /** Buttons the person showed before (on screens the rules don't know). */
    private var taught: List<TaughtTapModel> = emptyList()

    /** Buttons the person showed during this run; saved if the run works. */
    private val taughtNow = ArrayList<TaughtTapModel>()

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
        } finally {
            clearOffer() // no leftover "Don't wait" button for the next app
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
        // Reddit: no community set means nowhere to post (AutoPost never picks a suggested one).
        val communityWanted = spec.community?.let { c ->
            communityName(job.options[spec.id]?.get(c.option))
                ?: return fail(spec, "no community set. Choose one in $name's Customize → Community (for example r/yourbrand)")
        }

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
        // No Home press first: OnePlus / OPPO / realme switch off AutoPost when it brings up the home screen.
        if (spec.openFirst) openFirst(name, pkg)
        val textInShare = spec.captionInShare && spec.captionAfter == null
        driver.share(items, pkg, component, caption = text.takeIf { textInShare }, fresh = spec.shareFresh)
        when {
            spec.captionAfter != null -> report.log(StepLevel.INFO, "$name has no caption box before saving: the caption is added to the saved post afterwards")
            textInShare -> report.log(StepLevel.INFO, "$name has no caption box on this route: the caption was sent with the share")
        }
        captionText = text
        pause(2000, 3000)

        // Apps take a different path for each of these, so each is remembered on its own.
        val kind = when {
            items.size == 1 && videos == 0 -> "photo"
            items.size == 1 -> "video"
            videos == 0 -> "photos"
            videos == items.size -> "videos"
            else -> "mixed"
        }
        val appVersion = packages.versionName(pkg)
        testNoMemory = job.ignoreMemory
        testAlwaysAsk = job.alwaysAsk
        if (testNoMemory) report.log(StepLevel.WARN, "TEST: ignoring what AutoPost learned before, and saving nothing new")
        recalled = if (testNoMemory) null else memory.recall(spec.id, kind)
        (if (testNoMemory) emptyList() else memory.taughtFor(spec.id)).let { all ->
            taught = all.filter { it.kind == TaughtTapModel.KIND_NEXT }
            postAliases = all.filter { it.kind == TaughtTapModel.KIND_POST }
        }
        recalled?.let {
            report.log(
                StepLevel.INFO,
                "remembered from ${day(it.updatedAt)} (${it.successes} run(s) OK): ${path(it.steps)}",
            )
        }
        var idleLoops = 0

        val timeoutMs = job.timeoutSeconds * 1000L
        var end = SystemClock.elapsedRealtime() + timeoutMs
        // How long the same buttons have been showing with nothing to tap (for "show me once").
        var stuckKey: String? = null
        var stuckSince = 0L
        var openedAt = SystemClock.elapsedRealtime()
        var reshared = false
        val home = packages.homePackage()
        // Pinterest: nothing to type, the caption went with the share.
        var typed = spec.captionInShare
        var settingsDone = false
        var communityPicked = false
        var flairPicked = false
        val flairWanted = spec.flair?.let { job.options[spec.id]?.get(it.option)?.trim()?.takeIf { f -> f.isNotEmpty() } }
        hiddenSettingsDone = false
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
            // The app is gone: the home screen, or AutoPost itself (it never presses Home, so the app
            // that dropped the share leaves AutoPost in front).
            val onHome = home != null && current == home
            val onAutoPost = current == driver.ownPackageName
            if ((onHome || onAutoPost) && (seenApp || SystemClock.elapsedRealtime() - openedAt > 10_000)) {
                // The app never came up (TikTok sometimes drops a share right after the last run): once more.
                if (!seenApp && !reshared) {
                    reshared = true
                    report.log(StepLevel.WARN, "$name did not open, sharing once more")
                    driver.share(items, pkg, component, caption = text.takeIf { textInShare }, fresh = spec.shareFresh)
                    openedAt = SystemClock.elapsedRealtime()
                    pause(2000, 3000)
                    continue
                }
                if (onAutoPost) {
                    return fail(spec, "$name closed without opening its post screen. It may not take these photos or videos " +
                        "(a very short or unusual video, for example): try sharing the same items to $name from the Gallery to see its message")
                }
                return fail(spec, "the app closed and the phone is on the home screen. On Xiaomi / Redmi / POCO phones this is usually the \"Close app\" long-press Back shortcut: turn it off under Additional settings → Gesture shortcuts. Otherwise the app could not read the photos / video, or it was closed on the phone")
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

            // A permission question (asks the person) or a log-in screen (stops): see [setupGate].
            when (val gate = setupGate(spec, pkg, name, current, onScreen)) {
                is Gate.Stop -> return gate.result
                Gate.Again -> continue
                null -> Unit
            }

            // Reddit's community list (after Next): type the set name, tap exactly that community.
            val pick = spec.community
            if (pick != null && communityWanted != null && !communityPicked && driver.find(pick.sheet, onScreen) != null) {
                chooseCommunity(pick, communityWanted, name, onScreen)?.let { problem ->
                    // The post was started by this run seconds ago: throw it away, or the next run
                    // finds it as "an unfinished post from before" and stops.
                    val failed = fail(spec, problem)
                    cleanUpTestPost(spec, pkg)
                    return failed
                }
                communityPicked = true
                stuckKey = null
                idleLoops = 0
                continue
            }

            // Some communities ask for a flair next: the one set in Customize, or None.
            val flairPick = spec.flair
            if (flairPick != null && driver.find(flairPick.sheet, onScreen) != null) {
                // Back again after Apply: the community doesn't take that (or no) flair.
                val problem = if (flairPicked) flairNeeded(flairPick, flairWanted, onScreen, name) else chooseFlair(flairPick, flairWanted, name)
                problem?.let { problem ->
                    val failed = fail(spec, problem)
                    cleanUpTestPost(spec, pkg)
                    return failed
                }
                flairPicked = true
                stuckKey = null
                idleLoops = 0
                continue
            }

            var action: String? = null
            val postButton = if (typed) driver.find(spec.postButton, onScreen) ?: aliasPost(onScreen) else null
            val screenKey = "${driver.screenName()}|${buttonsNow.joinToString("|")}"

            // The post screen is reached: set the app's chosen settings once, then look again.
            if (postButton != null && !settingsDone) {
                settingsDone = true
                // The keyboard or an expanded caption box can still cover the settings rows
                // (TikTok right after typing): close it first, and look once more after a moment.
                driver.hideKeyboard()
                var problem = settings.apply(spec, job.options[spec.id].orEmpty())
                if (problem != null) {
                    delay(1500)
                    driver.hideKeyboard()
                    problem = settings.apply(spec, job.options[spec.id].orEmpty())
                }
                if (problem != null) return fail(spec, problem)
                // A board name (text setting) is not set on a screen, so it is not a "settings" step.
                val tapped = spec.options.filter { it.type != OptionType.TEXT }.map { it.id }
                if (job.options[spec.id].orEmpty().keys.any { it in tapped }) learn("settings", "settings")
                continue
            }

            if (postButton != null) {
                if (!postButton.isEnabled) {
                    waitNote("'${postButton.label}' is greyed out, $name is still processing the upload")
                    delay(2000)
                    continue
                }
                return postNow(spec, job, pkg, name, kind, appVersion, postButton, ::learn)
            }

            // Some screens hide their elements from accessibility apps (YouTube's "Add details" shows
            // AutoPost an empty page). Read their words from a screenshot instead: tap by position,
            // and type through the keyboard connection.
            if (current == pkg && idleLoops >= 1 && hidesElements(onScreen, pkg) &&
                SystemClock.elapsedRealtime() - hiddenReadAt >= HIDDEN_READ_EVERY_MS
            ) {
                hiddenReadAt = SystemClock.elapsedRealtime()
                when (val step = hiddenScreenStep(spec, job, pkg, name, kind, appVersion, text, typed, screenKey, ::learn)) {
                    is HiddenStep.Done -> return step.result
                    is HiddenStep.Acted -> {
                        typed = step.typed
                        stuckKey = null
                        idleLoops = 0
                        continue
                    }
                    null -> Unit
                }
            }

            // A real button never fills the screen. (TikTok's feed calls its whole-screen player
            // "Video", the same word as the Video/Photo choice.)
            val buttonSized = buttonSized(onScreen)
            val choose = driver.find(spec.choose, buttonSized)
            val caption = if (!typed && choose == null) driver.find(spec.captionField, onScreen) else null
            val next = if (choose == null && caption == null) driver.find(spec.nextButton, buttonSized) else null
            val dismiss = if (choose == null && caption == null && next == null) driver.find(spec.dismiss, buttonSized) else null
            val anyBox = if (!typed && choose == null && caption == null && next == null && dismiss == null) {
                driver.find(spec.textBox, onScreen)
            } else {
                null
            }

            val shown = if (choose == null && caption == null && next == null && dismiss == null && anyBox == null) {
                taughtTap(onScreen, buttonsNow)
            } else {
                null
            }

            when {
                choose != null -> {
                    action = "tap '${choose.label}' (the app asks where to share)"
                    learn("choose", choose.label)
                    driver.click(choose)
                }
                caption != null && caption.typedText.isNotBlank() -> return leftoverPost(spec, caption)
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
                anyBox != null && anyBox.typedText.isNotBlank() -> return leftoverPost(spec, anyBox)
                anyBox != null -> {
                    // Last resort: the only text box on a screen with nothing else to do.
                    report.log(StepLevel.WARN, "no caption box found by name, using the only text box on screen")
                    learn("caption", "caption")
                    typed = typeCaption(spec, anyBox, text)
                    if (!typed) return fail(spec, "caption did not appear in the text field")
                    action = "type caption (generic box)"
                }
                // A screen the person showed AutoPost before: tap what they tapped.
                shown != null -> {
                    val (tap, node) = shown
                    action = "tap '${tap.label}' (you showed this on ${day(tap.learnedAt)})"
                    learn("taught", tap.label)
                    driver.click(node)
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
                    } else if (current == pkg && screenKey != advisedKey && driver.statusText(onScreen).isEmpty() && !testAlwaysAsk) {
                        // Nothing known here, and the app isn't loading: let the advisor look (once per screen).
                        advisedKey = screenKey
                        when (val smart = advise(spec, name, pkg, onScreen, buttonsNow, typed, screenKey)) {
                            is Smart.Tap -> {
                                val label = smart.advice.candidate.shownName
                                action = "tap '$label' (AutoPost is sure: ${smart.advice.reasons.joinToString(", ")})"
                                learn("taught", label)
                                driver.click(smart.node)
                            }
                            is Smart.PostFound -> action = "found the Post button: '${smart.label}'"
                            null -> Unit
                        }
                    }
                }
            }
            idleLoops = if (action == null) idleLoops + 1 else 0

            if (action != null) {
                clearOffer()
                stuckKey = null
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
                // Nothing known to tap. Wait a little (the app may be loading) while the loader offers
                // "Don't wait"; then ask: AutoPost's guess, or which of the listed buttons goes on.
                if (screenKey != stuckKey) {
                    stuckKey = screenKey
                    stuckSince = SystemClock.elapsedRealtime()
                    if (offer == Offer.SKIP || offer == Offer.STALL) clearOffer()
                }
                val appSays = driver.statusText(onScreen)
                val waited = SystemClock.elapsedRealtime() - stuckSince
                var skip = false
                when (offer?.let { o -> driver.loaderAnswer()?.let { o to it } }) {
                    Offer.SKIP to 0 -> {
                        report.log(StepLevel.INFO, "you tapped 'Don't wait'")
                        skip = true
                        clearOffer()
                    }
                    Offer.STALL to 0 -> {
                        report.log(StepLevel.INFO, "you chose: keep waiting")
                        clearOffer()
                        stuckSince = SystemClock.elapsedRealtime()
                        end = maxOf(end, SystemClock.elapsedRealtime() + STALL_EXTRA_MS)
                    }
                    Offer.STALL to 1 -> {
                        clearOffer()
                        pressBackOnStall(spec, appSays, byYou = true)
                        stuckKey = null
                        end = maxOf(end, SystemClock.elapsedRealtime() + AFTER_SHOW_MS)
                        continue
                    }
                    else -> Unit
                }
                if (current == pkg && appSays.isNotEmpty() && waited >= STALL_ASK_AFTER_MS && offer != Offer.STALL) {
                    // The app has said the same thing for a while (TikTok: "Syncing sounds..." can hang for minutes).
                    if (stallAnswer(spec, appSays) == "Back") {
                        report.log(StepLevel.STEP, "$name is stuck on “$appSays”: press Back (your answer from before)")
                        pressBackOnStall(spec, appSays, byYou = false)
                        stuckKey = null
                        continue
                    }
                    report.log(StepLevel.WARN, "$name has shown “$appSays” for ${waited / 1000}s. Asking you in the loader: keep waiting, or press Back")
                    showOffer(Offer.STALL, listOf("Keep waiting", "Press Back"), "$name says “$appSays”. Keep waiting, or press Back?")
                } else if (current == pkg && offer == null && waited >= OFFER_SKIP_AFTER_MS) {
                    showOffer(Offer.SKIP, listOf("Don't wait: ask me now"), "Touch is paused until AutoPost finishes")
                }

                val hasGuess = pendingGuess?.key == screenKey
                val waitBeforeAsking = when {
                    hasGuess -> ASK_GUESS_AFTER_MS
                    appSays.isNotEmpty() -> Long.MAX_VALUE // loading: the Keep waiting / Back offer above handles it
                    typed -> TEACH_AFTER_CAPTION_MS
                    else -> TEACH_AFTER_MS
                }
                // Asked once per screen: while "Keep waiting / Press Back" is showing, don't ask again.
                if (current == pkg && (skip || (waited >= waitBeforeAsking && offer != Offer.STALL))) {
                    clearOffer()
                    val screenName = driver.screenName()
                    // 1. AutoPost has a guess for this screen but wasn't sure: ask about it.
                    val guess = pendingGuess?.takeIf { it.key == screenKey }
                    pendingGuess = null
                    var showOnApp = false
                    if (guess != null) {
                        when (val answer = askAboutGuess(spec, pkg, name, guess, buttonsNow)) {
                            is GuessAnswer.Tap -> {
                                val label = answer.advice.candidate.shownName.ifBlank { "the marked button" }
                                report.log(StepLevel.STEP, "you chose: tap '$label' (remembered if this run works)")
                                learn("taught", label)
                                driver.click(answer.node)
                                stuckKey = null
                                end = maxOf(end, SystemClock.elapsedRealtime() + AFTER_SHOW_MS)
                                pause()
                                continue
                            }
                            GuessAnswer.PostConfirmed -> {
                                report.log(StepLevel.OK, "you confirmed: '${guess.advice.first().candidate.shownName}' is $name's Post button")
                                stuckKey = null
                                end = maxOf(end, SystemClock.elapsedRealtime() + AFTER_SHOW_MS)
                                continue
                            }
                            GuessAnswer.MovedOn -> {
                                report.log(StepLevel.INFO, "the screen changed by itself, carrying on")
                                stuckKey = null
                                continue
                            }
                            GuessAnswer.NoAnswer -> return fail(
                                spec,
                                "stuck on a screen AutoPost doesn't know ($screenName) and its question in the loader " +
                                    "was not answered within ${SHOW_WAIT_SECONDS}s",
                            )
                            GuessAnswer.ShowMe -> showOnApp = true
                        }
                    }
                    // 2. No guess: the buttons (icons too) listed in the loader, "which one goes on?"
                    if (!showOnApp) {
                        when (val pick = askWhichButton(spec, job, pkg, name, onScreen, typed, buttonsNow)) {
                            is Pick.Tap -> {
                                val c = pick.candidate
                                val label = c.shownName.ifBlank { "icon (${where(c.box, onScreen)})" }
                                if (typed && ScreenAdvisor.isPublish(c)) {
                                    val alias = TaughtTapModel(
                                        spec.id.key, screenName, buttonsNow.take(8), label, System.currentTimeMillis(),
                                        viewId = pick.node.viewId, kind = TaughtTapModel.KIND_POST,
                                    )
                                    postAliases = postAliases + alias
                                    taughtNow += alias
                                    report.log(StepLevel.OK, "you chose '$label': that is $name's Post button now")
                                } else {
                                    if (c.name.isNotBlank() || pick.node.viewId.isNotBlank()) {
                                        taughtNow += TaughtTapModel(
                                            spec.id.key, screenName, buttonsNow.take(8), label, System.currentTimeMillis(), viewId = pick.node.viewId,
                                        )
                                        report.log(StepLevel.STEP, "you chose: tap '$label' (remembered if this run works)")
                                    } else {
                                        report.log(StepLevel.STEP, "you chose: tap '$label' (not remembered: it has no name or id to find it by)")
                                    }
                                    learn("taught", label)
                                    driver.click(pick.node)
                                    pause()
                                }
                                stuckKey = null
                                end = maxOf(end, SystemClock.elapsedRealtime() + AFTER_SHOW_MS)
                                continue
                            }
                            Pick.KeepWaiting -> {
                                report.log(StepLevel.INFO, "you chose: keep waiting")
                                stuckSince = SystemClock.elapsedRealtime()
                                end = maxOf(end, SystemClock.elapsedRealtime() + STALL_EXTRA_MS)
                                continue
                            }
                            Pick.MovedOn -> {
                                report.log(StepLevel.INFO, "the screen changed by itself, carrying on")
                                stuckKey = null
                                continue
                            }
                            Pick.NoAnswer -> return fail(
                                spec,
                                "stuck on a screen AutoPost doesn't know ($screenName) and nobody answered which button to tap " +
                                    "within ${SHOW_WAIT_SECONDS}s",
                            )
                            Pick.NothingToPick -> {
                                // Not even an icon to tap: the app is busy, or needs Back.
                                report.log(StepLevel.WARN, "$name shows nothing to tap. Asking you in the loader: keep waiting, or press Back")
                                showOffer(Offer.STALL, listOf("Keep waiting", "Press Back"), "$name shows nothing to tap. Keep waiting, or press Back?")
                                stuckSince = SystemClock.elapsedRealtime()
                                delay(1000)
                                continue
                            }
                            Pick.ShowOnApp -> showOnApp = true
                        }
                    }
                    // 3. "I'll tap it on the app": let touches through and watch which button the person taps.
                    when (val result = askPersonToShow(spec, pkg, name, screenName, buttonsNow, typed, job.live)) {
                        is ShowResult.Tapped -> if (typed && ScreenAdvisor.isPublishWord(result.label)) {
                            // The person tapped Post / Share themselves: that posts, even in a dry run.
                            report.log(
                                StepLevel.WARN,
                                "you tapped '${result.label}' yourself: $name is posting it" +
                                    if (job.live) "." else " (this was a DRY RUN, but your own tap really posts).",
                            )
                            val alias = TaughtTapModel(
                                spec.id.key, screenName, buttonsNow.take(8), result.label, System.currentTimeMillis(),
                                kind = TaughtTapModel.KIND_POST,
                            )
                            postAliases = postAliases + alias
                            taughtNow += alias
                            return afterPost(spec, pkg, name, job, kind, appVersion)
                        } else {
                            if (isSafeToReplay(result.label) && buttonsNow.any { it.equals(result.label, ignoreCase = true) }) {
                                taughtNow += TaughtTapModel(spec.id.key, screenName, buttonsNow.take(8), result.label, System.currentTimeMillis())
                                learn("taught", result.label)
                                report.log(StepLevel.STEP, "you showed: tap '${result.label}' (remembered if this run works)")
                            } else {
                                report.log(StepLevel.INFO, "you tapped '${result.label}'; not remembered (a final or unsafe button)")
                            }
                        }
                        ShowResult.MovedOn -> report.log(StepLevel.INFO, "the screen changed (not remembered: the app didn't say which button was tapped)")
                        ShowResult.NoAnswer -> return fail(
                            spec,
                            "stuck on a screen AutoPost doesn't know ($screenName: ${buttonsNow.take(8).joinToString()}) " +
                                "and nobody showed which button to tap within ${SHOW_WAIT_SECONDS}s",
                        )
                    }
                    stuckKey = null
                    end = maxOf(end, SystemClock.elapsedRealtime() + AFTER_SHOW_MS) // time for the rest of the run
                    pause()
                    continue
                }
                val left = (end - SystemClock.elapsedRealtime()) / 1000
                val msg = if (typed) {
                    "caption done, waiting for the ${names(spec.postButton)} button (the app may still be processing or checking the upload)"
                } else {
                    "nothing to tap yet, waiting for the screen to change"
                }
                waitNote("$msg${if (appSays.isNotEmpty()) ". App says: $appSays" else ""}. Gives up in ${left}s")
                delay(1000)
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
            val behindPopup = findQuestion(now, pkg)?.takeIf { it.overScreen }
            // A pop-up over the post screen (Instagram: "Share your posts to Facebook too") is a
            // question, even though the post screen's buttons are still in the tree behind it.
            val onPostScreen = behindPopup == null && (
                ((driver.find(spec.postButton, now) ?: aliasPost(now)) != null &&
                    (spec.captionInShare || driver.find(spec.captionField, now) != null)) ||
                    (hidesElements(now, pkg) && wordFor(spec.postButton, readScreenWords()) != null)
                )
            // The app says it took the post (Pinterest: "Saved to AutoPost test"): nothing left to answer.
            val saidPosted = if (spec.posted.isEmpty()) null else driver.find(spec.posted, now)
            val question = behindPopup ?: if (onPostScreen || saidPosted != null) null else findQuestion(now, pkg)
            when {
                saidPosted != null -> {
                    report.log(StepLevel.OK, "$name shows '${saidPosted.label}'")
                    clearChecks = 2
                }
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
            var detail = "posted"
            if (spec.captionAfter != null) {
                val problem = addCaptionAfter(spec, pkg, name)
                if (problem == null) {
                    report.log(StepLevel.OK, "caption added to the saved post")
                } else {
                    report.log(StepLevel.WARN, "posted, but the caption was NOT added: $problem. Add it in $name yourself.")
                    detail = "posted without caption ($problem)"
                }
            }
            val (after, afterDump) = recorder.saveDebug(driver, "${spec.id.key}_after")
            rememberPath(spec, kind, appVersion)
            driver.backToAutoPost()
            return PostResultEntity(spec.id, PostStatus.POSTED, detail, 0.0, after, afterDump)
        }
        return fail(spec, "$name did not finish the post within ${job.postWaitSeconds}s after tapping Post (still on its post screen)")
    }

    private sealed interface BoardChoice {
        /** Tapping it saves the post: the board's row, or "Create" for a new board. */
        data class Found(val button: UiNode) : BoardChoice
        data class Problem(val why: String) : BoardChoice
    }

    /**
     * Pinterest: the board called [boardName] in the "Save to board" list (scrolling
     * down to it), or, when there is none, a new PRIVATE board of that name: the
     * form is filled and its Create button returned (Create also saves the Pin).
     * Never creates a public board: if the private switch can't be set, it stops.
     */
    /**
     * Reddit's "Select community" list: types [wanted] into its search box and taps
     * the row named exactly "r/<wanted>". Null when picked, else what went wrong.
     * Never taps a suggestion: a post in the wrong community can't be taken back.
     */
    private suspend fun chooseCommunity(pick: CommunityPickSpec, wanted: String, name: String, onScreen: List<UiNode>): String? {
        val exact = Regex("^r/${Regex.escape(wanted)}(,.*)?$", RegexOption.IGNORE_CASE)
        fun row(nodes: List<UiNode>) =
            nodes.firstOrNull { n -> n.isVisible && (exact.matches(n.desc.trim()) || exact.matches(n.text.trim())) }
        var hit = row(onScreen)
        if (hit == null) {
            // The search box is the first one below the list's title (the post's own boxes sit behind the list).
            val title = driver.find(pick.sheet, onScreen)
            val box = onScreen
                .filter { n -> n.isVisible && pick.search.any { it.matches(n) } && (title == null || n.bounds.top >= title.bounds.bottom) }
                .minByOrNull { it.bounds.top }
                ?: return "$name's community list has no search box"
            report.log(StepLevel.STEP, "search $name's community list for 'r/$wanted'")
            if (!driver.typeInto(box, wanted)) return "could not type '$wanted' into $name's community search"
            for (second in 1..COMMUNITY_WAIT_SECONDS) { // the results come from the internet
                delay(1000)
                val now = driver.nodes()
                hit = row(now)
                if (hit != null) break
                // "We had some trouble loading the data": its Retry only loads the list again.
                driver.find(pick.retry, now)?.let {
                    report.log(StepLevel.INFO, "$name could not load the communities, tapping '${it.label}'")
                    driver.click(it)
                }
                // Still nothing: change the text once (one letter less, then all of it) so the search runs again.
                if (second == COMMUNITY_RETYPE_AFTER_SECONDS && wanted.length > 1) {
                    driver.typeInto(box, wanted.dropLast(1))
                    driver.typeInto(box, wanted)
                }
            }
        }
        val found = hit ?: return "$name has no community named r/$wanted. Check the name in Customize → Community"
        report.log(StepLevel.STEP, "tap 'r/$wanted' (the community you set)")
        driver.click(found)
        for (second in 1..COMMUNITY_WAIT_SECONDS) {
            delay(1000)
            if (driver.find(pick.sheet) == null) return null
        }
        return "$name kept its community list open after tapping r/$wanted"
    }

    /**
     * The flair sheet: taps the flair [wanted] (null: the "None" row, if there is one),
     * then Apply. Null when done, else what went wrong.
     */
    private suspend fun chooseFlair(pick: FlairPickSpec, wanted: String?, name: String): String? {
        val label = wanted ?: pick.none
        val row = Selector(desc = Regex(pick.row.replace("{name}", Regex.escape(label)), RegexOption.IGNORE_CASE))
        val node = driver.findScrolling(listOf(row))
        if (node != null) {
            report.log(StepLevel.STEP, "tap flair '$label'" + if (wanted == null) " (no flair set)" else " (the flair you set)")
            driver.click(node)
            pause()
        } else if (wanted != null) {
            return "$name's flair list for this community has no '$wanted'. Check Customize → Flair"
        }
        val apply = driver.find(pick.apply) ?: return "$name's flair list has no Apply button"
        report.log(StepLevel.STEP, "tap '${apply.label}'")
        driver.click(apply)
        for (second in 1..5) {
            delay(1000)
            if (driver.find(pick.sheet) == null) return null
        }
        return "$name kept its flair list open. This community may need a flair: set one in Customize → Flair"
    }

    /** The flair sheet came back after Apply: say which flairs the community offers. */
    private fun flairNeeded(pick: FlairPickSpec, wanted: String?, onScreen: List<UiNode>, name: String): String {
        val any = Regex(pick.row.replace("{name}", "(.+)"), RegexOption.IGNORE_CASE)
        val offered = onScreen.mapNotNull { any.matchEntire(it.desc.trim())?.groupValues?.get(1) }
            .filterNot { it.equals(pick.none, ignoreCase = true) }.distinct()
        val choices = if (offered.isEmpty()) "" else " It offers: ${offered.joinToString(", ")}."
        return if (wanted == null) {
            "this community needs a flair on every post. Set one in $name's Customize → Flair.$choices"
        } else {
            "this community did not take the flair '$wanted'.$choices"
        }
    }

    /** "r/YourBrand", "/r/YourBrand" or "YourBrand" → "YourBrand"; blank → null. */
    private fun communityName(setting: String?): String? =
        setting?.trim()?.replace(Regex("^/?r/", RegexOption.IGNORE_CASE), "")?.trim()?.takeIf { it.isNotEmpty() }

    private suspend fun chooseBoard(spec: PlatformSpec, name: String, boardName: String): BoardChoice {
        val pick = spec.board ?: return BoardChoice.Problem("no board settings for $name")
        fun named(n: UiNode) = n.text.trim().equals(boardName, ignoreCase = true) || n.desc.trim().equals(boardName, ignoreCase = true)
        fun rowNamed(nodes: List<UiNode>): UiNode? {
            val rows = nodes.filter { n -> n.isVisible && pick.row.any { it.matches(n) } }
            return rows.firstOrNull { row ->
                named(row) || nodes.any { it.isVisible && named(it) && row.bounds.contains(it.bounds) }
            }
        }
        report.status("$name · board '$boardName'")
        repeat(BOARD_MAX_SCROLLS + 1) { attempt ->
            val nodes = driver.nodes()
            rowNamed(nodes)?.let {
                report.log(StepLevel.INFO, "board '$boardName' found in the list")
                return BoardChoice.Found(it)
            }
            if (attempt == BOARD_MAX_SCROLLS || !driver.scrollForward(nodes)) return@repeat
            pause(500, 900)
        }

        // Not there: make it, as a private board.
        report.log(StepLevel.STEP, "no board called '$boardName': creating it as a private board")
        val create = waitFind(pick.create, CAPTION_AFTER_WAIT_MS)
            ?: return BoardChoice.Problem("no board called '$boardName', and $name's 'Create board' was not found")
        driver.click(create)
        pause()
        val box = waitFind(pick.nameBox, CAPTION_AFTER_WAIT_MS)
            ?: return BoardChoice.Problem("$name's new-board form did not open (no name box)")
        if (!driver.typeInto(box, boardName)) return BoardChoice.Problem("the board name did not appear in $name's name box")
        driver.hideKeyboard()
        val switch = waitFind(pick.privateSwitch, CAPTION_AFTER_WAIT_MS)
            ?: return BoardChoice.Problem("$name's 'private board' switch was not found, so the board was not created (it would be public)")
        if (switch.checkedState != true) {
            driver.click(switch)
            pause()
            val now = driver.find(pick.privateSwitch)
            if (now?.checkedState != true) {
                return BoardChoice.Problem("$name's 'private board' switch did not turn on, so the board was not created (it would be public)")
            }
        }
        report.log(StepLevel.INFO, "new board form: name '$boardName', private on")
        val createButton = waitFind(pick.createButton, CAPTION_AFTER_WAIT_MS)
            ?: return BoardChoice.Problem("$name's Create button for the new board was not found")
        return BoardChoice.Found(createButton)
    }

    /** The caption of the post being made (for [addCaptionAfter]). */
    private var captionText = ""

    /** The board the post was saved to (Pinterest), to check the post edited is the new one. */
    private var savedBoard = ""

    /**
     * Pinterest: the share route has no caption box, so the caption is added by
     * editing the saved Pin (open it → More actions → Edit → Description → Done).
     * Null when it worked, else why not. Only taps what platforms.json names.
     */
    private suspend fun addCaptionAfter(spec: PlatformSpec, pkg: String, name: String): String? {
        val steps = spec.captionAfter ?: return null
        if (captionText.isBlank()) return null
        report.status("$name · adding the caption")
        suspend fun tapStep(label: String, step: List<Selector>): String? {
            if (driver.currentPackage() != pkg) return "$name was closed"
            val node = waitFind(step, CAPTION_AFTER_WAIT_MS) ?: return "$label (${step.firstOrNull()?.describe()}) was not on screen"
            report.log(StepLevel.STEP, "caption: tap '${node.label.ifBlank { step.first().describe() }.take(40)}'")
            driver.click(node)
            pause()
            driver.waitForIdle()
            return null
        }

        // 1) Back to the app's main screens, wherever it was left (reopen it if Back closed it).
        if (steps.home.isNotEmpty()) {
            var home = false
            for (attempt in 0 until CAPTION_AFTER_BACKS) {
                if (driver.currentPackage() != pkg) {
                    driver.openApp(pkg)
                    pause(1500, 2500)
                }
                if (driver.find(steps.home) != null) {
                    home = true
                    break
                }
                driver.back()
                pause()
            }
            if (!home) return "$name's main screen (${steps.home.first().describe()}) did not come back"
        }
        // 2) Where the new post is listed, e.g. Saved → Pins (newest first).
        steps.reach.forEachIndexed { i, step -> tapStep("step ${i + 1} to the new post", step)?.let { return it } }
        // 3) Open it, check it is in the board just used, then open its edit screen.
        steps.open.forEachIndexed { i, step ->
            tapStep("step ${i + 1} to its edit screen", step)?.let { return it }
            if (i == 0 && steps.boardCheck.isNotEmpty() && savedBoard.isNotBlank()) {
                val shown = waitFind(steps.boardCheck, CAPTION_AFTER_WAIT_MS)?.let { it.text.ifBlank { it.desc }.trim() }
                if (!shown.equals(savedBoard, ignoreCase = true)) {
                    driver.back()
                    return "the newest post is in '${shown ?: "?"}', not '$savedBoard', so it was not touched"
                }
            }
        }
        val box = waitFind(steps.box, CAPTION_AFTER_WAIT_MS) ?: return "the caption box was not found"
        if (box.typedText.isNotBlank()) {
            driver.back()
            return "that post already has a description, so it is not the new one; nothing was changed"
        }
        var caption = captionText
        if (steps.maxLength > 0 && caption.length > steps.maxLength) {
            caption = caption.take(steps.maxLength)
            report.log(StepLevel.WARN, "caption cut to ${steps.maxLength} characters ($name's limit)")
        }
        if (!driver.typeInto(box, caption)) return "the caption did not appear in the box"
        driver.hideKeyboard()
        val save = waitFind(steps.save, CAPTION_AFTER_WAIT_MS) ?: return "the save button was not found"
        report.log(StepLevel.STEP, "caption: tap '${save.label}'")
        driver.click(save)
        // Saved when the edit screen closes.
        repeat(8) {
            delay(500)
            if (driver.find(steps.save) == null) return null
        }
        return "the edit screen stayed open after '${save.label}'"
    }

    /** Waits up to [timeoutMs] for one of [selectors] to show. */
    private suspend fun waitFind(selectors: List<Selector>, timeoutMs: Long): UiNode? {
        val until = SystemClock.elapsedRealtime() + timeoutMs
        while (true) {
            driver.find(selectors)?.let { return it }
            if (SystemClock.elapsedRealtime() >= until) return null
            delay(500)
        }
    }

    /** [nodes] without the ones covering more than a third of the screen (players, backdrops). */
    private fun buttonSized(nodes: List<UiNode>): List<UiNode> {
        val screen = nodes.maxOfOrNull { it.bounds.right.toLong() * it.bounds.bottom } ?: return nodes
        return nodes.filter { it.bounds.width().toLong() * it.bounds.height() * 3 <= screen }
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
        /** Set for Android's permission questions: the package that shows them. */
        permissionFrom: String? = null,
    ): String? {
        val choices = question.labels.joinToString(" or ") { "'$it'" }
        report.log(
            StepLevel.WARN,
            if (permissionFrom != null) {
                "$name asks for a permission: “${question.title}” ($choices). AutoPost never answers permissions " +
                    "for you: choose on the phone (without it, $name may not see the photos / videos)."
            } else if (beforePost) {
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
                report.status(
                    if (permissionFrom != null) "$name asks for a permission" else "$name is asking you",
                    "“${question.title}” Tap $choices on the phone. ${left}s",
                )
                delay(500)
                val still = findQuestion(driver.nodes(), permissionFrom ?: pkg)
                if (still?.title != question.title) return driver.lastTapSince(askedAt) ?: "(not seen)"
            }
            return null
        } finally {
            driver.letPersonTap(false)
        }
    }

    /**
     * Opens the app normally and waits until it shows buttons
     * (Facebook drops a share that arrives while it is closed).
     */
    private suspend fun openFirst(name: String, pkg: String) {
        report.log(StepLevel.STEP, "opening $name first (it drops a share while it is closed)")
        report.status("$name · opening the app first")
        if (!driver.openApp(pkg)) {
            report.log(StepLevel.WARN, "$name has no launcher screen to open; sharing straight away")
            return
        }
        val until = SystemClock.elapsedRealtime() + OPEN_FIRST_MAX_MS
        while (SystemClock.elapsedRealtime() < until) {
            delay(1000)
            if (driver.currentPackage() == pkg && driver.screenButtons(onScreen = driver.nodes()).isNotEmpty()) break
        }
        pause(2000, 3000) // let it finish loading before the share arrives
    }

    /**
     * The caption box already has text: this is an unfinished post from before
     * (the person's own, or one an earlier run left), probably with other photos.
     * Typing over it could post the wrong things, so stop and say so.
     */
    private suspend fun leftoverPost(spec: PlatformSpec, box: UiNode): PostResultEntity {
        val old = box.typedText.replace(Regex("\\s+"), " ").take(60)
        return fail(
            spec,
            "${spec.id.label} reopened an unfinished post from before (its text says “$old”), not a new one with this " +
                "run's media. Open ${spec.id.label}, finish or discard that post, then run again.",
        )
    }

    /**
     * After a dry run: back out and throw away AutoPost's own test post, so the
     * app doesn't bring it back on the next share. Taps the platforms.json
     * "dryRunCleanup" buttons in priority order; stops after the discard.
     */
    private suspend fun cleanUpTestPost(spec: PlatformSpec, pkg: String) {
        // TikTok: Back once leaves its post screen (no "discard?" question), so the next share starts fresh.
        repeat(spec.dryRunBack) {
            if (driver.currentPackage() != pkg) return
            report.log(StepLevel.INFO, "clean-up: press Back (leave the test post)")
            driver.back()
            pause()
            driver.waitForIdle()
        }
        if (spec.dryRunBack > 0) {
            // A "discard?" question after our own Back is about our test post.
            findQuestion(driver.nodes(), pkg)?.buttons?.firstOrNull { THROW_AWAY_ANSWER.matches(it.label.lowercase()) }?.let {
                report.log(StepLevel.INFO, "clean-up: tap '${it.label}' (throw away the test post)")
                driver.click(it)
                pause()
            }
        }
        if (spec.dryRunCleanup.isEmpty()) return
        repeat(CLEANUP_MAX_TAPS) { tap ->
            if (driver.currentPackage() != pkg) return
            // After our own Back / Close, the app may ask "Discard post?" in its own words.
            // Then (and only then) its throw-away button is certain to be about our test post.
            val question = findQuestion(driver.nodes(), pkg)?.takeIf { tap > 0 }
            // YouTube: "Delete edits?" → "Continue". A plain yes only counts when the title says it throws away.
            val asksToThrowAway = question != null && THROW_AWAY.any { it in question.title.lowercase() }
            // The question first: the button we tapped may still be in the tree behind it.
            val node = question?.buttons?.firstOrNull { THROW_AWAY_ANSWER.matches(it.label.lowercase()) }
                ?: question?.takeIf { asksToThrowAway }?.buttons?.firstOrNull { PLAIN_YES.matches(it.label.lowercase()) }
                ?: driver.find(spec.dryRunCleanup)
                ?: return
            report.log(StepLevel.INFO, "clean-up: tap '${node.label}' (throw away the test post)")
            driver.click(node)
            pause()
            driver.waitForIdle()
            if (asksToThrowAway || THROW_AWAY.any { it in node.label.lowercase() }) {
                report.log(StepLevel.OK, "clean-up: test post thrown away")
                return
            }
        }
    }

    /** What the loader offers while AutoPost waits (answered without stopping the run). */
    private enum class Offer { SKIP, STALL }

    private var offer: Offer? = null

    /** Shows [choices] in the loader while the run keeps watching the screen. */
    private fun showOffer(kind: Offer, choices: List<String>, hint: String) {
        offer = kind
        driver.askInLoader(choices, hint)
    }

    private fun clearOffer() {
        if (offer == null) return
        offer = null
        driver.clearLoaderQuestion()
    }

    /** Status lines where Back got the run going again: remembered if the run then works. */
    private val stallBacksNow = LinkedHashSet<String>()

    /** "Syncing sounds 45%..." → "Syncing sounds" (the same stall, whatever the numbers). */
    private fun stallKey(status: String) = "stuck: " + status.replace(Regex("[\\d%.…]+"), " ").replace(Regex("\\s+"), " ").trim()

    /** What helped last time this app hung on [status] ("Back"), or null. */
    private fun stallAnswer(spec: PlatformSpec, status: String): String? =
        if (testNoMemory) null else memory.answerFor(spec.id, stallKey(status))?.button

    private suspend fun pressBackOnStall(spec: PlatformSpec, status: String, byYou: Boolean) {
        if (byYou) {
            report.log(StepLevel.STEP, "you chose: press Back" + if (status.isNotBlank()) " (${spec.id.label} was stuck on “$status”)" else "")
        }
        if (status.isNotBlank()) stallBacksNow += status
        driver.back()
        pause()
    }

    /** What the person picked from the listed buttons. */
    private sealed interface Pick {
        class Tap(val node: UiNode, val candidate: Candidate) : Pick
        data object ShowOnApp : Pick
        data object KeepWaiting : Pick
        data object NothingToPick : Pick
        data object MovedOn : Pick
        data object NoAnswer : Pick
    }

    /**
     * No rule and no sure guess: numbered yellow boxes around the buttons on
     * screen (icons without a name too), and "which one moves the post on?"
     * in the loader. AutoPost's best guesses come first. Buttons that throw
     * away, close, pay or log out are left out; Post / Share only after the caption.
     */
    private suspend fun askWhichButton(
        spec: PlatformSpec,
        job: PostJobEntity,
        pkg: String,
        name: String,
        onScreen: List<UiNode>,
        typed: Boolean,
        buttonsNow: List<String>,
    ): Pick {
        val (candidates, nodes) = lookAtScreen(onScreen, pkg)
        val (width, height) = screenSize(onScreen)
        val usable = candidates.filter { it.enabled && !ScreenAdvisor.isDanger(it) && (typed || !ScreenAdvisor.isPublish(it)) }
        if (usable.isEmpty()) return Pick.NothingToPick
        val guesses = ScreenAdvisor.forward(usable, width, height, memory.forwardLabels()).ranked.map { it.candidate }
        // After the caption the Post / Share button comes first (in a dry run AutoPost still stops before it).
        val publish = if (typed) usable.filter { ScreenAdvisor.isPublish(it) } else emptyList()
        val rest = usable.sortedWith(compareBy({ ScreenAdvisor.isUnlikely(it) }, { it.box.top / 60 }, { it.box.left }))
        val order = (publish + guesses + rest)
            .distinctBy { it.id }
            .take(MAX_PICK)
        val choices = order.map { c -> c.shownName.ifBlank { "icon, ${where(c.box, onScreen)}" } } +
            listOf(if (job.live) "I'll tap it on the app" else "I'll tap it on the app (not Post / Share)", "Keep waiting")
        report.log(
            StepLevel.WARN,
            "$name shows a screen AutoPost doesn't know. Asking you which button moves the post on: " +
                choices.take(order.size).joinToString(" / "),
        )
        recorder.saveDebug(driver, "${spec.id.key}_pick")
        val key = buttonsNow.joinToString("|")
        val until = SystemClock.elapsedRealtime() + SHOW_WAIT_SECONDS * 1000L
        driver.askInLoader(choices, "Tap the button that moves the post on")
        try {
            while (SystemClock.elapsedRealtime() < until) {
                val left = (until - SystemClock.elapsedRealtime()) / 1000
                report.status("$name: which button goes on?", "The buttons are numbered in yellow. ${left}s")
                delay(300)
                val picked = driver.loaderAnswer()
                if (picked != null) {
                    report.log(StepLevel.INFO, "you answered: ${choices[picked]}")
                    return when {
                        picked < order.size -> {
                            val c = order[picked]
                            val node = nodes[c.id]
                            if (node.refresh()) Pick.Tap(node, c) else Pick.MovedOn
                        }
                        picked == order.size -> Pick.ShowOnApp
                        else -> Pick.KeepWaiting
                    }
                }
                val now = driver.screenButtons(limit = 40, onScreen = driver.nodes())
                if (now.joinToString("|") != key && driver.currentPackage() == pkg) return Pick.MovedOn
            }
            return Pick.NoAnswer
        } finally {
            driver.clearLoaderQuestion()
        }
    }

    /** "top right", "bottom middle" ...: where an icon without a name is. */
    private fun where(b: Box, onScreen: List<UiNode>): String {
        val (w, h) = screenSize(onScreen)
        val cx = (b.left + b.right) / 2
        val cy = (b.top + b.bottom) / 2
        val row = when {
            cy < h / 3 -> "top"
            cy > h * 2 / 3 -> "bottom"
            else -> "middle"
        }
        val col = when {
            cx < w / 3 -> "left"
            cx > w * 2 / 3 -> "right"
            else -> "centre"
        }
        return "$row $col"
    }

    /** What the advisor did on its own. */
    private sealed interface Smart {
        /** Sure about the button that goes on: tap it. */
        class Tap(val node: UiNode, val advice: Advice) : Smart
        /** Sure about the renamed Post button: the loop now treats it as Post. */
        class PostFound(val label: String) : Smart
    }

    /** Guesses the advisor was not sure about, kept to ask the person if the screen stays. */
    private class Guess(val key: String, val advice: List<Advice>, val nodes: List<UiNode>, val isPost: Boolean)

    private sealed interface GuessAnswer {
        class Tap(val node: UiNode, val advice: Advice) : GuessAnswer
        data object PostConfirmed : GuessAnswer
        data object ShowMe : GuessAnswer
        data object MovedOn : GuessAnswer
        data object NoAnswer : GuessAnswer
    }

    /**
     * The advisor's look at a screen the rules don't know. Taps by itself only
     * when the clues agree ([Verdict.sure]); otherwise keeps its guesses in
     * [pendingGuess], asked in the loader if the screen doesn't change.
     */
    private suspend fun advise(
        spec: PlatformSpec,
        name: String,
        pkg: String,
        onScreen: List<UiNode>,
        buttonsNow: List<String>,
        typed: Boolean,
        key: String,
    ): Smart? {
        val (candidates, nodes) = lookAtScreen(onScreen, pkg)
        if (candidates.isEmpty()) return null
        val (width, height) = screenSize(onScreen)
        val screen = driver.screenName()
        if (typed) {
            val post = ScreenAdvisor.forPost(candidates, width, height)
            post.sure?.let { advice ->
                val alias = TaughtTapModel(
                    spec.id.key, screen, buttonsNow.take(8), advice.candidate.shownName, System.currentTimeMillis(),
                    viewId = nodes[advice.candidate.id].viewId, kind = TaughtTapModel.KIND_POST, by = TaughtTapModel.BY_AUTOPOST,
                )
                postAliases = postAliases + alias
                taughtNow += alias
                report.log(
                    StepLevel.WARN,
                    "$name's Post button isn't called ${names(spec.postButton)} any more. AutoPost is sure it is now $advice. " +
                        "Put the new word in platforms.json \"post\" when you can.",
                )
                return Smart.PostFound(advice.candidate.shownName)
            }
            if (post.ranked.isNotEmpty()) {
                pendingGuess = Guess(key, post.ranked, nodes, isPost = true)
                report.log(StepLevel.INFO, "AutoPost's guess for the Post button: ${post.ranked.first()}. Not sure enough to tap: it asks you if nothing else turns up.")
                return null
            }
        }
        val forward = ScreenAdvisor.forward(candidates, width, height, memory.forwardLabels(), triedByScreen[key].orEmpty())
        forward.sure?.let { advice ->
            val node = nodes[advice.candidate.id]
            triedByScreen.getOrPut(key) { HashSet() } += ScreenAdvisor.norm(advice.candidate.shownName)
            taughtNow += TaughtTapModel(
                spec.id.key, screen, buttonsNow.take(8), advice.candidate.shownName, System.currentTimeMillis(),
                viewId = node.viewId, by = TaughtTapModel.BY_AUTOPOST,
            )
            return Smart.Tap(node, advice)
        }
        if (forward.ranked.isNotEmpty()) {
            pendingGuess = Guess(key, forward.ranked, nodes, isPost = false)
            report.log(StepLevel.INFO, "AutoPost's guesses: ${forward.ranked.joinToString("; ")}. Not sure enough to tap: it asks you if the screen stays.")
        }
        return null
    }

    /**
     * The tappable things on screen, named for the advisor: their own name, else
     * the words inside them (child labels), else the words read from a screenshot.
     */
    private suspend fun lookAtScreen(onScreen: List<UiNode>, pkg: String): Pair<List<Candidate>, List<UiNode>> {
        val nodes = buttonSized(onScreen).filter {
            it.isVisible && it.packageName == pkg && it.isClickable && !it.isEditable && !it.bounds.isEmpty
        }
        val labels = onScreen.filter { it.isVisible && !it.isClickable && it.text.isNotBlank() }
        fun ownName(n: UiNode) = n.text.ifBlank { n.desc }.replace(Regex("\\s+"), " ").trim()
        fun childName(n: UiNode): String {
            val b = n.bounds
            return labels.filter { b.contains(it.bounds) }.take(2).joinToString(" ") { it.text.replace(Regex("\\s+"), " ").trim() }
        }
        val named = nodes.map { ownName(it).ifBlank { childName(it) } }
        // Only icons with no name at all need the picture read.
        val words = if (named.any { it.isBlank() }) {
            driver.capture()?.let { bitmap ->
                try {
                    textReader.read(bitmap)
                } finally {
                    bitmap.recycle()
                }
            }.orEmpty()
        } else {
            emptyList()
        }
        val candidates = nodes.mapIndexed { i, n ->
            val b = n.bounds
            val read = if (named[i].isBlank()) {
                words.filter { b.contains(it.bounds.centerX(), it.bounds.centerY()) }.joinToString(" ") { it.text }
            } else {
                ""
            }
            Candidate(i, named[i], read, n.viewId, Box(b.left, b.top, b.right, b.bottom), n.isEnabled)
        }
        return candidates to nodes
    }

    private fun screenSize(onScreen: List<UiNode>): Pair<Int, Int> {
        val w = onScreen.maxOfOrNull { it.bounds.right } ?: 1
        val h = onScreen.maxOfOrNull { it.bounds.bottom } ?: 1
        return w.coerceAtLeast(1) to h.coerceAtLeast(1)
    }

    /**
     * Asks the person in the loader about AutoPost's guess, with a box around
     * the button it means. For Post: "is this the Post button?". Otherwise:
     * which of up to two buttons goes on, or "I'll tap it myself".
     */
    private suspend fun askAboutGuess(spec: PlatformSpec, pkg: String, name: String, guess: Guess, buttonsNow: List<String>): GuessAnswer {
        val first = guess.advice.first()
        val firstName = first.candidate.shownName.ifBlank { "the marked button" }
        val choices = if (guess.isPost) {
            listOf("Yes, '$firstName' posts it", "No, it's another button")
        } else {
            guess.advice.take(2).map { "Tap '${it.candidate.shownName.ifBlank { "the marked button" }}'" } + "I'll tap it on the app"
        }
        val question = if (guess.isPost) {
            "Is '$firstName' $name's Post button now?"
        } else {
            "$name shows a screen AutoPost doesn't know. Which button goes on?"
        }
        report.log(StepLevel.WARN, "$question AutoPost's guess: $first. Asking you in the loader.")
        recorder.saveDebug(driver, "${spec.id.key}_guess")
        val key = buttonsNow.joinToString("|")
        val until = SystemClock.elapsedRealtime() + SHOW_WAIT_SECONDS * 1000L
        driver.askInLoader(choices)
        try {
            while (SystemClock.elapsedRealtime() < until) {
                val left = (until - SystemClock.elapsedRealtime()) / 1000
                report.status("$name: is AutoPost right?", "$question (marked in yellow) ${left}s")
                delay(300)
                val picked = driver.loaderAnswer()
                if (picked != null) {
                    report.log(StepLevel.INFO, "you answered: ${choices[picked]}")
                    return when {
                        guess.isPost && picked == 0 -> {
                            val alias = TaughtTapModel(
                                spec.id.key, driver.screenName(), buttonsNow.take(8), first.candidate.shownName, System.currentTimeMillis(),
                                viewId = guess.nodes[first.candidate.id].viewId, kind = TaughtTapModel.KIND_POST,
                            )
                            postAliases = postAliases + alias
                            taughtNow += alias
                            GuessAnswer.PostConfirmed
                        }
                        guess.isPost -> GuessAnswer.ShowMe
                        picked < guess.advice.size.coerceAtMost(2) -> {
                            val advice = guess.advice[picked]
                            val node = guess.nodes[advice.candidate.id]
                            if (!node.refresh()) return GuessAnswer.MovedOn
                            taughtNow += TaughtTapModel(
                                spec.id.key, driver.screenName(), buttonsNow.take(8),
                                advice.candidate.shownName.ifBlank { "icon" }, System.currentTimeMillis(), viewId = node.viewId,
                            )
                            GuessAnswer.Tap(node, advice)
                        }
                        else -> GuessAnswer.ShowMe
                    }
                }
                val now = driver.screenButtons(limit = 40, onScreen = driver.nodes())
                if (now.joinToString("|") != key && driver.currentPackage() == pkg) return GuessAnswer.MovedOn
            }
            return GuessAnswer.NoAnswer
        } finally {
            driver.clearLoaderQuestion()
        }
    }

    /** The renamed Post button, if one learned or found is on screen. */
    private sealed interface Gate {
        /** The person answered a question: look at the screen again. */
        data object Again : Gate
        data class Stop(val result: PostResultEntity) : Gate
    }

    /**
     * Android asks for a permission for the app (photos, camera…): only the person may
     * allow it, so they are asked. A log-in screen: the app is not set up for posting
     * (AutoPost never logs in), so the run stops. Null: carry on.
     */
    private suspend fun setupGate(spec: PlatformSpec, pkg: String, name: String, current: String, onScreen: List<UiNode>): Gate? {
        permissionQuestion(onScreen)?.let { (askPkg, question) ->
            val tapped = askPerson(spec, pkg, name, question, permissionFrom = askPkg)
                ?: return Gate.Stop(
                    fail(
                        spec,
                        "$name asked for a permission (“${question.title}”) and it was not answered within ${ANSWER_WAIT_SECONDS}s. " +
                            "Open $name once and allow it, then try again. Nothing was posted.",
                    ),
                )
            report.log(StepLevel.INFO, "you answered the permission question: '$tapped'")
            return Gate.Again
        }
        if (current == pkg && looksLikeLogin(spec, onScreen, pkg)) {
            return Gate.Stop(
                fail(
                    spec,
                    "$name shows a log-in screen, so it is not set up. Open $name, log in to the account to post from, " +
                        "and try again. Nothing was posted.",
                ),
            )
        }
        return null
    }

    /** The post screen is ready: pick the post button (or board), then stop (dry run) or post. */
    private suspend fun postNow(
        spec: PlatformSpec,
        job: PostJobEntity,
        pkg: String,
        name: String,
        kind: String,
        appVersion: String,
        postButton: UiNode,
        learn: (String, String) -> Unit,
    ): PostResultEntity {
        driver.hideKeyboard()
        // Pinterest: the board named in Customize (or a new private one) instead of the top board.
        val boardName = spec.board?.let { job.options[spec.id]?.get(it.option) }?.trim()?.takeIf { it.isNotEmpty() }
        val button = if (boardName != null) {
            when (val board = chooseBoard(spec, name, boardName)) {
                is BoardChoice.Found -> board.button
                is BoardChoice.Problem -> return fail(spec, board.why)
            }
        } else {
            driver.find(spec.postButton) ?: aliasPost(driver.nodes()) ?: postButton
        }
        savedBoard = if (spec.board != null) boardName ?: button.label else ""
        val (shot, dump) = recorder.saveDebug(driver, "${spec.id.key}_ready")
        val captionNote = when {
            spec.captionAfter != null -> "caption comes after saving"
            spec.captionInShare -> "caption sent with the share"
            else -> "caption typed"
        }
        report.log(StepLevel.OK, "ready to post: $captionNote, '${button.label}' button found")
        // The board changes from post to post; the step is the same ("board").
        learn("post", if (spec.board != null) "board" else button.label)
        if (!job.live) return stopDryRun(spec, job, pkg, kind, appVersion, button.label, shot, dump)
        report.log(StepLevel.STEP, "tapping '${button.label}' (LIVE)")
        driver.click(button)
        return afterPost(spec, pkg, name, job, kind, appVersion)
    }

    private sealed interface HiddenStep {
        data class Done(val result: PostResultEntity) : HiddenStep
        /** Tapped or typed; [typed] is whether the caption is in now. */
        data class Acted(val typed: Boolean) : HiddenStep
    }

    /** Set once per post: hidden-screen settings (YouTube Visibility) were handled. */
    private var hiddenSettingsDone = false

    /**
     * Some screens hide their elements from accessibility apps (YouTube's "Add details"
     * shows AutoPost an empty page): read their words from a screenshot, tap by
     * position, and type through the keyboard connection. Null: nothing known here.
     */
    private suspend fun hiddenScreenStep(
        spec: PlatformSpec,
        job: PostJobEntity,
        pkg: String,
        name: String,
        kind: String,
        appVersion: String,
        text: String,
        typed: Boolean,
        screenKey: String,
        learn: (String, String) -> Unit,
    ): HiddenStep? {
        val words = readScreenWords()
        // The screen may only have been loading (Facebook's composer is empty for a moment):
        // if it shows its elements now, go back to reading it the normal way.
        if (!hidesElements(driver.nodes(), pkg)) return HiddenStep.Acted(typed)
        val post = if (typed) wordFor(spec.postButton, words) else null
        val box = if (!typed) wordFor(spec.captionField, words) else null
        val next = if (post == null && box == null) wordFor(spec.nextButton, words) else null
        if (post == null && box == null && next == null) return null
        if (screenKey != lastHiddenNote) {
            lastHiddenNote = screenKey
            report.log(StepLevel.INFO, "$name hides this screen's buttons from AutoPost; reading its words instead: ${words.joinToString { it.text }.take(160)}")
        }
        clearOffer()
        when {
            post != null -> {
                val label = post.text.trim()
                driver.hideKeyboard()
                // Settings on this hidden screen (YouTube: Visibility), read and checked from screenshots.
                if (!hiddenSettingsDone) {
                    hiddenSettingsDone = true
                    hiddenSettings(spec, job.options[spec.id].orEmpty())?.let { return HiddenStep.Done(fail(spec, it)) }
                    if (spec.options.any { it.readWord != null && job.options[spec.id]?.containsKey(it.id) == true }) {
                        learn("settings", "settings")
                        return HiddenStep.Acted(typed) // read the screen again before posting
                    }
                }
                val (shot, dump) = recorder.saveDebug(driver, "${spec.id.key}_ready")
                report.log(StepLevel.OK, "ready to post: caption typed, '$label' found on screen")
                learn("post", label)
                if (!job.live) return HiddenStep.Done(stopDryRun(spec, job, pkg, kind, appVersion, label, shot, dump))
                report.log(StepLevel.STEP, "tapping '$label' (LIVE, by its position on screen)")
                driver.tap(post.bounds.exactCenterX(), post.bounds.exactCenterY())
                return HiddenStep.Done(afterPost(spec, pkg, name, job, kind, appVersion))
            }
            box != null -> {
                learn("caption", "caption")
                driver.tap(box.bounds.exactCenterX(), box.bounds.exactCenterY())
                pause(800, 1200)
                // Hidden boxes (YouTube's Short title) are one line: a line break there is
                // dropped and glues words together ("ignore#test"), so breaks become spaces.
                val line = text.replace(LINE_BREAKS, " ").trim()
                if (!driver.typeWithKeyboard(line)) {
                    // It finished loading under the tap: type into the real box instead.
                    if (!hidesElements(driver.nodes(), pkg)) return HiddenStep.Acted(typed = false)
                    return HiddenStep.Done(fail(spec, "caption did not appear in '${box.text.trim()}' (typed through the keyboard; this screen hides its text boxes)"))
                }
                report.log(StepLevel.OK, "caption typed into '${box.text.trim()}' (through the keyboard: $name hides its text boxes)")
                driver.hideKeyboard()
                pause()
                return HiddenStep.Acted(typed = true)
            }
            next != null -> {
                val label = next.text.trim()
                report.log(StepLevel.STEP, "tap '$label' (go to the next screen, by its position on screen)")
                report.status("$name · tap '$label'")
                learn("next", label)
                driver.tap(next.bounds.exactCenterX(), next.bounds.exactCenterY())
                pause()
                return HiddenStep.Acted(typed)
            }
        }
        return null
    }

    /** Android's permission question over the app ("Allow YouTube to access photos?"), with the package showing it. */
    private fun permissionQuestion(onScreen: List<UiNode>): Pair<String, AppQuestion>? {
        val from = onScreen.firstOrNull { it.isVisible && it.packageName in PERMISSION_PACKAGES }?.packageName ?: return null
        return findQuestion(onScreen, from)?.let { from to it }
    }

    /** A log-in / sign-up screen: a password box, or two log-in words (platforms.json common.loginWords). */
    private fun looksLikeLogin(spec: PlatformSpec, onScreen: List<UiNode>, pkg: String): Boolean {
        val mine = onScreen.filter { it.isVisible && it.packageName == pkg }
        if (mine.any { it.info.isPassword }) return true
        val words = spec.loginWords ?: return false
        return mine.flatMap { listOf(it.text.trim(), it.desc.trim()) }
            .filter { it.isNotEmpty() && words.matches(it) }
            .map { it.lowercase() }
            .distinct().size >= 2
    }

    /**
     * Settings on a screen that hides its elements (YouTube "Add details" → Visibility):
     * tap the word showing the current value, tap the wanted choice's word, leave
     * with Back, then read the screen again to check it took. Null if all set.
     * A setting that can't be checked stops the run (never "Private" posted Public).
     */
    private suspend fun hiddenSettings(spec: PlatformSpec, values: Map<String, String>): String? {
        for (option in spec.options) {
            val readWord = option.readWord ?: continue
            val value = values[option.id] ?: continue
            val choice = option.choices.firstOrNull { it.value == value } ?: continue
            val want = choice.word ?: return "${option.label}: no word for '${choice.label}' in platforms.json"
            fun showing(words: List<ScreenWords>) = words.firstOrNull { readWord.matches(it.text.trim()) }
            val now = showing(readScreenWords()) ?: return "${option.label} was not found on ${spec.id.label}'s screen"
            if (want.matches(now.text.trim())) {
                report.log(StepLevel.OK, "${option.label}: already ${choice.label}")
                continue
            }
            report.log(StepLevel.STEP, "${option.label} → ${choice.label} (read from the screen)")
            report.status("${spec.id.label} · ${option.label}", "Setting it to ${choice.label}")
            driver.tap(now.bounds.exactCenterX(), now.bounds.exactCenterY())
            pause(1200, 1600)
            val choices = readScreenWords()
            val target = choices.firstOrNull { want.matches(it.text.trim()) }
                ?: return "${option.label}: '${choice.label}' was not offered on ${spec.id.label}'s screen"
            driver.tap(target.bounds.exactCenterX(), target.bounds.exactCenterY())
            pause(800, 1200)
            // Still on the list of choices (several values showing)? Leave it with Back.
            if (readScreenWords().count { readWord.matches(it.text.trim()) } >= 2) {
                driver.back()
                pause(1200, 1600)
            }
            val after = showing(readScreenWords())
            if (after == null || !want.matches(after.text.trim())) {
                return "${option.label} could not be set to ${choice.label} (the screen shows '${after?.text?.trim() ?: "?"}'). Nothing was posted."
            }
            report.log(StepLevel.OK, "${option.label}: ${choice.label} (checked on screen)")
        }
        return null
    }

    /** When the words of a hidden screen were last read (a screenshot each time, so not every loop). */
    private var hiddenReadAt = 0L
    private var lastHiddenNote: String? = null

    /**
     * True when the app's window shows AutoPost nothing it could tap or read: no text, no
     * description, nothing tappable. YouTube's "Add details" does this; a loading screen
     * does too, which is why its words are read before anything is done.
     */
    private fun hidesElements(onScreen: List<UiNode>, pkg: String): Boolean =
        onScreen.none { it.packageName == pkg && it.isVisible && (it.text.isNotBlank() || it.desc.isNotBlank() || it.isClickable) }

    /** The words on screen with their positions (on-device text reading, no internet). */
    private suspend fun readScreenWords(): List<ScreenWords> =
        driver.capture()?.let { textReader.read(it) }.orEmpty()

    /** The first word on screen that one of [selectors] names (by its text or description pattern). */
    private fun wordFor(selectors: List<Selector>, words: List<ScreenWords>): ScreenWords? =
        words.firstOrNull { w ->
            val said = w.text.trim()
            selectors.any { s -> listOfNotNull(s.text, s.desc).any { it.matches(said) } }
        }

    /** The end of a dry run: log it, remember the path, throw the test post away (unless kept open). */
    private suspend fun stopDryRun(
        spec: PlatformSpec,
        job: PostJobEntity,
        pkg: String,
        kind: String,
        appVersion: String,
        label: String,
        shot: String?,
        dump: String?,
    ): PostResultEntity {
        report.log(StepLevel.OK, "DRY RUN: stopped before tapping '$label'. Nothing was posted.")
        rememberPath(spec, kind, appVersion)
        if (job.keepOpen) {
            report.log(StepLevel.INFO, "TEST: post screen left open")
        } else {
            cleanUpTestPost(spec, pkg)
            driver.backToAutoPost()
        }
        return PostResultEntity(spec.id, PostStatus.DRY_RUN, "stopped before '$label'", 0.0, shot, dump)
    }

    private fun aliasPost(onScreen: List<UiNode>): UiNode? = postAliases.firstNotNullOfOrNull { alias ->
        onScreen.firstOrNull { isSameButton(it, alias) }
    }

    /** [n] is the button [t] remembers: same name, or (an icon named only from the picture) the same id. */
    private fun isSameButton(n: UiNode, t: TaughtTapModel): Boolean {
        if (!n.isVisible) return false
        if (n.text.equals(t.label, ignoreCase = true) || n.desc.equals(t.label, ignoreCase = true)) return true
        return t.viewId.isNotBlank() && n.viewId == t.viewId && n.isClickable && n.text.isBlank() && n.desc.isBlank()
    }

    /** What happened when the person was asked to show the way. */
    private sealed interface ShowResult {
        data class Tapped(val label: String) : ShowResult
        /** The screen changed without a tap (it was only loading). */
        data object MovedOn : ShowResult
        data object NoAnswer : ShowResult
    }

    /**
     * A screen none of the rules know: let touches through our loader and ask
     * the person to tap the button that moves the post forward. Their tap is
     * seen by the accessibility service and remembered once the run works.
     */
    private suspend fun askPersonToShow(
        spec: PlatformSpec,
        pkg: String,
        name: String,
        screenName: String,
        buttonsNow: List<String>,
        typed: Boolean,
        live: Boolean,
    ): ShowResult {
        val final = names(spec.postButton)
        report.log(
            StepLevel.WARN,
            "$name shows a screen AutoPost doesn't know ($screenName: ${buttonsNow.take(8).joinToString()}). " +
                "Tap the button that moves the post forward on the phone. " +
                if (live) "Not $final: AutoPost taps that itself." else "This is a DRY RUN: don't tap Post / Share, that really posts.",
        )
        recorder.saveDebug(driver, "${spec.id.key}_unknown")
        val key = buttonsNow.joinToString("|")
        val askedAt = SystemClock.uptimeMillis()
        val until = SystemClock.elapsedRealtime() + SHOW_WAIT_SECONDS * 1000L
        driver.letPersonTap(true)
        try {
            while (SystemClock.elapsedRealtime() < until) {
                val left = (until - SystemClock.elapsedRealtime()) / 1000
                report.status(
                    "$name needs you once",
                    if (live) "Tap the button that continues (not $final). ${left}s" else "Tap the button that continues. Dry run: NOT Post / Share. ${left}s",
                )
                delay(500)
                driver.lastTapSince(askedAt)?.let { return ShowResult.Tapped(it) }
                val now = driver.screenButtons(limit = 40, onScreen = driver.nodes())
                if (now.joinToString("|") != key && driver.currentPackage() == pkg) return ShowResult.MovedOn
            }
            return ShowResult.NoAnswer
        } finally {
            driver.letPersonTap(false)
        }
    }

    /** A button the person showed for this screen before, if it is on screen now. */
    private fun taughtTap(onScreen: List<UiNode>, buttonsNow: List<String>): Pair<TaughtTapModel, UiNode>? {
        if (taught.isEmpty()) return null
        val screenName = driver.screenName()
        val now = buttonsNow.map { it.lowercase() }.toSet()
        return taught.asSequence()
            .filter { isSafeToReplay(it.label) }
            .filter { t ->
                val before = t.seen.map { it.lowercase() }.toSet()
                t.screen == screenName || (before.isNotEmpty() && (before intersect now).size * 2 >= before.size)
            }
            .mapNotNull { t -> onScreen.firstOrNull { n -> isSameButton(n, t) }?.let { t to it } }
            .firstOrNull()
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
        if (testNoMemory) {
            report.log(StepLevel.INFO, "TEST: would remember ${path(learnedSteps)}" +
                taughtNow.joinToString("") { "; '${it.label}' (${it.kind}, by ${it.by})" })
            return
        }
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
        stallBacksNow.forEach { status ->
            memory.rememberAnswer(spec.id, stallKey(status), "Back", listOf("Keep waiting", "Back"))
            report.log(StepLevel.OK, "learned: when ${spec.id.label} hangs on “$status”, AutoPost presses Back by itself")
        }
        if (taughtNow.isNotEmpty()) {
            memory.rememberTaught(spec.id, taughtNow.toList())
            val (yours, its) = taughtNow.partition { it.by == TaughtTapModel.BY_YOU }
            fun describe(t: TaughtTapModel) = if (t.kind == TaughtTapModel.KIND_POST) "'${t.label}' is the Post button" else "on ${t.screen} tap '${t.label}'"
            if (yours.isNotEmpty()) {
                report.log(StepLevel.OK, "learned from you: " + yours.joinToString(transform = ::describe) + ". AutoPost does it by itself next time.")
            }
            if (its.isNotEmpty()) {
                report.log(StepLevel.OK, "AutoPost worked out and remembered: " + its.joinToString(transform = ::describe) + ".")
            }
        }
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

        /** Dry-run clean-up: at most this many taps. */
        const val CLEANUP_MAX_TAPS = 5

        /** A clean-up tap with one of these words threw the test post away: stop there. */
        val THROW_AWAY = setOf("discard", "delete", "throw away", "don't save", "don’t save")

        /** A question's answer that throws the post away (dry-run clean-up only). */
        /** A yes to a question whose title already says it throws away ("Delete edits?" → "Continue"). */
        val PLAIN_YES = Regex("^(continue|ok|okay|yes)$")
        val THROW_AWAY_ANSWER = Regex("^(discard|discard post|discard changes|delete|delete draft|throw away|don.?t save)$")

        /** "openFirst": the longest wait for the app to show its own screen. */
        const val OPEN_FIRST_MAX_MS = 20_000L

        /** After this long on one screen the loader offers "Don't wait: ask me now". */
        const val OFFER_SKIP_AFTER_MS = 3_000L
        /** How far down the board list is searched for a board by name. */
        const val BOARD_MAX_SCROLLS = 8
        /** Back presses to get from wherever the app was left to its main screens. */
        const val CAPTION_AFTER_BACKS = 6
        /** How long each "caption after saving" step may take to show. */
        const val CAPTION_AFTER_WAIT_MS = 8_000L
        /** Apps that show Android's permission questions (Google's, AOSP, MIUI's). */
        val PERMISSION_PACKAGES = setOf(
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.lbe.security.miui",
        )
        /** How often a screen that hides its elements is read from a screenshot. */
        const val HIDDEN_READ_EVERY_MS = 2_500L

        /** Line breaks with the spaces around them, for one-line caption boxes. */
        private val LINE_BREAKS = Regex("\\s*\\n\\s*")

        /** The app shows the same status ("Syncing sounds...") this long: offer Keep waiting / Press Back. */
        const val STALL_ASK_AFTER_MS = 25_000L

        /** "Keep waiting" gives the app this much more time. */
        const val STALL_EXTRA_MS = 60_000L

        /** At most this many numbered buttons in "which one goes on?". */
        const val MAX_PICK = 6

        /** Same screen for this long and AutoPost has a guess it isn't sure of: ask in the loader. */
        const val ASK_GUESS_AFTER_MS = 6_000L

        /** Same screen, nothing to tap, for this long: ask the person to show the way. */
        const val TEACH_AFTER_MS = 8_000L

        /** After the caption the app may still be processing: wait longer before asking. */
        const val TEACH_AFTER_CAPTION_MS = 15_000L

        /** How long the person has to show the button. */
        const val SHOW_WAIT_SECONDS = 120
        /** How long Reddit's community search may take to show the community (it is sometimes slow). */
        const val COMMUNITY_WAIT_SECONDS = 15
        const val COMMUNITY_RETYPE_AFTER_SECONDS = 6

        /** Time left for the rest of the run after the person showed the way. */
        const val AFTER_SHOW_MS = 90_000L

        /** How long a new question waits for the person's answer. */
        const val ANSWER_WAIT_SECONDS = 120

        /** Never tapped from memory: that would post. */
        val NEVER_REPLAY = Regex("^(post|post now|share|share now|publish)$")
    }
}
