"""Per-app settings: package names, share targets and the buttons to look for.

Apps change their screens often. When a step breaks, run
`python -m autopost dump <name>` on the screen where it stopped, look at the
texts / descriptions it lists, and adjust the selectors here.

A selector is a dict of uiautomator2 UiSelector fields, e.g.
  {"text": "Next"}  {"textMatches": "(?i)^next$"}  {"descriptionMatches": "(?i)next"}
  {"resourceId": "com.zhiliaoapp.musically:id/abc"}
Each list is tried in order; the first one on screen wins.
"""

from dataclasses import dataclass, field

Selector = dict[str, object]


def _btn(pattern: str) -> list[Selector]:
    """A button that may be a text label or an icon with a content description."""
    return [{"textMatches": pattern}, {"descriptionMatches": pattern}]


# Popups worth tapping away in any app. Keep this list harmless: never add
# words like "Discard", "Delete" or "Close" that could throw the post away.
COMMON_DISMISS: list[Selector] = _btn(
    "(?i)^(ok|okay|got it|not now|skip|allow|allow all|while using the app|"
    "only this time|try it|continue)$"
)

# Android's own "Open with" chooser on older phones.
RESOLVER_ONCE: list[Selector] = _btn("(?i)^(just once|once)$")

# Every kind of typing box. Instagram's caption box is an AutoCompleteTextView
# (it suggests hashtags), not a plain EditText.
TEXT_BOX = r"android\.widget\.(EditText|AutoCompleteTextView|MultiAutoCompleteTextView)"

CAPTION_HINTS = (
    "(?i).*(caption|description|describe|say something|what's on your mind|"
    "write something|add a description|add text).*"
)


@dataclass
class Platform:
    name: str
    # Installed package; the first one found on the phone is used.
    packages: list[str]
    # Share-target activities to prefer, most wanted first ("pkg/activity").
    # Run `python -m autopost doctor` to see what the phone actually offers.
    share_components: list[str] = field(default_factory=list)
    # Options to pick if the app (or Android) asks where to share, e.g. Reels.
    choose: list[Selector] = field(default_factory=list)
    next_button: list[Selector] = field(default_factory=lambda: _btn("(?i)^next$"))
    caption_field: list[Selector] = field(
        default_factory=lambda: [
            {"classNameMatches": TEXT_BOX, "textMatches": CAPTION_HINTS},
            {"classNameMatches": TEXT_BOX, "descriptionMatches": CAPTION_HINTS},
        ]
    )
    post_button: list[Selector] = field(default_factory=list)
    dismiss: list[Selector] = field(default_factory=lambda: list(COMMON_DISMISS))


PLATFORMS: dict[str, Platform] = {
    "tiktok": Platform(
        name="tiktok",
        # Global build first, then the build used in some Asian regions.
        packages=["com.zhiliaoapp.musically", "com.ss.android.ugc.trill"],
        # After sharing, TikTok asks "Share on TikTok: Video / Message".
        choose=_btn("(?i)^video$"),
        post_button=_btn("(?i)^post( now)?$"),
    ),
    "instagram": Platform(
        name="instagram",
        packages=["com.instagram.android"],
        # Reels first, Feed as fallback (names confirmed with `doctor` on the phone).
        share_components=[
            "com.instagram.android/com.instagram.share.handleractivity.ReelShareHandlerActivity",
            "com.instagram.android/com.instagram.share.handleractivity.ShareHandlerActivity",
        ],
        # No "Reels/Feed" choice here: the Reels screen is opened directly, and a
        # "Feed" toggle on the final screen must not be tapped by mistake.
        choose=list(RESOLVER_ONCE),
        post_button=_btn("(?i)^share$"),
    ),
    "facebook": Platform(
        name="facebook",
        packages=["com.facebook.katana"],
        # Normal post screen ("New post"), opened directly so Android doesn't ask
        # Feed / Groups / Reels / Story. For Reels use:
        # com.facebook.katana/com.facebook.inspiration.fbshorts.shareintent.InpirationFbShortsShareAlias
        share_components=[
            "com.facebook.katana/com.facebook.composer.shareintent.ImplicitShareIntentHandlerDefaultAlias",
        ],
        choose=_btn("(?i)^(news feed|feed|facebook|reel)$") + RESOLVER_ONCE,
        post_button=_btn("(?i)^(post|share|share now|publish)$"),
    ),
}
