"""Post one video to one app by reacting to whatever screen is showing."""

import json
import time
from dataclasses import dataclass
from pathlib import Path

import uiautomator2 as u2

from autopost import device as dev
from autopost import progress as ui
from autopost.platforms import TEXT_BOX, Platform


@dataclass
class Result:
    platform: str
    status: str  # "posted" | "dry-run" | "failed" | "skipped"
    detail: str = ""
    seconds: float = 0.0


def build_caption(caption: str, hashtags: list[str]) -> str:
    tags = " ".join("#" + t.strip().lstrip("#") for t in hashtags if t.strip())
    return f"{caption.strip()}\n\n{tags}".strip() if tags else caption.strip()


def resolve_package(d: u2.Device, p: Platform, installed: set[str]) -> str | None:
    return next((pkg for pkg in p.packages if pkg in installed), None)


def resolve_component(d: u2.Device, p: Platform, package: str) -> str | None:
    if not p.share_components:
        return None
    offered = set(dev.share_targets(d, package))
    return next((c for c in p.share_components if c in offered), None)


def post_one(d: u2.Device, p: Platform, video: dev.PhoneVideo, text: str, *, live: bool,
             run_dir: Path, installed: set[str], timeout: float = 180,
             post_wait: float = 40) -> Result:
    t0 = time.time()
    res = _post_one(d, p, video, text, live=live, run_dir=run_dir, installed=installed,
                    timeout=timeout, post_wait=post_wait)
    res.seconds = time.time() - t0
    return res


