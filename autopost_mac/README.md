# autopost

Posts a video with a caption and hashtags to TikTok, Instagram and Facebook by
driving the real apps on an Android phone over USB, from this Mac.

New to this? Read [HOW_IT_WORKS.md](HOW_IT_WORKS.md) first. It explains every file for beginners.

## How it works
1. The video is copied to the phone (`/sdcard/Movies/AutoPost/`) and added to the gallery.
2. Each app's post screen is opened with the video already attached, using
   Android's share intent. This skips the gallery-picking step, which breaks easily.
3. A loop reads the current screen and does the next sensible thing: pick
   Reels/Feed, tap **Next**, close popups, type the caption into the caption box,
   and finally tap **Post** / **Share**.
4. Screenshots of each final screen go to `runs/<date-time>/`.

Without `--live` it is a **dry run**: it fills everything in, stops before the final
button and saves a screenshot.

## Phone setup (once)
- Settings → About phone → tap *Build number* 7 times → Developer options → turn on
  **USB debugging** (on Xiaomi phones also turn on *USB debugging (Security settings)*).
- Plug the phone in, accept the "Allow USB debugging" prompt, and check that
  `adb devices` lists it.
- TikTok, Instagram and Facebook must be installed and **logged in**.
- Remove the screen lock, or keep the phone unlocked while it runs.

## Use
```sh
uv sync                                     # installs uiautomator2 into .venv
uv run python -m autopost doctor            # phone + installed apps + share targets
cp posts.example.toml posts.toml            # then edit it
uv run python -m autopost post posts.toml --only tiktok   # dry run, one app
uv run python -m autopost post posts.toml --live          # really post
```
The first time it connects, uiautomator2 installs its small helper app on the phone.

## When an app update breaks a step
On the screen where it stopped, run:
```sh
uv run python -m autopost dump tiktok_caption
```
It lists every button's text, description and id. Put the right one into
[autopost/platforms.py](autopost/platforms.py). Failed runs also save `*_failed.png`
and `*_failed.txt` to `runs/`.

## Risks
All three apps forbid automated use in their terms. To reduce risk, the tool waits a
random 1–2 s between taps and leaves a gap between videos (`--gap`, default 120 s).
Don't post many videos quickly from a new account.
