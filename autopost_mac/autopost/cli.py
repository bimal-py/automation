"""Command line: doctor / dump / post."""

import argparse
import shutil
import sys
import time
import tomllib
from datetime import datetime
from pathlib import Path

from autopost import device as dev
from autopost import media
from autopost import progress as ui
from autopost.platforms import PLATFORMS
from autopost.runner import Result, append_log, build_caption, post_one

ROOT = Path.cwd()
RUNS = ROOT / "runs"


def cmd_doctor(args) -> int:
    d = dev.connect(args.serial)
    info = d.device_info
    print(f"Phone: {info.get('brand')} {info.get('model')}  Android {info.get('version')}  "
          f"serial {info.get('serial')}")
    print("  taps from Mac: " + ("allowed" if dev.taps_allowed(d) else
                                 "BLOCKED. " + dev.taps_help(d)))
    print("  screen:        " + ("LOCKED. Unlock it (or turn off the screen lock) before posting"
                                 if dev.screen_locked(d) else "unlocked"))
    installed = dev.installed_packages(d)
    for name, p in PLATFORMS.items():
        pkg = next((x for x in p.packages if x in installed), None)
        if not pkg:
            print(f"  {name:<10} NOT INSTALLED (looked for {', '.join(p.packages)})")
            continue
        print(f"  {name:<10} {pkg}")
        if not dev.can_read_videos(d, pkg):
            print(f"               WARNING: no 'Photos and videos' permission. Settings > Apps >"
                  f" {name} > Permissions > Photos and videos > Allow all")
        for t in dev.share_targets(d, pkg):
            mark = "  <- used" if t in p.share_components else ""
            print(f"               share target: {t}{mark}")
    return 0


def cmd_dump(args) -> int:
    d = dev.connect(args.serial)
    folder = RUNS / "dumps"
    shot = dev.save_debug(d, folder, args.name)
    print((folder / f"{args.name}.txt").read_text())
    print(f"\nSaved {shot} and {shot.with_suffix('.xml')}")
    return 0


