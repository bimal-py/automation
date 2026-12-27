package com.yhh.autopost.feature.post.util

import com.yhh.autopost.core.accessibility.data.driver.Selector
import com.yhh.autopost.feature.post.domain.entity.MediaRulesEntity
import com.yhh.autopost.feature.post.domain.entity.OptionType
import com.yhh.autopost.feature.post.domain.entity.PlatformId

/**
 * Per-app settings the posting engine works with: package names, share
 * screens, the buttons to look for, and the optional settings.
 *
 * They are no longer written here: they are read from platforms.json
 * (assets/platforms.json, or the editable copy on the phone) by
 * PlatformConfigStore. When an app renames a button, change that file.
 */
data class PlatformSpec(
    val id: PlatformId,
    /** Installed package; the first one found on the phone is used. */
    val packages: List<String>,
    /** Share screens to prefer ("pkg/activity"), most wanted first. */
    val shareComponents: List<String> = emptyList(),
    /** Share screens for photos or several items (e.g. Instagram's feed instead of Reels). */
    val photoShareComponents: List<String> = shareComponents,
    /** Share screens for several items at once. */
    val multiShareComponents: List<String> = photoShareComponents,
    /** Open the app normally before sharing, and wait for it (some apps drop a share while closed). */
    val openFirst: Boolean = false,
    /** Options to pick if the app (or Android) asks where to share. */
    val choose: List<Selector> = emptyList(),
    val nextButton: List<Selector> = emptyList(),
    val captionField: List<Selector> = emptyList(),
    val postButton: List<Selector> = emptyList(),
    /** Answers that finish the post when the app asks "are you sure?" right after Post. */
    val confirm: List<Selector> = emptyList(),
    val dismiss: List<Selector> = emptyList(),
    /** After a dry run only: back out and throw away AutoPost's own test post. */
    val dryRunCleanup: List<Selector> = emptyList(),
    /** After a DRY RUN: press the phone's Back key this many times first (TikTok: once leaves its post screen). */
    val dryRunBack: Int = 0,
    /** No caption box: the caption goes along with the share (Pinterest). */
    val captionInShare: Boolean = false,
    /** Share as a fresh start (closes what the app had open first). */
    val shareFresh: Boolean = false,
    /** Shown by the app once it took the post (Pinterest: "Saved to <board>"). */
    val posted: List<Selector> = emptyList(),
    /** Pinterest: the caption is added by editing the saved Pin. */
    val captionAfter: CaptionAfterSpec? = null,
    /** Words of a log-in screen (platforms.json common.loginWords). */
    val loginWords: Regex? = null,
    /** Pinterest: the board named in Customize (created private if missing). */
    val board: BoardPickSpec? = null,
    /** Reddit: the community named in Customize, picked from the app's list after Next. */
    val community: CommunityPickSpec? = null,
    /** Reddit: the flair named in Customize (empty: None), when the community asks for one. */
    val flair: FlairPickSpec? = null,
    /** How the caption is shaped for this app (Reddit's title). */
    val captionRules: CaptionRules = CaptionRules(),
    /** Every typing box (the last-resort caption box). */
    val textBox: List<Selector> = emptyList(),
    /** Settings the user can choose in the app's "Customize" popup. */
    val options: List<OptionSpec> = emptyList(),
    /** What the app takes in one post (photos, videos, how many). */
    val media: MediaRulesEntity = MediaRulesEntity(),
)

/** One setting on the app's post screen (or in a sheet it opens). */
data class OptionSpec(
    val id: String,
    val label: String,
    val type: OptionType,
    /** Tapped first when the setting is not on screen, e.g. "More options". */
    val open: List<Selector>,
    /** Switch: the label next to the on/off switch. */
    val target: List<Selector>,
    val choices: List<ChoiceSpec>,
    /** Tapped to leave the sheet; empty = press Back. */
    val close: List<Selector>,
    /** Screens that hide their elements: the word showing the current value (read from a screenshot). */
    val readWord: Regex? = null,
)

/** See BoardPickModel: find the row named [option]'s value, or create it (private). */
data class BoardPickSpec(
    val option: String,
    val row: List<Selector>,
    val create: List<Selector>,
    val nameBox: List<Selector>,
    val privateSwitch: List<Selector>,
    val createButton: List<Selector>,
)

/** See CommunityPickModel: type the name into [search] when [sheet] shows, tap "r/<name>" only. */
data class CommunityPickSpec(
    val option: String,
    val sheet: List<Selector>,
    val search: List<Selector>,
    val retry: List<Selector> = emptyList(),
)

/** See FlairPickModel. */
data class FlairPickSpec(
    val option: String,
    val sheet: List<Selector>,
    val row: String,
    val none: String,
    val apply: List<Selector>,
)

/** No [hashtags], [oneLine], at most [maxLength] characters (0 = no limit). */
data class CaptionRules(val hashtags: Boolean = true, val maxLength: Int = 0, val oneLine: Boolean = false) {
    /** [caption] and [tags] ("#a #b") shaped for the app. */
    fun shape(caption: String, tags: String): String {
        var text = if (!hashtags || tags.isBlank()) caption.trim() else "${caption.trim()}\n\n$tags".trim()
        if (oneLine) text = text.replace(Regex("\\s+"), " ").trim()
        if (maxLength > 0 && text.length > maxLength) text = text.take(maxLength).trimEnd()
        return text
    }
}

/** Taps [open] one by one, types into [box], taps [save]. */
data class CaptionAfterSpec(
    val home: List<Selector>,
    val reach: List<List<Selector>>,
    val open: List<List<Selector>>,
    val boardCheck: List<Selector>,
    val box: List<Selector>,
    val save: List<Selector>,
    val maxLength: Int,
)

data class ChoiceSpec(val value: String, val label: String, val select: List<Selector>, val word: Regex? = null)

object PlatformSpecs {
    /** The file inside the APK, and the name of the editable copy. */
    const val FILE_NAME = "platforms.json"

    /**
     * Words that must never be in a "dismiss" pattern: tapping them could
     * throw the post away. The loader refuses a file that has them.
     */
    val UNSAFE_DISMISS_WORDS = listOf("discard", "delete", "close", "cancel", "remove")
}
