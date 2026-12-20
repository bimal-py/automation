package com.yhh.autopost.feature.post.util

import com.yhh.autopost.feature.post.domain.entity.PlatformId
import com.yhh.autopost.core.accessibility.data.driver.Selector
import com.yhh.autopost.core.accessibility.data.driver.Selector.Companion.btn
import com.yhh.autopost.core.accessibility.data.driver.Selector.Companion.rx

/**
 * Per-app settings: package names, share screens and the buttons to look for.
 * A straight port of the Mac tool's platforms.py, which was tested on TikTok
 * (Redmi), Instagram and Facebook (OnePlus).
 *
 * When an app changes a screen and a run fails, open the run folder: the
 * `<app>_failed.txt` file lists every text / description on that screen. Adjust
 * the patterns here to match.
 */
data class PlatformSpec(
    val id: PlatformId,
    /** Installed package; the first one found on the phone is used. */
    val packages: List<String>,
    /** Share screens to prefer ("pkg/activity"), most wanted first. */
    val shareComponents: List<String> = emptyList(),
    /** Options to pick if the app (or Android) asks where to share. */
    val choose: List<Selector> = emptyList(),
    val nextButton: List<Selector> = btn("^next$"),
    val captionField: List<Selector> = listOf(
        Selector(className = rx(PlatformSpecs.TEXT_BOX), text = rx(PlatformSpecs.CAPTION_HINTS)),
        Selector(className = rx(PlatformSpecs.TEXT_BOX), desc = rx(PlatformSpecs.CAPTION_HINTS)),
    ),
    val postButton: List<Selector> = emptyList(),
    val dismiss: List<Selector> = PlatformSpecs.COMMON_DISMISS,
)

object PlatformSpecs {
    /**
     * Popups worth tapping away in any app. Keep this harmless: never add words
     * like "Discard", "Delete" or "Close" that could throw the post away.
     */
    val COMMON_DISMISS: List<Selector> = btn(
        "^(ok|okay|got it|not now|skip|allow|allow all|while using the app|only this time|try it|continue)$",
    )

    /** Android's own "Open with" chooser on older phones. */
    val RESOLVER_ONCE: List<Selector> = btn("^(just once|once)$")

    /** Every kind of typing box. Instagram's caption box is an AutoCompleteTextView. */
    const val TEXT_BOX = "android\\.widget\\.(EditText|AutoCompleteTextView|MultiAutoCompleteTextView)"

    const val CAPTION_HINTS =
        ".*(caption|description|describe|say something|what's on your mind|write something|add a description|add text).*"

    val tiktok = PlatformSpec(
        id = PlatformId.TIKTOK,
        // Global build first, then the build used in some Asian regions.
        packages = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        // After sharing, TikTok asks "Share on TikTok: Video / Message".
        choose = btn("^video$"),
        postButton = btn("^post( now)?$"),
    )

    val instagram = PlatformSpec(
        id = PlatformId.INSTAGRAM,
        packages = listOf("com.instagram.android"),
        // Reels first, Feed as fallback.
        shareComponents = listOf(
            "com.instagram.android/com.instagram.share.handleractivity.ReelShareHandlerActivity",
            "com.instagram.android/com.instagram.share.handleractivity.ShareHandlerActivity",
        ),
        // No "Reels/Feed" choice: Reels is opened directly, and a "Feed" toggle
        // on the final screen must not be tapped by mistake.
        choose = RESOLVER_ONCE,
        postButton = btn("^share$"),
    )

    val facebook = PlatformSpec(
        id = PlatformId.FACEBOOK,
        packages = listOf("com.facebook.katana"),
        // Normal post screen ("New post"), opened directly so Android doesn't ask
        // Feed / Groups / Reels / Story. For Reels use:
        // com.facebook.katana/com.facebook.inspiration.fbshorts.shareintent.InpirationFbShortsShareAlias
        shareComponents = listOf(
            "com.facebook.katana/com.facebook.composer.shareintent.ImplicitShareIntentHandlerDefaultAlias",
        ),
        choose = btn("^(news feed|feed|facebook|reel)$") + RESOLVER_ONCE,
        postButton = btn("^(post|share|share now|publish)$"),
    )

    fun of(id: PlatformId): PlatformSpec = when (id) {
        PlatformId.TIKTOK -> tiktok
        PlatformId.INSTAGRAM -> instagram
        PlatformId.FACEBOOK -> facebook
    }
}
