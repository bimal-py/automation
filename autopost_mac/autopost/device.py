"""Thin helpers around uiautomator2 for finding, tapping and typing."""

import html
import random
import re
import time
from dataclasses import dataclass
from pathlib import Path

import uiautomator2 as u2

from autopost.platforms import TEXT_BOX, Selector

REMOTE_DIR = "/sdcard/Movies/AutoPost"


class SetupError(RuntimeError):
    """The phone needs a setting changed before the tool can work."""


def pick_serial(serial: str | None) -> str:
    """Which phone to use: the one given, or the only one plugged in."""
    import adbutils

    phones = [x for x in adbutils.adb.device_list() if x.get_state() == "device"]
    if serial:
        if serial not in {p.serial for p in phones}:
            found = ", ".join(f"{p.serial} ({p.prop.model})" for p in phones) or "none"
            raise SetupError(f"Phone '{serial}' is not connected. Connected: {found}")
        return serial
    if not phones:
        raise SetupError("No phone found. Plug it in, turn on USB debugging, accept the "
                         "'Allow USB debugging?' popup, then check with: adb devices")
    if len(phones) > 1:
        names = "\n".join(f"    {p.serial}  {p.prop.model}" for p in phones)
        raise SetupError("More than one phone is plugged in. Pick one with --serial, e.g.\n"
                         f"  uv run python -m autopost --serial {phones[0].serial} doctor\n{names}")
    return phones[0].serial


def connect(serial: str | None = None) -> u2.Device:
    serial = pick_serial(serial)
    try:
        d = u2.connect(serial) if serial else u2.connect()
    except Exception as e:
        # On a phone it has never used, uiautomator2's first copy of its helper
        # file sometimes fails with a bare "FAIL" while plain `adb push` works.
        # Copy it with adb, then connect again.
        print(f"  first connection failed ({type(e).__name__}), copying the helper with adb and retrying...")
        _push_helper_with_adb(serial)
        d = u2.connect(serial) if serial else u2.connect()
    d.screen_on()
    return d


def _push_helper_with_adb(serial: str | None) -> None:
    import subprocess
    from uiautomator2.core import get_apk_path
    from uiautomator2.utils import with_package_resource

    with with_package_resource("assets/u2.apk") as apk:
        cmd = ["adb"] + (["-s", serial] if serial else []) + ["push", str(apk), get_apk_path()]
        subprocess.run(cmd, check=True, capture_output=True)


def pause(lo: float = 0.8, hi: float = 2.0) -> None:
    """Random human-ish delay between actions."""
    time.sleep(random.uniform(lo, hi))


def sh(d: u2.Device, args: list[str], timeout: int = 60) -> str:
    return d.shell(args, timeout=timeout).output


def installed_packages(d: u2.Device) -> set[str]:
    out = sh(d, ["pm", "list", "packages"])
    return {line.removeprefix("package:").strip() for line in out.splitlines() if line}


# Where each brand hides the switch that lets a computer tap and type.
_TAP_SWITCH = {
    ("xiaomi", "redmi", "poco"):
        "Developer options > USB debugging (Security settings) > ON "
        "(may ask for a Mi account and a SIM card)",
    ("oppo", "oneplus", "realme"):
        "Developer options > Disable permission monitoring > ON",
}


def taps_help(d: u2.Device) -> str:
    brand = sh(d, ["getprop", "ro.product.brand"]).strip().lower()
    where = next((v for k, v in _TAP_SWITCH.items() if brand in k),
                 "Developer options: look for a switch like 'USB debugging (Security "
                 "settings)' or 'Disable permission monitoring' (most Samsung and Pixel "
                 "phones don't have one; try unplugging and re-accepting USB debugging)")
    return f"The phone blocks taps from the Mac ({brand or 'unknown brand'}). Turn on: {where}"


TAPS_BLOCKED_HELP = "The phone blocks taps from the Mac. Run `doctor` to see which setting to turn on."


def taps_allowed(d: u2.Device) -> bool:
    """Try one harmless key press (wake screen). Phones that block taps refuse it."""
    r = d.shell(["input", "keyevent", "KEYCODE_WAKEUP"], timeout=20)
    blocked = "SecurityException" in r.output or "INJECT_EVENTS" in r.output
    return r.exit_code == 0 and not blocked


def screen_locked(d: u2.Device) -> bool:
    """True if the lock screen is showing (taps can't get past a PIN or pattern)."""
    out = sh(d, ["dumpsys", "window"])
    return bool(re.search(r"(mDreamingLockscreen|isKeyguardShowing|mShowingLockscreen|"
                          r"KeyguardShowing)=true", out))


