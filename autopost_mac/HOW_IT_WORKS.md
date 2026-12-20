# How autopost works (beginner guide)

This explains the whole system: what each file does, and why it is built this way.
Read it top to bottom once. After that, use it as a reference.

---

## 1. The big idea in one picture

```
   YOUR MAC                                         YOUR ANDROID PHONE
 ┌──────────────────────────┐    USB cable      ┌─────────────────────────────┐
 │ videos/clip1.mp4         │ ───────────────►  │ Gallery: clip1.mp4          │
 │ posts.toml (caption,     │   (adb = Android  │                             │
 │   hashtags, which apps)  │    Debug Bridge)  │ TikTok / Instagram / FB app │
 │                          │                   │   ▲  taps, typing           │
 │ Python script "autopost" │ ── "tap Next" ──► │   │                          │
 │   reads the screen,      │ ◄─ "screen has ── │ uiautomator2 helper app     │
 │   decides what to tap    │    these buttons" │ (sees & touches the screen) │
 └──────────────────────────┘                   └─────────────────────────────┘
```

The **Mac is the brain** and the **phone is the hands**. A Python program on the Mac
asks the phone "what buttons are on the screen now?", decides what to do, and
tells the phone "tap this" or "type that". It does what you would do with your
thumb, only automatically.

Nothing is posted through TikTok/Instagram/Facebook servers directly (that would be
the API way). We use the **normal apps**, exactly like a human.

---

## 2. Where do I put my video?

1. Copy your video into the `videos/` folder in this project:
   `automation/videos/clip1.mp4`
2. Copy `posts.example.toml` to `posts.toml` and edit it:

```toml
[[post]]
video = "videos/clip1.mp4"            # path to the video, relative to posts.toml
caption = "Sunset hike this weekend"  # the text
hashtags = ["travel", "hiking"]       # written without "#"; the tool adds it
platforms = ["tiktok", "instagram", "facebook"]
```

Want to post 3 videos? Write 3 `[[post]]` blocks. Each block is one video.

You never copy the video to the phone yourself. The script does it.

---

## 3. The journey of one video, step by step

When you run `uv run python -m autopost post posts.toml`:

| Step | What happens | Which file |
|---|---|---|
| 1 | Read `posts.toml`: video path, caption, hashtags, apps | `cli.py` |
| 2 | Connect to the phone over USB | `device.py` → `connect()` |
| 3 | Copy the video to the phone at `/sdcard/Movies/AutoPost/` | `device.py` → `push_video()` |
| 4 | Ask Android to add it to the Gallery and give it an ID (`content://media/.../123`) | `device.py` → `push_video()` |
| 5 | Join caption + hashtags into one text: `"Sunset hike\n\n#travel #hiking"` | `runner.py` → `build_caption()` |
| 6 | For each app: "share" the video into it, like tapping **Share → TikTok** in Gallery | `device.py` → `share_to()` |
| 7 | Loop: look at the screen → tap Next / close popup / type caption → repeat | `runner.py` → `post_one()` |
| 8 | When the **Post** button is visible and the caption is typed: take a screenshot. Dry run: stop. `--live`: tap Post | `runner.py` |
| 9 | Write the result (posted / dry-run / failed) to `runs/<date>/log.jsonl` | `runner.py` → `append_log()` |

---

## 4. Every file explained

```
automation/
├── pyproject.toml        ← project info + which library we need
├── posts.example.toml    ← template for your list of videos
├── videos/               ← put your videos here
├── runs/                 ← created automatically: screenshots + logs of each run
└── autopost/             ← the actual program (a Python "package")
    ├── __init__.py       ← empty marker: "this folder is a Python package"
    ├── __main__.py       ← lets you run `python -m autopost`
    ├── cli.py            ← the commands you type (doctor, dump, post)
    ├── platforms.py      ← settings per app: button names to look for
    ├── device.py         ← low-level phone actions (copy, tap, type, screenshot)
    └── runner.py         ← the "brain": the decision loop that posts
```

Think of it like a Flutter app:
- `cli.py` = `main.dart` (entry point)
- `platforms.py` = a constants/config file
- `device.py` = a service class that talks to hardware
- `runner.py` = the business logic

### `pyproject.toml`: like `pubspec.yaml`
It says: the project is called `autopost`, it needs Python 3.11+, and it depends on
one library, **uiautomator2**. `uv sync` reads it and installs that library (like
`flutter pub get`).

**uiautomator2** is a Python library. The first time it connects, it puts a small
helper app on the phone. That helper uses Google's official **UiAutomator** testing
framework, the same one used for Android UI tests, to see the screen and tap on it.

### `platforms.py`: "what does each app look like?"
For each app it stores:
- `packages`: the app's ID on Android (TikTok = `com.zhiliaoapp.musically`).
- `share_components`: which share screen to open (Instagram: Reels instead of Feed).
- `next_button`, `caption_field`, `post_button`, `choose`, `dismiss`: **selectors**.

A **selector** describes a button the way you'd describe it to a friend:
```python
{"textMatches": "(?i)^next$"}      # a thing whose text is "Next" (any case)
{"descriptionMatches": "(?i)^next$"}  # an icon whose accessibility label is "Next"
{"className": "android.widget.EditText", "textMatches": ".*caption.*"}
                                    # a text box whose hint mentions "caption"
```
`(?i)` means "ignore upper/lower case". `^` and `$` mean "the whole text, exactly".

**This is the file you will edit most.** When TikTok renames "Post" to "Publish", you
change one line here.

### `device.py`: the "hands"
Small functions, each doing one thing on the phone:

