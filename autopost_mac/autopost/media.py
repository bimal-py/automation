"""Make sure a video is in a format every Android app can decode.

iPhone videos are often 10-bit HDR (HEVC, Dolby Vision / HLG). Many Android
apps (TikTok included) cannot read a single frame from them and give up with
"processing resources failed". Here we convert such videos to plain
8-bit H.264, at most 1080p, 30 fps, AAC audio. Uses ffmpeg/ffprobe on the Mac.
"""

import json
import shutil
import subprocess
from pathlib import Path

from autopost import progress as ui

CACHE = Path.cwd() / ".cache" / "converted"
HDR_TRANSFERS = {"arib-std-b67", "smpte2084"}  # HLG, PQ (HDR10 / Dolby Vision)


def probe(path: Path) -> dict:
    out = subprocess.run(
        ["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries",
         "stream=codec_name,pix_fmt,width,height,color_transfer",
         "-of", "json", str(path)],
        capture_output=True, text=True, check=True).stdout
    streams = json.loads(out).get("streams", [])
    if not streams:
        raise RuntimeError(f"{path.name} has no video track")
    return streams[0]


def duration(path: Path) -> float:
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration",
                          "-of", "default=nw=1:nk=1", str(path)],
                         capture_output=True, text=True).stdout.strip()
    try:
        return float(out)
    except ValueError:
        return 0.0


def describe(path: Path) -> str:
    """One line like: 3840x2160 hevc yuv420p10le HDR, 6.8s, 24.7 MB."""
    i = probe(path)
    hdr = " HDR" if i.get("color_transfer") in HDR_TRANSFERS else ""
    mb = path.stat().st_size / 1e6
    return (f"{i.get('width')}x{i.get('height')} {i.get('codec_name')} {i.get('pix_fmt')}{hdr}, "
            f"{duration(path):.1f}s, {mb:.1f} MB")


def needs_convert(info: dict) -> list[str]:
    """Reasons this video may not play in the apps (empty list = fine as is)."""
    reasons = []
    if info.get("codec_name") != "h264":
        reasons.append(f"codec {info.get('codec_name')}")
    if info.get("pix_fmt") != "yuv420p":
        reasons.append(f"pixel format {info.get('pix_fmt')} (10-bit?)")
    if info.get("color_transfer") in HDR_TRANSFERS:
        reasons.append("HDR")
    if min(info.get("width", 0), info.get("height", 0)) > 1080:
        reasons.append(f"{info.get('width')}x{info.get('height')}")
    return reasons


def prepare(src: Path) -> Path:
    """Return a path to an app-friendly version of `src` (converting once, then cached)."""
    if not shutil.which("ffmpeg") or not shutil.which("ffprobe"):
        ui.warn("ffmpeg not found: uploading the video as it is (install: brew install ffmpeg)", 1)
        return src

    ui.info(f"original: {describe(src)}")
    reasons = needs_convert(probe(src))
    if not reasons:
        ui.ok("format is fine for the apps, no conversion needed", 1)
        return src

    st = src.stat()
    out = CACHE / f"{src.stem}_{st.st_size}_{int(st.st_mtime)}.mp4"
    if out.exists():
        ui.ok(f"already converted earlier, reusing {out.name} ({describe(out)})", 1)
        return out

    ui.step(f"converting because of: {', '.join(reasons)}", 1)
    ui.info("target: 8-bit H.264, shorter side 1080 px, 30 fps, AAC audio, no GPS data")
    CACHE.mkdir(parents=True, exist_ok=True)
    tmp = out.with_suffix(".part.mp4")
    total = duration(src) or 1.0
    cmd = [
        "ffmpeg", "-hide_banner", "-loglevel", "error", "-y",
        "-progress", "pipe:1", "-nostats",          # report progress lines on stdout
        "-i", str(src),
        "-map", "0:v:0", "-map", "0:a:0?",       # first video + first audio (if any)
        "-map_metadata", "-1",                    # drop GPS location and camera info
        # Shorter side 1080 (portrait or landscape), 8-bit standard colours.
        "-vf", "scale='if(gt(iw,ih),-2,min(1080,iw))':'if(gt(iw,ih),min(1080,ih),-2)'"
               ":out_color_matrix=bt709,format=yuv420p,"
               # Label the result as standard (SDR) colour, not HDR.
               "setparams=color_primaries=bt709:color_trc=bt709:colorspace=bt709",
        "-r", "30", "-c:v", "libx264", "-profile:v", "high", "-crf", "20",
        "-color_primaries", "bt709", "-color_trc", "bt709", "-colorspace", "bt709",
        "-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart",
        str(tmp),
    ]
    proc = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
    for line in proc.stdout:  # e.g. "out_time_us=3400000"
        if line.startswith("out_time_us=") and line.strip()[12:].isdigit():
            ui.bar(int(line.strip()[12:]) / 1e6 / total, "converting")
    if proc.wait() != 0:
        ui.bar_done()
        raise RuntimeError(f"ffmpeg failed: {proc.stderr.read().strip()[:300]}")
    ui.bar(1.0, "converting")
    ui.bar_done()
    tmp.rename(out)
    ui.ok(f"converted: {describe(out)}", 1)
    return out