def home_package(d: u2.Device) -> str:
    """The launcher app (e.g. com.miui.home on Xiaomi), to notice when an app closes."""
    out = sh(d, ["cmd", "package", "resolve-activity", "--brief",
                 "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME"])
    last = out.strip().splitlines()[-1] if out.strip() else ""
    return last.split("/")[0] if "/" in last else ""


def can_read_videos(d: u2.Device, package: str) -> bool:
    """True if the app has the 'Photos and videos' permission.

    The share comes from the adb shell, which cannot pass on read access to a
    gallery file, so the app must be allowed to read videos itself.
    """
    out = sh(d, ["dumpsys", "package", package])
    return any(f"{perm}: granted=true" in out for perm in (
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_EXTERNAL_STORAGE",
    ))


def share_targets(d: u2.Device, package: str, mime: str = "video/*") -> list[str]:
    """Activities in `package` that accept a shared video, as 'pkg/activity'."""
    out = sh(d, ["cmd", "package", "query-activities", "--brief",
                 "-a", "android.intent.action.SEND", "-t", mime])
    targets = []
    for line in out.splitlines():
        line = line.strip()
        if line.startswith(package + "/"):
            pkg, act = line.split("/", 1)
            if act.startswith("."):
                act = pkg + act
            targets.append(f"{pkg}/{act}")
    return targets


def find(d: u2.Device, selectors: list[Selector]):
    """Return the first matching, visible UiObject, or None. No waiting."""
    for sel in selectors:
        obj = d(**sel)
        if obj.exists:
            return obj
    return None


def wait_find(d: u2.Device, selectors: list[Selector], timeout: float):
    end = time.time() + timeout
    while time.time() < end:
        obj = find(d, selectors)
        if obj is not None:
            return obj
        time.sleep(0.5)
    return None


def label(obj) -> str:
    try:
        info = obj.info
    except Exception:
        return "?"
    return info.get("text") or info.get("contentDescription") or info.get("className") or "?"


def keyboard_shown(d: u2.Device) -> bool:
    return "mInputShown=true" in sh(d, ["dumpsys", "input_method"])


def hide_keyboard(d: u2.Device) -> None:
    """Close the keyboard (and hashtag suggestions) without leaving the screen."""
    if keyboard_shown(d):
        d.press("back")
        pause(0.5, 1.0)


def _squash(s: str | None) -> str:
    """Text without spaces/line breaks, so formatting differences don't matter."""
    return re.sub(r"\s+", "", s or "")


def _same_box(d: u2.Device, obj):
    """A way to find this text box again after typing.

    `obj` was found by its hint ("Add description..."), which disappears once we
    type. So we need something that stays the same:
      1. its resource id, but only if no other element shares it
         (Facebook gives 15 elements the same hidden id "(name removed)");
      2. otherwise: the text box that currently has the keyboard focus.
    """
    info = obj.info
    rid, cls = info.get("resourceName") or "", info.get("className") or ""
    if rid and d(resourceId=rid).count == 1:
        return lambda: d(resourceId=rid)
    return lambda: d(className=cls, focused=True) if cls else d(classNameMatches=TEXT_BOX, focused=True)


def type_into(d: u2.Device, obj, text: str) -> bool:
    """Type text into a field and check it landed. Returns True if verified."""
    obj.click()
    pause(0.5, 1.0)
    box = _same_box(d, obj)
    want = _squash(text)[:15]

    def landed() -> bool:
        try:
            return want in _squash(box().get_text(timeout=3))
        except Exception:
            return False

    # Method 1: set the text directly (works in TikTok, Instagram, Facebook).
    try:
        box().set_text(text)
    except Exception:
        pass
    pause()
    if landed():
        return True
    # Method 2: copy to the phone's clipboard and press Paste. Works on new
    # Android versions where uiautomator2's own send_keys() crashes.
    try:
        box().clear_text()
        d.set_clipboard(text)
        sh(d, ["input", "keyevent", "KEYCODE_PASTE"])
    except Exception:
        return False
    pause()
    return landed()


@dataclass
class PhoneVideo:
    uri: str   # gallery address, e.g. content://media/external/video/media/123
    mime: str  # exact type, e.g. video/mp4 (Instagram ignores a vague "video/*")
    reused: bool = False  # True if this exact file was already on the phone