def cmd_post(args) -> int:
    jobs_file = Path(args.jobs)
    jobs = tomllib.loads(jobs_file.read_text(encoding="utf-8")).get("post", [])
    if not jobs:
        print(f"No [[post]] entries in {jobs_file}")
        return 1

    only = set(args.only.split(",")) if args.only else None
    unknown = (only or set()) - PLATFORMS.keys()
    if unknown:
        print(f"Unknown platform(s): {', '.join(sorted(unknown))}. Use: {', '.join(PLATFORMS)}")
        return 1

    t_start = time.time()
    ui.title(f"autopost: {'LIVE, this will really post' if args.live else 'DRY RUN, nothing will be posted'}")

    ui.step("connecting to the phone")
    with ui.Spinner("starting the phone helper"):
        d = dev.connect(args.serial)
    info = d.device_info
    ui.ok(f"connected: {info.get('brand')} {info.get('model')}, Android {info.get('version')}", 1)
    with ui.Spinner("checking taps and screen lock"):
        taps, locked = dev.taps_allowed(d), dev.screen_locked(d)
    if not taps:
        ui.fail(dev.taps_help(d), 1)
        return 1
    ui.ok("taps from the Mac are allowed", 1)
    if locked:
        ui.fail("the screen is locked. Unlock it and run again.", 1)
        return 1
    ui.ok("screen is unlocked", 1)
    installed = dev.installed_packages(d)

    # Keep only the latest run: delete earlier logs, screenshots and dumps.
    if RUNS.exists():
        shutil.rmtree(RUNS)
        ui.info("deleted logs and screenshots of earlier runs")
    run_dir = RUNS / datetime.now().strftime("%Y%m%d-%H%M%S")
    ui.info(f"this run's log and screenshots: {run_dir}")

    failures = 0
    summary: list[tuple[str, ...]] = []
    for i, job in enumerate(jobs, 1):
        video = (jobs_file.parent / job["video"]).expanduser().resolve()
        platforms = [p for p in job.get("platforms", list(PLATFORMS)) if not only or p in only]
        ui.title(f"Video {i} of {len(jobs)}: {video.name} -> {', '.join(platforms)}")
        if not platforms:
            listed = ", ".join(job.get("platforms", list(PLATFORMS)))
            ui.warn(f"skipped: --only {args.only} is not in this video's platforms in "
                    f"{jobs_file.name} ({listed}). Add it there to post this video to it.")
            continue
        if not video.exists():
            ui.fail(f"video not found: {video}")
            failures += 1
            continue

        ui.step("preparing the video")
        ready = media.prepare(video)
        ui.step("copying the video to the phone")
        size_mb = ready.stat().st_size / 1e6
        with ui.Spinner(f"copying {size_mb:.1f} MB and adding it to the gallery"):
            on_phone = dev.push_video(d, ready)
        ui.ok(("already on the phone, reused it" if on_phone.reused else "copied")
              + f": {on_phone.uri} ({on_phone.mime})", 1)

        for n, name in enumerate(platforms, 1):
            p = PLATFORMS[name]
            caption = job.get("captions", {}).get(name, job.get("caption", ""))
            tags = job.get("hashtags_by_platform", {}).get(name, job.get("hashtags", []))
            ui.title(f"  App {n} of {len(platforms)}: {name}")
            t0 = time.time()
            try:
                res = post_one(d, p, on_phone, build_caption(caption, tags), live=args.live,
                               run_dir=run_dir, installed=installed,
                               post_wait=args.post_wait, timeout=args.timeout)
            except Exception as e:  # keep going with the other apps
                msg = str(e)
                if "INJECT_EVENTS" in msg:
                    msg = dev.taps_help(d)
                else:  # keep errors to one readable line, not a Java stack trace
                    msg = f"{type(e).__name__}: {msg.splitlines()[0][:200] if msg else ''}"
                res = Result(name, "failed", msg, time.time() - t0)
                ui.fail(f"{name} FAILED: {msg}", 1)
            ui.info(f"{name} finished: {res.status} in {res.seconds:.0f}s", 1)
            failures += res.status == "failed"
            detail = Path(res.detail).name if res.detail.endswith(".png") else res.detail[:70]
            summary.append((video.name, name, res.status, f"{res.seconds:.0f}s", detail))
            append_log(run_dir / "log.jsonl", {
                "time": datetime.now().isoformat(timespec="seconds"),
                "video": str(video), "platform": name, "status": res.status,
                "detail": res.detail, "live": args.live, "seconds": round(res.seconds),
            })
            if n < len(platforms):
                with ui.Spinner("short pause before the next app"):
                    dev.pause(3, 6)
        if i < len(jobs):
            ui.countdown(args.gap, "pause before the next video (looks less like a bot)")

    ui.title(f"Summary ({time.time() - t_start:.0f}s total)")
    if not summary:
        ui.warn("nothing was run, so no log was written (check `platforms` in "
                f"{jobs_file.name} and --only)")
        return 1
    ui.table(summary, ("video", "app", "result", "time", "detail / screenshot"))
    ui.info(f"log: {run_dir / 'log.jsonl'}", 0)
    return 1 if failures else 0


def main() -> None:
    ap = argparse.ArgumentParser(prog="autopost", description=__doc__)
    ap.add_argument("--serial", help="adb serial, if more than one phone is connected")
    sub = ap.add_subparsers(dest="cmd", required=True)

    sub.add_parser("doctor", help="check the phone and which apps are installed")

    p_dump = sub.add_parser("dump", help="save the current screen + list its buttons")
    p_dump.add_argument("name", nargs="?", default="screen")

    p_post = sub.add_parser("post", help="post the videos in a jobs file")
    p_post.add_argument("jobs", help="TOML file with [[post]] entries")
    p_post.add_argument("--live", action="store_true",
                        help="really tap Post. Without it, stops on the final screen.")
    p_post.add_argument("--only", help="comma list, e.g. tiktok,instagram")
    p_post.add_argument("--post-wait", type=float, default=40,
                        help="seconds to wait after tapping Post (default 40)")
    p_post.add_argument("--timeout", type=float, default=180,
                        help="seconds one app may take before giving up (default 180)")
    p_post.add_argument("--gap", type=int, default=120,
                        help="seconds between videos (default 120)")

    args = ap.parse_args()
    handler = {"doctor": cmd_doctor, "dump": cmd_dump, "post": cmd_post}[args.cmd]
    try:
        sys.exit(handler(args))
    except dev.SetupError as e:  # a phone setting to fix: show the advice, not a traceback
        print(e)
        sys.exit(1)