| Function | What it does, in plain words |
|---|---|
| `connect()` | Finds the phone on USB and wakes the screen |
| `pause()` | Waits a random 0.8–2 s, so taps aren't robot-fast |
| `sh()` | Runs a command on the phone (like typing in the phone's terminal) |
| `installed_packages()` | Lists the apps installed on the phone |
| `share_targets()` | Asks Android "which screens in this app accept a shared video?" |
| `find()` | Looks at the screen once: "is any of these buttons here?" |
| `type_into()` | Taps a text box, types the caption, **then reads it back to check** it really appeared |
| `hide_keyboard()` | Closes the keyboard and the hashtag suggestions that cover the Post button |
| `push_video()` | Copies the video to the phone and gets its gallery ID |
| `share_to()` | Opens the app with the video attached (see the "Intent" box below) |
| `save_debug()` | Saves a screenshot + the list of all buttons on screen |
| `summarize()` | Turns that button list into readable lines |

> **What is an Intent?** This is how Android apps talk to each other. When you tap
> *Share → TikTok* in the Gallery, the Gallery sends TikTok an Intent saying
> "here is a video, please open your post screen with it". We send the same message
> from the Mac with the command `am start -a android.intent.action.SEND ...`.
> This **skips the "pick a video from the gallery" screen**, which is the
> hardest part to automate.

### `runner.py`: the "brain"
The main function is `post_one()`. A beginner's version would be a fixed script:
*tap Next → tap Next → type → tap Post*. That breaks the first time a popup appears
or the app adds a screen.

So instead it is a **loop that looks before it acts**. Every 1–2 seconds:

```
Is the caption typed AND is a "Post" button visible?
    → dry run: screenshot and stop.  --live: tap Post, wait 40 s, screenshot.
Else, is there a "Reels / Feed" choice?          → tap it
Else, is there an empty caption box?              → type caption + hashtags
Else, is there a "Next" button?                   → tap it
Else, is there a popup ("OK", "Got it", "Not now")?  → tap it
Else                                              → the screen is loading; wait
```

The order matters. For example, we only tap Post **after** the caption is typed.

Safety nets inside the loop:
- **Timeout**: gives up after 120 s.
- **Stuck detection**: if it does the same action 4 times in a row, it stops.
- **Left the app**: if it ends up on the home screen (the app crashed), it stops.
- On any failure it saves `runs/<date>/<app>_failed.png` + `.txt`, so you can see why.

`build_caption()` joins the caption and hashtags. `append_log()` writes one line per
app per video into `log.jsonl`, so you know what was posted.

### `cli.py`: the commands you type
- `doctor`: shows the phone model, which of the 3 apps are installed, and their share screens. Run this first.
- `dump <name>`: saves what's on screen right now and prints every button. Use it to fix selectors.
- `post posts.toml`: the real work. Options:
  - `--live`: actually tap Post. **Without it, nothing is published** (dry run).
  - `--only tiktok`: just one app (good for testing).
  - `--gap 120`: seconds to wait between videos.
  - `--post-wait 40`: seconds to wait after tapping Post (so the upload starts before we leave the app).

### `__init__.py` / `__main__.py`
Python plumbing. `__main__.py` is what runs when you type `python -m autopost`; it
just calls `main()` in `cli.py`.

---

## 5. Why build it this way? (design decisions)

| Decision | Why | Alternative not chosen |
|---|---|---|
| Control the phone from the Mac (uiautomator2) | Easy to write, debug and change in Python; screenshots land on the Mac | An Android Accessibility Service app (runs on the phone alone, but much harder to build and debug) |
| uiautomator2 instead of Appium | One Python library, no server to run | Appium: more setup, same result |
| Open apps with a share Intent | Skips the gallery picker, the most fragile step | Tapping through the gallery grid |
| "Look then act" loop | Survives popups and extra screens | A fixed list of taps (breaks often) |
| Selectors in one file | App updates = edit one file | Selectors scattered in code |
| Dry run by default | You can't accidentally post a test | Posting on every run |
| Random pauses + gaps | Looks less like a bot | Max speed (more likely to get flagged) |
| No auto-liking | Mass liking is the #1 thing that gets accounts flagged | |

---

## 6. Words you'll see

- **adb**: Android Debug Bridge, the USB "cable language" between Mac and phone. Comes with Android Studio.
- **package**: an app's unique ID, e.g. `com.instagram.android`.
- **Intent**: a message between Android apps ("open this video in your post screen").
- **content URI**: Android's address for a file in the gallery, like `content://media/external/video/media/123`.
- **UI tree / hierarchy**: the list of everything on screen (buttons, text boxes) with their text, label and position. `dump` saves it.
- **selector**: a rule for finding one thing in the UI tree.
- **dry run**: do everything except the final irreversible step.

---

## 7. Running it (order to follow)

```sh
cd automation
uv sync                                         # 1. install the library (once)
uv run python -m autopost doctor                # 2. phone OK? apps installed?
cp posts.example.toml posts.toml                # 3. then edit it, put video in videos/
uv run python -m autopost post posts.toml --only tiktok   # 4. dry run on one app
#    → look at runs/<date>/tiktok_ready.png: caption correct? video correct?
uv run python -m autopost post posts.toml --live          # 5. real posting
```

## 8. When it breaks (it will, after app updates)

1. Look at `runs/<date>/<app>_failed.png`: which screen did it stop on?
2. Open that screen on the phone yourself, then run
   `uv run python -m autopost dump mytest`.
3. It prints lines like:
   `[CE] Button  text='Publish' desc='' id=com.zhiliaoapp.musically:id/xyz`
   (`C` = clickable, `E` = enabled)
4. In `platforms.py`, add that text to the right selector, e.g. change
   `"(?i)^post( now)?$"` to `"(?i)^(post|post now|publish)$"`.
5. Run the dry run again.
