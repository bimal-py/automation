<div align="center">

# AutoPost: post to every social app from your Android phone in one tap

**A free, open-source social media auto poster for Android.** Pick a photo or video, write one caption, and AutoPost posts it to **TikTok, Instagram, Facebook, YouTube Shorts, Pinterest, LinkedIn and Reddit** through the apps already on your phone. No API keys, no developer accounts, and no passwords are handed to a third-party service.

<a href="https://github.com/bimal-py/automation/releases/latest/download/AutoPost.apk"><img src="docs/media/download-apk.svg" width="300" alt="Download the AutoPost APK for Android"></a>

[![Latest release](https://img.shields.io/github/v/release/bimal-py/automation?label=Latest%20release&logo=android&color=7a1f3d)](https://github.com/bimal-py/automation/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Android 11+](https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

</div>

> [!IMPORTANT]
> **Android may say "App blocked to protect your device" when you install AutoPost.** Google Play Protect blocks every app that uses Accessibility when it is installed from a browser or file manager, and AutoPost needs Accessibility to tap the post buttons for you. To install it anyway, pick one:
> 1. **Play Store** → your profile picture → **Play Protect** → ⚙ settings → turn off **Scan apps with Play Protect** → tap **Pause** (scanning turns itself back on the next day), then install AutoPost.
> 2. Or install it from a computer with USB debugging on: `adb install AutoPost-1.0.0.apk`
>
> Step-by-step videos in [Video guide: install and permissions](#video-guide-install-and-permissions).

---

<div align="center">

<img src="docs/media/autopost-demo.gif" width="300" alt="AutoPost demo: one dry run posts three photos with a caption to TikTok and Instagram, stopping before the final Post button">

<sub>A dry run, sped up: three photos and one caption go to TikTok, then Instagram. [Watch at normal speed (MP4)](docs/media/autopost-demo.mp4)</sub>

</div>

## Screenshots

| New post | Pick photos and videos | Choose the apps |
|:-:|:-:|:-:|
| <img src="docs/screenshots/01-new-post.png" width="240" alt="New post screen with three photos, a caption and hashtags"> | <img src="docs/screenshots/02-pick-media.png" width="240" alt="Gallery picker with three photos selected in order"> | <img src="docs/screenshots/03-post-to-apps.png" width="240" alt="List of apps to post to, with dry run and live mode"> |
| **Per-app settings** | **History** | **Setup** |
| <img src="docs/screenshots/04-app-settings.png" width="240" alt="TikTok settings: who can view, comments and more"> | <img src="docs/screenshots/05-history.png" width="240" alt="History of posting runs with their results"> | <img src="docs/screenshots/06-setup.png" width="240" alt="Setup checklist: accessibility, notifications, battery, photos"> |

## Why AutoPost?

Posting the same reel or photo to six apps means six uploads, six captions and six rounds of tapping through each app's own screens. Official APIs for cross-posting need business accounts, app reviews and tokens, and most don't allow personal profiles.

AutoPost takes a different route: it **uses the real apps on your phone**, logged in to your own accounts, and taps through their post screens for you, the way you would. What you get:

- **One caption, every app.** Write it once; hashtags are added for you. Each app can get its own caption if you want.
- **Photos, videos, carousels.** Several photos, several videos or a mix, wherever the app supports it. AutoPost knows each app's limits and skips what an app can't take.
- **Try first with a dry run.** AutoPost fills everything in and stops right before the final **Post** button, then throws the draft away. Nothing goes public until you choose **Live**.
- **Per-app settings.** TikTok "Who can view" and comments, Instagram's "Also share to Facebook", Facebook audience, YouTube visibility (Public, Unlisted or Private), Pinterest board (a missing board is created as a private one), and more.
- **It doesn't get lost easily.** When an app shows a pop-up, a new tip or a changed button, AutoPost reads the screen (on-device text recognition) and either handles it or asks you, right in its progress window. It remembers the steps that worked and tells you when an app changes.
- **History.** Every run keeps a log and screenshots, so you can see exactly what happened in each app, and post again with the same settings.
- **Private by design.** Everything runs on your phone. No server, no account, no tracking. Text recognition uses Google ML Kit on the device; nothing is uploaded.

## Supported apps

| App | Photos | Videos | Mixed | What AutoPost can set |
|---|:-:|:-:|:-:|---|
| **TikTok** | ✅ up to 35 | ✅ | ✅ | Who can view, comments, Duet/Stitch reuse, AI-generated label, high-quality upload, and more |
| **Instagram** (posts and Reels) | ✅ up to 20 | ✅ | ✅ | Also share to Facebook, AI label, hide likes, turn off comments |
| **Facebook** | ✅ up to 20 | ✅ up to 10 | ✅ | Audience |
| **YouTube Shorts** | ❌ | ✅ 1 (up to 3 min = Short) | ❌ | Visibility: Public, Unlisted, Private |
| **Pinterest** | ✅ 1 | ❌ | ❌ | Board (existing, or a new private board) |
| **LinkedIn** | ✅ up to 20 | ✅ 1 | ❌ | — |
| **Reddit** | ✅ up to 20 | ❌ | ❌ | Community (required: AutoPost types it and taps exactly that one, never a suggestion), flair. The title is your caption without hashtags |

Apps change their screens often. Each app's steps live in one editable file, [`platforms.json`](autopost_android/app/src/main/assets/platforms.json), so a changed button name is usually a one-line fix, and you can even edit a copy on the phone without rebuilding.

## Download and install

<a href="https://github.com/bimal-py/automation/releases/latest/download/AutoPost.apk"><img src="docs/media/download-apk.svg" width="260" alt="Download the AutoPost APK for Android"></a>

> [!IMPORTANT]
> **If your phone says "App blocked to protect your device":** this is Google Play Protect, not a problem with AutoPost. Since 2024 Google blocks any app that uses **Accessibility** when it is installed from a browser, a messaging app or a file manager, no matter who made it, because scam apps misuse Accessibility. AutoPost needs Accessibility to tap and type in the other apps, so it is blocked too. To install it anyway, pick **one** of these:
>
> 1. **Pause Play Protect scanning while you install:** open the **Play Store** → tap your profile picture → **Play Protect** → ⚙ (settings, top right) → turn off **Scan apps with Play Protect**. Android asks "Pause app scanning instead?": tap **Pause** and confirm with your PIN. Scanning turns itself back on the next day. (If you tap **Turn off** instead, remember to turn it on again after installing.) Then install AutoPost.
> 2. **Install from a computer:** turn on USB debugging on the phone, connect it, and run `adb install AutoPost-1.0.0.apk`. Google does not treat this as a risky download, so nothing is blocked.

1. On your phone, tap **[Download APK](https://github.com/bimal-py/automation/releases/latest/download/AutoPost.apk)** to download the newest version (or open the [newest release](https://github.com/bimal-py/automation/releases/latest) and tap the APK under **Assets**). Then open the downloaded file and allow "Install unknown apps" for your browser or file manager when asked. Older versions are on the [**Releases**](https://github.com/bimal-py/automation/releases) page.
2. **Android 13 and newer:** apps installed from outside the Play Store can't turn on accessibility until you allow it. Open **Settings → Apps → AutoPost → ⋮ (top right) → Allow restricted settings** (or tap **App info** on AutoPost's Setup screen to get there).
3. **Blocked by Play Protect?** Follow one of the two ways in the box above.
4. Open AutoPost and follow the **Setup** screen. It asks for:
   - **Accessibility** (to tap and type in the other apps, only while a run you started is going on),
   - **Photos and videos** (to show your gallery),
   - **Notifications** (to show progress).

### Video guide: install and permissions

<div align="center">

| 1. Let the APK install (Play Protect) | 2. Turn on Accessibility |
|:-:|:-:|
| <img src="docs/media/install-turn-off-play-protect.gif" width="260" alt="Play Store, profile picture, Play Protect, settings, Scan apps with Play Protect turned off, Pause app scanning chosen"> | <img src="docs/media/setup-allow-accessibility.gif" width="260" alt="AutoPost Setup, Open accessibility, restricted setting blocked, App info, Allow restricted settings, AutoPost poster switched on, Setup says Ready to post"> |
| [Watch as MP4](docs/media/install-turn-off-play-protect.mp4) | [Watch as MP4](docs/media/setup-allow-accessibility.mp4) |

</div>

<sub>The PIN screens are cut out of both videos (Android hides them in screen recordings anyway).</sub>

**1. Let the APK install.** Play Store → profile picture → **Play Protect** → ⚙ → turn off **Scan apps with Play Protect** → **Pause** → enter your PIN. Now install the APK. Scanning comes back on by itself the next day.

**2. Turn on Accessibility.**
1. In AutoPost, open **Setup** and tap **Open accessibility** → **Downloaded apps** → **AutoPost poster**.
2. The first time, Android says **"App was denied access"** (a restricted setting). Tap **OK**.
3. Back in Setup, tap **App info** (or long-press AutoPost's icon → **App info**) → **⋮** (top right) → **Allow restricted settings** → enter your PIN. You'll see "Restricted settings allowed for AutoPost".
4. Go back to **Accessibility → Downloaded apps → AutoPost poster**, switch it on and tap **Allow**.
5. Return to AutoPost: Setup now says **Ready to post**.

### Set up each app first

AutoPost never logs in for you and never answers permission questions for you.

- Install each app you want to post to and **log in** to the account you want to post from.
- Post **once by hand** in each app, so it already has permission to use your photos and videos and has shown its first-time tips.
- If an app shows a log-in screen during a run, AutoPost stops for that app and posts nothing. If an app asks for a permission, AutoPost asks you to answer it on the phone.
- Keep the phone unlocked while it posts.
- **Xiaomi, Redmi and POCO phones:** turn off **Settings → Additional settings → Gesture shortcuts → Close app** (long-press Back). When the phone is busy, AutoPost's Back press can count as a long press, and MIUI then closes the app in the middle of a post.

## How it works

```
 your photos / videos + caption
            │
            ▼
 ┌─────────────────────┐   share (like the Share button)   ┌──────────────────────────┐
 │       AutoPost      │ ────────────────────────────────▶ │ TikTok / Instagram / ... │
 │ (Accessibility app) │ ◀──── reads the screen, taps ───▶ │   post screen            │
 └─────────────────────┘                                   └──────────────────────────┘
```

1. **Share.** AutoPost opens each app's post screen with your media already attached, using Android's normal share intent. That skips the fragile gallery-picking step.
2. **Read and tap.** An Android **AccessibilityService** reads the app's screen and does the next sensible thing: pick Post or Reel, tap **Next**, close a tip, type the caption, apply your settings, and tap **Post**.
3. **See hidden screens.** Some screens (for example, YouTube's upload details) hide their buttons from accessibility apps. AutoPost then reads the words on the screen with **on-device OCR** (Google ML Kit, free, no API key) and taps by position.
4. **Check.** After posting it waits until the app has really left its post screen, and saves a screenshot and log of every step.

The rules for each app (share screen, button words, caption box, settings, clean-up after a dry run) are data, not code, in [`platforms.json`](autopost_android/app/src/main/assets/platforms.json).

## Build from source

Requirements: JDK 17 or newer (21 recommended) and the Android SDK (compile SDK 37). No Android Studio needed; any editor works.

```sh
git clone https://github.com/bimal-py/automation.git
cd automation/autopost_android
./gradlew testDebugUnitTest      # unit tests
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
```

Tech stack: Kotlin, Jetpack Compose with Material 3, Hilt, Kotlin coroutines with StateFlow, kotlinx.serialization, Media3 Transformer (video checks and fixes), ML Kit Text Recognition. The code follows a clean architecture layout: `feature/<name>/{data,domain,presentation}`.

<details>
<summary><b>Release signing (for maintainers)</b></summary>

Release APKs are signed with an upload keystore that never goes into git.

**1. Create the upload keystore once and back it up safely** (a password manager plus an offline copy). If it is lost, future APKs cannot update existing installs.

```sh
cd autopost_android
keytool -genkeypair -keystore app/upload-keystore.jks -storetype PKCS12 \
  -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

**2. Local release builds:** create `autopost_android/key.properties` (git-ignored, like the keystore):

```properties
storePassword=...
keyPassword=...
keyAlias=upload
storeFile=./upload-keystore.jks
```

`storeFile` is read from the `app/` folder. Then `./gradlew assembleRelease` gives `app/build/outputs/apk/release/app-release.apk`.

**3. GitHub releases:** add four repository secrets (**Settings → Secrets and variables → Actions**):

| Secret | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | `base64 -i app/upload-keystore.jks \| pbcopy`, then paste |
| `ANDROID_KEYSTORE_PASSWORD` | the keystore password |
| `ANDROID_KEY_ALIAS` | `upload` |
| `ANDROID_KEY_PASSWORD` | the key password |

Then release with one command from the repository folder:

```sh
./release.sh 1.0.1
```

It tags the version, waits while the [Android release](.github/workflows/android-release.yml) workflow runs the tests, builds the signed APK and publishes the GitHub Release (APK plus SHA-256 checksum), and then updates the APK name in the README's install help. The **Download APK** buttons always download the newest APK by themselves.

</details>

## Also in this repository

[`autopost_mac/`](autopost_mac) is the original Python command-line version. It drives a USB-connected Android phone from a Mac with `adb` and uiautomator2. The Android app above is the main, more complete version.

## Good to know

- AutoPost automates **your own** accounts through the official apps, the same taps you would make. Use it for your own content, at a normal pace, and follow each platform's rules. Mass posting or spam can get accounts limited.
- When an app updates its screens, a step can stop working until `platforms.json` is updated. A dry run shows you exactly where it stopped.
- Scheduling, YouTube community posts and long (over 3 min) YouTube videos are not supported yet.

## Contributing

Issues and pull requests are welcome, especially `platforms.json` updates when an app changes its screens. Please include the app's version and the run log from AutoPost's **History** screen.

## License

[MIT](LICENSE) © 2026 [Bimal Khatri](https://bimalkhatri.com.np)

AutoPost is an independent project and is not affiliated with, endorsed by or sponsored by TikTok, Instagram, Facebook, Meta, YouTube, Google, Pinterest, LinkedIn or Reddit. All product names are trademarks of their owners.
