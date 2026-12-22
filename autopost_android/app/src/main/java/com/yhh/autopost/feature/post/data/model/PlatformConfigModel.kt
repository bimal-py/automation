package com.yhh.autopost.feature.post.data.model

import kotlinx.serialization.Serializable

/**
 * The JSON form of assets/platforms.json (or the editable copy on the phone).
 * Field names match the file, so the file stays readable by hand.
 */
@Serializable
data class PlatformConfigModel(
    val version: Int = 1,
    val common: CommonModel = CommonModel(),
    val platforms: List<PlatformModel> = emptyList(),
)

@Serializable
data class CommonModel(
    /** Class names of typing boxes. */
    val textBox: String = "android\\.widget\\.(EditText|AutoCompleteTextView|MultiAutoCompleteTextView)",
    /** Hint / description words of a caption box. */
    val captionHints: String = ".*(caption|description).*",
    val next: List<SelectorModel> = emptyList(),
    val dismiss: List<SelectorModel> = emptyList(),
)

@Serializable
data class PlatformModel(
    /** tiktok, instagram or facebook. */
    val id: String,
    val label: String = "",
    val packages: List<String> = emptyList(),
    val shareComponents: List<String> = emptyList(),
    /** Share screens for photos or several items (e.g. Instagram's feed, not Reels). Left out = shareComponents. */
    val photoShareComponents: List<String>? = null,
    /** Share screens for several items at once (e.g. Instagram's multi-photo post). Left out = photoShareComponents. */
    val multiShareComponents: List<String>? = null,
    val choose: List<SelectorModel> = emptyList(),
    /** Open the app normally before sharing (Facebook drops a share while it is not running). */
    val openFirst: Boolean = false,
    /** Leave out to use common.next. */
    val next: List<SelectorModel>? = null,
    /** Leave out to use the caption box built from common.textBox + common.captionHints. */
    val caption: List<SelectorModel>? = null,
    val post: List<SelectorModel> = emptyList(),
    /** Buttons that finish the post when the app asks "are you sure?" right after Post. */
    val confirm: List<SelectorModel> = emptyList(),
    /**
     * After a DRY RUN only: buttons that back out and throw away AutoPost's own
     * test post, in priority order (e.g. Discard, Close, Back). Without it the app
     * may bring the unfinished test post back on the next share.
     */
    val dryRunCleanup: List<SelectorModel> = emptyList(),
    val dryRunBack: Int = 0,
    /**
     * The app has no caption box on its share route (Pinterest: a board list). The
     * caption is sent with the shared photo instead, and the run goes straight to "post".
     */
    val captionInShare: Boolean = false,
    /** What the app shows once it took the post ("Saved to <board>"): the run counts as posted. */
    val posted: List<SelectorModel> = emptyList(),
    /** Apps without a caption box before posting (Pinterest): add the caption by editing the saved post. */
    val captionAfter: CaptionAfterModel? = null,
    /** Leave out to use common.dismiss. */
    val dismiss: List<SelectorModel>? = null,
    val options: List<OptionModel> = emptyList(),
    /** What the app takes in one post. Left out = one photo or one video. */
    val media: MediaRulesModel = MediaRulesModel(),
)

/**
 * Adds the caption after the post is saved: tap [open] in order (one tap per
 * list), type into [box], then tap [save]. If a step is missing, the post stays
 * up without its caption and the run says so.
 */
@Serializable
data class CaptionAfterModel(
    val open: List<List<SelectorModel>> = emptyList(),
    val box: List<SelectorModel> = emptyList(),
    val save: List<SelectorModel> = emptyList(),
    /** The box's character limit; longer captions are cut. 0 = no limit. */
    val maxLength: Int = 0,
)

@Serializable
data class MediaRulesModel(
    val photos: Boolean = true,
    val videos: Boolean = true,
    /** Photos and videos together in one post. */
    val mixed: Boolean = false,
    val maxItems: Int = 1,
    val maxVideos: Int = 1,
)

/** One way to recognise an element. Every field that is set must match. */
@Serializable
data class SelectorModel(
    /** Text OR description (a button with a label, or an icon with a description). */
    val button: String? = null,
    val text: String? = null,
    val desc: String? = null,
    val className: String? = null,
    val viewId: String? = null,
)

@Serializable
data class OptionModel(
    val id: String,
    val label: String,
    val description: String = "",
    /** "switch" or "choice". */
    val type: String = "switch",
    /** Tapped first when the option is not on screen yet, e.g. "More options". */
    val open: List<SelectorModel> = emptyList(),
    /** switch: the label next to the on/off switch. */
    val target: List<SelectorModel> = emptyList(),
    /** choice: the possible values. */
    val choices: List<ChoiceModel> = emptyList(),
    /** Tapped to leave the sheet; without it Back is pressed. */
    val close: List<SelectorModel> = emptyList(),
)

@Serializable
data class ChoiceModel(
    val value: String,
    val label: String,
    val select: List<SelectorModel> = emptyList(),
)
