package com.yhh.autopost.feature.post.data.model

import kotlinx.serialization.Serializable

/**
 * learned/workflows.json: the path each app took the last time it worked.
 * Written by AutoPost after every successful run; readable by hand after `adb pull`.
 */
@Serializable
data class WorkflowMemoryModel(
    val version: Int = 1,
    val workflows: List<LearnedWorkflowModel> = emptyList(),
    /** Questions apps asked after Post, and the answer that got the post through. */
    val answers: List<LearnedAnswerModel> = emptyList(),
    /** Buttons the person showed on screens AutoPost did not know. */
    val taught: List<TaughtTapModel> = emptyList(),
)

/**
 * "On this screen AutoPost was stuck; the person tapped X and the run worked."
 * Next time the same screen shows, AutoPost taps X by itself.
 */
@Serializable
data class TaughtTapModel(
    val app: String,
    /** The screen's name, e.g. "MediaCaptureActivity". */
    val screen: String,
    /** Some buttons that were on it: how it is recognised later. */
    val seen: List<String> = emptyList(),
    /** The button tapped: its name, or the words read on it (see [viewId]). */
    val label: String,
    val learnedAt: Long = 0,
    /** Its id, to find an icon again whose name was only read from the screenshot. */
    val viewId: String = "",
    /** "next": goes on to the next screen. "post": the final Post button under a new name. */
    val kind: String = KIND_NEXT,
    /** Who worked it out: "you" (the person showed or confirmed it) or "autopost" (AutoPost was sure). */
    val by: String = BY_YOU,
) {
    companion object {
        const val KIND_NEXT = "next"
        const val KIND_POST = "post"
        const val BY_YOU = "you"
        const val BY_AUTOPOST = "autopost"
    }
}

/**
 * "TikTok asked X, the person tapped Y, and the post went through."
 * Next time the same question comes, AutoPost taps Y by itself.
 */
@Serializable
data class LearnedAnswerModel(
    val app: String,
    /** The question's title as the app showed it. */
    val question: String,
    /** The button that was tapped, e.g. "Confirm". */
    val button: String,
    /** All the buttons it offered, for the record. */
    val choices: List<String> = emptyList(),
    val learnedAt: Long = 0,
    /** Times it was used since. */
    val used: Int = 0,
)

/**
 * What a path is compared on: the taps and the caption. Settings and
 * "are you sure?" answers depend on the run, not on the app, so they don't count.
 */
fun List<LearnedStepModel>.pathKey(): List<Pair<String, String>> =
    filter { it.action != "settings" }.map { it.action to it.label.lowercase() }

@Serializable
data class LearnedWorkflowModel(
    /** tiktok, instagram, facebook. */
    val app: String,
    /** "photo" (one), "photos" (several), "video" (one) or "mixed" (several with a video). */
    val kind: String,
    /** The app's version when it last worked, e.g. "48.2.4". */
    val appVersion: String = "",
    val updatedAt: Long = 0,
    /** Successful runs in a row that took this same path. */
    val successes: Int = 1,
    val steps: List<LearnedStepModel> = emptyList(),
    /** The path before the last change, to show what the app changed. */
    val previousSteps: List<LearnedStepModel> = emptyList(),
    val changedAt: Long? = null,
)

@Serializable
data class LearnedStepModel(
    /** The screen's name, e.g. "SAASceneWrapperActivity". */
    val screen: String,
    /** Some buttons that were on that screen: how it is recognised later. */
    val seen: List<String> = emptyList(),
    /** choose, next, dismiss, caption, settings or post. */
    val action: String,
    /** What was tapped, e.g. "Video", "Next". */
    val label: String,
)
