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
    /**
     * Words of a log-in / sign-up screen. Two of them on the app's screen (or a
     * password box) mean the app is not set up: the run stops, nothing is posted.
     */
    val loginWords: String = "^(log ?in|sign in|sign up|create (an |new )?account|forgot( your)? password\\??|continue with (google|facebook|apple|email|phone))$",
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
    /**
     * Share as a fresh start: closes what the app had open first. Pinterest needs it:
     * if it was left open, Android only brings that screen back, not "Save to board".
     */
    val shareFresh: Boolean = false,
    /** What the app shows once it took the post ("Saved to <board>"): the run counts as posted. */
    val posted: List<SelectorModel> = emptyList(),
    /** Apps without a caption box before posting (Pinterest): add the caption by editing the saved post. */
    val captionAfter: CaptionAfterModel? = null,
    /** Pinterest: save to the board named in a text setting, or create it (private). */
    val board: BoardPickModel? = null,
    /** Reddit: post to the community named in a text setting (picked from the app's list after Next). */
    val community: CommunityPickModel? = null,
    /** Reddit: the post flair named in a text setting (empty: "None"), from the sheet some communities show. */
    val flair: FlairPickModel? = null,
    /** How the caption is shaped for this app. Left out = caption + hashtags, as typed. */
    val captionRules: CaptionRulesModel = CaptionRulesModel(),
    /** Leave out to use common.dismiss. */
    val dismiss: List<SelectorModel>? = null,
    val options: List<OptionModel> = emptyList(),
    /** What the app takes in one post. Left out = one photo or one video. */
    val media: MediaRulesModel = MediaRulesModel(),
)

/**
 * Picks the community to post to by name, from the text setting [option]
 * (Reddit shows its list after Next). When [sheet] is on screen, the name goes
 * into [search] and only the row named exactly "r/<name>" is tapped. No exact
 * match: the run stops. A suggested community is never picked.
 */
@Serializable
data class CommunityPickModel(
    val option: String,
    /** Something only the community list shows (its title). */
    val sheet: List<SelectorModel>,
    /** The list's search box. */
    val search: List<SelectorModel>,
    /** The list's "try again" button when the search could not load (Reddit: "Retry"). */
    val retry: List<SelectorModel> = emptyList(),
)

/**
 * The flair sheet some communities show after the community is chosen: taps the
 * row whose description is [row] with {name} = the text setting [option] (or [none]
 * when the setting is empty), then [apply].
 */
@Serializable
data class FlairPickModel(
    val option: String,
    val sheet: List<SelectorModel>,
    /** Regex of a row's description, {name} is the flair ("^flair {name}$"). */
    val row: String,
    val none: String = "None",
    val apply: List<SelectorModel>,
)

/** Reddit's title: no hashtags, one line, at most 300 characters. */
@Serializable
data class CaptionRulesModel(
    val hashtags: Boolean = true,
    /** 0 = no limit. */
    val maxLength: Int = 0,
    val oneLine: Boolean = false,
)

/**
 * Picks where the post goes by name (a Pinterest board), from the text setting
 * [option]. A row whose name matches is tapped; when none does, [create] opens
 * the new-board form: the name goes into [nameBox], [privateSwitch] is turned
 * on, and [createButton] (which also saves the post) is the post button.
 * Empty setting: the app's own post button (the top board) as before.
 */
@Serializable
data class BoardPickModel(
    val option: String,
    /** One row of the list; its name is its text / description or a text inside it. */
    val row: List<SelectorModel>,
    val create: List<SelectorModel> = emptyList(),
    val nameBox: List<SelectorModel> = emptyList(),
    val privateSwitch: List<SelectorModel> = emptyList(),
    val createButton: List<SelectorModel> = emptyList(),
)

/**
 * Adds the caption after the post is saved. The app may be left on any screen,
 * so: press Back until [home] shows (reopening the app if needed), tap [reach]
 * in order, then [open] in order (one tap per list), type into [box] (it must
 * be empty: else it is not the new post), then tap [save]. [boardCheck], when
 * set, must show the board just used after the first [open] tap. If anything
 * is missing, the post stays up without its caption and the run says so.
 */
@Serializable
data class CaptionAfterModel(
    val home: List<SelectorModel> = emptyList(),
    val reach: List<List<SelectorModel>> = emptyList(),
    val open: List<List<SelectorModel>> = emptyList(),
    val boardCheck: List<SelectorModel> = emptyList(),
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
    /**
     * For screens that hide their elements (YouTube's upload): the on-screen word
     * that shows the current value (e.g. "^(public|unlisted|private)$"). It is
     * tapped to open the choices, each found by its [ChoiceModel.word].
     */
    val readWord: String? = null,
)

@Serializable
data class ChoiceModel(
    val value: String,
    val label: String,
    val select: List<SelectorModel> = emptyList(),
    /** The choice's word on a screen that hides its elements (see OptionModel.readWord). */
    val word: String? = null,
)