def push_video(d: u2.Device, local: Path) -> PhoneVideo:
    """Copy the video to the phone, index it in the gallery, return where it is.

    The name on the phone includes the file size, so running again with the same
    video reuses the copy already there instead of filling the gallery.
    """
    size = local.stat().st_size
    safe = re.sub(r"[^A-Za-z0-9._-]", "_", local.stem)
    name = f"autopost_{safe}_{size}{local.suffix.lower()}"
    remote = f"{REMOTE_DIR}/{name}"

    def gallery_id() -> str | None:
        out = sh(d, ["content", "query", "--uri", "content://media/external/video/media",
                     "--projection", "_id:_size:mime_type", "--where", f"_display_name='{name}'"])
        m = re.search(rf"_id=(\d+), _size={size}, mime_type=([\w./+-]+)", out)
        return PhoneVideo(f"content://media/external/video/media/{m.group(1)}", m.group(2)) if m else None

    if vid := gallery_id():
        vid.reused = True
    else:
        sh(d, ["mkdir", "-p", REMOTE_DIR])
        d.push(str(local), remote)
        sh(d, ["am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
               "-d", f"file://{remote}"])
    for _ in range(30):
        if vid := vid or gallery_id():
            return vid
        time.sleep(1)
    raise RuntimeError(
        f"Video was copied to {remote} but the phone's gallery did not index it. "
        "Open the Gallery app once and try again."
    )


def share_to(d: u2.Device, video: PhoneVideo, package: str, component: str | None) -> None:
    """Open the app's composer with the video already attached (Android share intent)."""
    args = ["am", "start", "-a", "android.intent.action.SEND", "-t", video.mime,
            "--eu", "android.intent.extra.STREAM", video.uri, "--grant-read-uri-permission"]
    args += ["-n", component] if component else ["-p", package]
    out = sh(d, args)
    if "Error" in out or "Exception" in out:
        raise RuntimeError(f"Could not open {package}: {out.strip()}")


def save_debug(d: u2.Device, folder: Path, name: str) -> Path:
    """Save a screenshot and the screen's UI tree, for fixing selectors."""
    folder.mkdir(parents=True, exist_ok=True)
    d.screenshot(str(folder / f"{name}.png"))
    xml = d.dump_hierarchy()
    (folder / f"{name}.xml").write_text(xml, encoding="utf-8")
    (folder / f"{name}.txt").write_text(summarize(xml), encoding="utf-8")
    return folder / f"{name}.png"


def screen_buttons(d: u2.Device, limit: int = 8) -> list[str]:
    """Short labels of the tappable things on screen, e.g. ['Next', 'Audio', 'Text']."""
    labels: list[str] = []
    for m in re.finditer(r"<node ([^>]*)>?", d.dump_hierarchy()):
        a = dict(re.findall(r'([\w-]+)="([^"]*)"', m.group(1)))
        if "systemui" in a.get("package", "") or "inputmethod" in a.get("package", ""):
            continue  # status bar and keyboard keys
        label = html.unescape(a.get("text") or a.get("content-desc") or "")
        label = " ".join(label.split())  # line breaks -> spaces
        is_button = a.get("clickable") == "true" or "Button" in a.get("class", "")
        if is_button and label and len(label) <= 30 and label not in labels:
            labels.append(label)
    return labels[:limit]


STATUS_WORDS = re.compile(r"(?i)(checking|processing|preparing|uploading|copyright|loading)")


def status_text(d: u2.Device) -> str:
    """A visible line like 'Checking for copyright issues...', or '' if none."""
    try:
        xml = d.dump_hierarchy()
    except Exception:
        return ""
    for m in re.finditer(r'text="([^"]{4,120})"', xml):
        t = " ".join(html.unescape(m.group(1)).split())
        if STATUS_WORDS.search(t):
            return t[:90]
    return ""


def summarize(xml: str) -> str:
    """One line per element that has text, a description or is clickable."""
    lines = []
    for m in re.finditer(r"<node ([^>]*)>?", xml):
        attrs = dict(re.findall(r'([\w-]+)="([^"]*)"', m.group(1)))
        text, desc = attrs.get("text", ""), attrs.get("content-desc", "")
        clickable = attrs.get("clickable") == "true"
        if not (text or desc or clickable):
            continue
        cls = attrs.get("class", "").rsplit(".", 1)[-1]
        rid = attrs.get("resource-id", "")
        flags = ("C" if clickable else "-") + ("E" if attrs.get("enabled") == "true" else "-")
        lines.append(f"[{flags}] {cls:<14} text={text!r} desc={desc!r} id={rid} {attrs.get('bounds', '')}")
    return "\n".join(lines)