def _post_one(d, p, video, text, *, live, run_dir, installed, timeout, post_wait) -> Result:
    ui.step(f"checking {p.name}", 1)
    package = resolve_package(d, p, installed)
    if not package:
        ui.warn(f"not installed (looked for {', '.join(p.packages)}), skipping", 2)
        return Result(p.name, "skipped", f"none of {p.packages} installed")
    ui.info(f"app: {package}", 2)

    if not dev.can_read_videos(d, package):
        why = ("app has no 'Photos and videos' permission "
               "(Settings > Apps > Permissions > Photos and videos > Allow all)")
        ui.fail(why, 2)
        return Result(p.name, "failed", why)
    ui.info("permission 'Photos and videos': allowed", 2)

    component = resolve_component(d, p, package)
    ui.info(f"share screen: {component.split('/')[-1].rsplit('.', 1)[-1] if component else 'app default'}", 2)

    ui.step(f"opening {p.name} with the video attached ({video.mime})", 1)
    d.press("home")
    dev.pause()
    dev.share_to(d, video, package, component)
    with ui.Spinner(f"waiting for {p.name} to open", 2):
        dev.pause(2.5, 4.0)

    typed = False
    end = time.time() + timeout
    last_action = None
    repeats = 0
    home = dev.home_package(d)
    started = time.time()
    seen_app = False
    last_screen = None
    waiting: ui.Spinner | None = None  # spinner shown while nothing can be done yet

    def stop_waiting() -> None:
        nonlocal waiting
        if waiting:
            waiting.__exit__(None, None, None)
            waiting = None

    def wait_note(msg: str) -> None:
        nonlocal waiting
        if waiting is None:
            waiting = ui.Spinner(msg, 2).__enter__()
        waiting.text = msg

    try:
        while time.time() < end:
            # Which screen are we on? Print it once each time it changes.
            cur = d.app_current()
            current, activity = cur.get("package", ""), cur.get("activity", "")
            seen_app = seen_app or current == package
            if current == home and (seen_app or time.time() - started > 10):
                stop_waiting()
                return _fail(d, p, run_dir, "the app closed and the phone is on the home screen "
                             "(often: it could not read the video)")
            if (current, activity) != last_screen:
                last_screen = (current, activity)
                stop_waiting()
                ui.info(f"screen: {activity.rsplit('.', 1)[-1] or current}"
                        f"  buttons: {', '.join(dev.screen_buttons(d)) or '(none yet)'}", 2)

            action = None
            if typed and (btn := dev.find(d, p.post_button)):
                if not btn.info.get("enabled", True):
                    wait_note(f"'{dev.label(btn)}' is greyed out, the app is still processing the video")
                    time.sleep(2)
                    continue
                stop_waiting()
                dev.hide_keyboard(d)
                shot = dev.save_debug(d, run_dir, f"{p.name}_ready")
                ui.ok(f"ready to post: caption typed, '{dev.label(btn)}' button found", 1)
                ui.info(f"screenshot: {shot}", 2)
                if not live:
                    ui.ok(f"DRY RUN: stopped before tapping '{dev.label(btn)}'. Nothing was posted.", 1)
                    d.press("home")
                    return Result(p.name, "dry-run", str(shot))
                ui.step(f"tapping '{dev.label(btn)}' (LIVE)", 1)
                btn.click()
                ui.countdown(post_wait, "uploading, keep the phone connected")
                after = dev.save_debug(d, run_dir, f"{p.name}_after")
                if dev.find(d, p.post_button) and dev.find(d, p.caption_field):
                    return _fail(d, p, run_dir, f"still on the post screen after tapping. See {after}")
                ui.ok(f"posted. Screenshot: {after}", 1)
                d.press("home")
                return Result(p.name, "posted", str(after))

            elif obj := dev.find(d, p.choose):
                action = f"tap '{dev.label(obj)}' (the app asks where to share)"
                stop_waiting()
                obj.click()

            elif not typed and (field := dev.find(d, p.caption_field)):
                stop_waiting()
                typed = _type_caption(d, p, run_dir, field, text)
                if not typed:
                    return _fail(d, p, run_dir, "caption did not appear in the text field")
                action = "type caption"

            elif obj := dev.find(d, p.next_button):
                action = f"tap '{dev.label(obj)}' (go to the next screen)"
                stop_waiting()
                obj.click()

            elif obj := dev.find(d, p.dismiss):
                action = f"tap '{dev.label(obj)}' (close a popup)"
                stop_waiting()
                obj.click()

            elif not typed and (field := dev.find(d, [{"classNameMatches": TEXT_BOX}])):
                # Last resort: the only text box on a screen with nothing else to do.
                stop_waiting()
                ui.warn("no caption box found by name, using the only text box on screen", 2)
                typed = _type_caption(d, p, run_dir, field, text)
                if not typed:
                    return _fail(d, p, run_dir, "caption did not appear in the text field")
                action = "type caption (generic box)"

            if action:
                if not action.startswith("type caption"):
                    ui.step(action, 2)
                repeats = repeats + 1 if action == last_action else 0
                last_action = action
                if repeats >= 4:
                    return _fail(d, p, run_dir, f"stuck repeating: {action}")
                dev.pause()
            else:
                left = end - time.time()
                status = dev.status_text(d)  # e.g. "Checking for copyright issues..."
                if typed:
                    msg = (f"caption done, waiting for the {_names(p.post_button)} button "
                           f"(the app may still be processing or checking the video)")
                else:
                    msg = "nothing to tap yet, waiting for the screen to change"
                wait_note(f"{msg}{f'. App says: {status}' if status else ''}. "
                          f"Gives up in {left:.0f}s")
                time.sleep(1.5)

        what = f"the {_names(p.post_button)} button never appeared" if typed else "nothing to tap"
        return _fail(d, p, run_dir, f"timed out after {timeout:.0f}s: {what}")
    finally:
        stop_waiting()


def _names(selectors) -> str:
    """'Post' / 'Share now' style names from selectors, for messages."""
    pat = str(next((v for sel in selectors for v in sel.values()), ""))
    inner = pat.removeprefix("(?i)^").removesuffix("$").strip("()")
    return "/".join(f"'{w}'" for w in inner.replace("( now)?", " (now)").split("|")) or "post"


def _type_caption(d, p: Platform, run_dir: Path, field, text: str) -> bool:
    preview = text.replace("\n", " ⏎ ")
    ui.step(f"typing caption: \"{preview[:60]}{'…' if len(preview) > 60 else ''}\"", 2)
    with ui.Spinner("typing and checking it landed", 3):
        ok = dev.type_into(d, field, text)
    if ok:
        ui.ok("caption is in the box", 3)
        with ui.Spinner("closing the keyboard", 3):
            dev.hide_keyboard(d)
    return ok


def _fail(d: u2.Device, p: Platform, run_dir: Path, why: str) -> Result:
    shot = dev.save_debug(d, run_dir, f"{p.name}_failed")
    ui.fail(f"{p.name} FAILED: {why}", 1)
    ui.info(f"screen saved: {shot}", 2)
    ui.info(f"button list:  {shot.with_suffix('.txt')}", 2)
    return Result(p.name, "failed", why)


def append_log(path: Path, entry: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("a", encoding="utf-8") as f:
        f.write(json.dumps(entry, ensure_ascii=False) + "\n")
