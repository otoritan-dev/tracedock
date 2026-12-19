# TraceDock

**English** · [日本語](README.ja.md) · [简体中文](README.zh-CN.md) · [한국어](README.ko.md) · [Español](README.es.md)

A floating app-switcher bar for Android. Slide your finger along the bar and release to launch the app under your finger.
It was made for delivery riders who jump between several apps all day, but it works for any job that needs quick switching.

## Three gestures

The bar only does what you can explain with three gestures:

- **Slide and release** — the app under your finger lights up and launches when you let go. Release outside the bar to cancel. A large preview of the selected app appears above the bar.
- **Long-press to grab** — a short buzz means the bar is grabbed. Drag it anywhere; it stays where you let go.
- **Drop on “Edit”** — while holding the bar, an **Edit** circle appears next to it. Drop your finger there to enter edit mode. A normal release only moves the bar.

Everything else lives in Quick Settings tiles or the Settings screen.

## What it does

- **Carousel when apps do not fit.** If the buttons would get too small, the whole strip slides sideways. The app in the middle is selected; release to launch it.
- **Scrolling feel** (Settings → Touch feel → Scrolling feel), for when the bar scrolls: how it glides to the center when you let go — **Classic**, **Calm**, **Smooth** or **Lively** (default Lively; Classic is the motion of 2.2.12 and earlier); a **swipe multiplier** (×1.0, ×1.4, ×1.8, ×2.2; default ×1.0) on top of the sensitivity; **Bring tapped apps to the center** (default on: a tap first brings the app to the center; off opens it right away); and **Wrap around at the ends** (default off).
- **Length and curve.** The bar grows with the number of apps up to half the screen width. In edit mode, pull the knobs at either end: sideways changes the length, up or down bends the bar into an arc. Lower the left end for a right-thumb arc, the right end for a left-thumb arc — handy in a screen corner.
- **Editing.** Icons wiggle; tap **+** to add apps from a large icon grid (it moves straight on to the next empty slot, so you can add several in a row), drag to reorder, drop an icon into the trash to remove it, and tap **Done** on the tray.
- **Layout presets.** Save up to three bar layouts (position, direction, length and bend) and switch with one tap on the app's home screen; long-press a slot to overwrite or empty it
- **Device switches.** Flashlight (toggles directly), **Home** (goes to the home screen), and Wi-Fi, Internet and Volume panels can be put on the bar — no extra permission. **Screen brightness** steps through Auto → 30% → 60% → 100% → Auto each time you swipe to it and let go; it needs the “Modify system settings” permission, which TraceDock asks for (with an explanation) only the first time you use it.
- **Quick Settings tiles.** Start/stop the bar, and switch rain/glove mode, from the notification shade.
- **Settings in three groups:** Bar look, Touch feel, and Safety & app (driving lock, language, updates, troubleshooting, about).
- **Reset settings to default** (Settings → Safety & app → Troubleshooting). Your apps, their order, layout presets and language are kept
- **Rain / glove mode.** Wider targets, keeps the selection if your finger drifts, ignores very short touches.
- **Lock while driving (optional).** Using Android's Activity Recognition, the bar dims and lets touches pass through while you are detected moving by car or bike. Detection can lag by tens of seconds to minutes and may not trigger — treat it as an aid.
- **Share settings by QR.** Show a QR of your apps, order, position and shape; a coworker reads it with the camera app or from a screenshot. TraceDock itself has no camera permission.
- **Up to 10 apps.**
- **Step-by-step setup** with a language choice first, then one screen per setting. Manufacturer-specific paths (e.g. ColorOS: Settings → Battery → App battery usage → TraceDock → Battery usage management → Allow background activity).
- **Languages:** English, Japanese, Simplified Chinese, Korean, Spanish. You can choose a language different from the phone's.

## Privacy

- TraceDock **does not collect any data.** Its only network connection is the **update check**: it reads the public release list of this repository on GitHub (`api.github.com`) and, when you tap Install, downloads the APK from GitHub. Nothing about you is sent — no device name, no usage, no app list, no account or token. GitHub can see your IP address, as with any website.
- The update check runs when you open the app, at most once every 12 hours. Turn it off in Settings → Safety & app → Updates, and TraceDock no longer checks automatically (it connects only when you tap “Check now”, or “Install” on a new version it already found). If you are offline, nothing happens and the app works as usual.
- The app only allows HTTPS and only GitHub addresses; every release build is checked automatically for this.
- It only launches apps. It does not read the screen or the content of other apps.
- It reads the list of installed apps only to show the app picker.
- **Report a problem** (Settings → Safety & app → Troubleshooting) only prepares a text. It contains what you write, and — each removable — the device model, the Android version and the TraceDock version, plus a swipe record if you attach one. Nothing is sent by the app; the text leaves your phone only when you copy or share it, or open an issue on GitHub. Problem reports are received in this repository's [Issues](../../issues).
- The settings QR contains your list of apps (no names or contacts). Choose who you show it to.
- The driving lock uses the “Physical activity” permission only when you turn it on. Detection runs in Google Play services (Google's software on your phone, under Google's terms); TraceDock only receives “started / stopped moving by car or bike” and keeps nothing.

## Permissions and why

| Permission | Why |
|---|---|
| Display over other apps (`SYSTEM_ALERT_WINDOW`) | To show the bar on top of other apps |
| Foreground service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`) | To keep the bar on screen |
| Notifications (`POST_NOTIFICATIONS`) | For the ongoing notification (Stop, Unlock for now) |
| Vibration (`VIBRATE`) | Haptic feedback when the selection changes and when you grab the bar |
| Start at boot (`RECEIVE_BOOT_COMPLETED`) | To bring the bar back after a restart or an update, if it was running |
| Battery optimization request (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) | To ask you to exclude the app from battery optimization so the bar is not closed |
| App list (`QUERY_ALL_PACKAGES`, `com.android.permission.GET_INSTALLED_APPS`) | To list the apps you can put on the bar. The second one exists only on some devices |
| Physical activity — only when you turn on the driving lock (`ACTIVITY_RECOGNITION`; on Android 8–9 `com.google.android.gms.permission.ACTIVITY_RECOGNITION`) | Only for the optional driving lock, requested when you turn it on |
| Internet (`INTERNET`) | Only for the update check (reading GitHub releases and downloading the new APK) |
| Install apps (`REQUEST_INSTALL_PACKAGES`) | To hand the downloaded update to Android's installer. Android asks you to allow it the first time |
| Modify system settings (`WRITE_SETTINGS`) — only if you use the brightness switch | Only to change screen brightness (and switch auto-brightness on/off) from the brightness switch. Android asks you to allow it in system settings the first time you use the switch |

## Install

> **Step-by-step help:** give [docs/ai-setup.md](docs/ai-setup.md) to an AI assistant and it will walk you through installing on your phone (model and Android version first, each permission with its reason). It also has [screenshots of the permission screens](docs/ai-setup.md#screenshots). Beyond installing, it covers everyday use — every setting and what it changes, and troubleshooting — so the AI can answer your questions later too.

> **File for your AI (one file, no GitHub account needed):** [English](docs/download/tracedock-ai-guide.md?raw=true) · [日本語](docs/download/tracedock-ai-guide.ja.md?raw=true) — save it and give it to an AI assistant, or send it by DM as it is.

- Requires Android 8.0 or later.
- Download the APK from this repository's **Releases** page and open it on your phone. Android will ask you to allow installs from that browser or file app.
- Each release lists the SHA-256 of the APK so you can check the file.
- **The official source is this repository's Releases page** (https://github.com/otoritan-dev/tracedock/releases). If someone sent you the APK (for example by direct message), install it only after checking that its SHA-256 matches the release notes here.
  - Windows (PowerShell): `Get-FileHash .\tracedock-v2.2.32.apk -Algorithm SHA256`
  - macOS / Linux: `shasum -a 256 tracedock-v2.2.32.apk`
  - On a phone only: open the Releases page in the phone's browser and download from there.
- Release APKs are built and signed by GitHub Actions from a tag. Signing certificate SHA-256:
  `3D:08:B6:31:5F:66:C8:6D:23:D6:0A:CB:57:D1:C5:58:E9:1E:6B:A8:E9:C6:11:1A:D2:04:5C:46:68:CC:0C:06`
- If an update says “App not installed” or “conflicts with an existing package”, the APK may not be official (it was signed with a different key). **Do not uninstall and retry** — check where it came from first.
- No warranty. Operate your phone only where it is safe. TraceDock is not affiliated with any delivery company.

## Updates

- When a newer version is published here, TraceDock shows a notice at the top of its home screen. Tap **Install** to download it from GitHub and install it over the current version. Your apps and settings stay.
- You can also check by hand: Settings → Safety & app → Updates → Check now.
- Before handing the file to Android, TraceDock checks that the package name, version and signing key match the installed app. Android itself refuses an update signed with a different key.
- You can always update by hand instead: download the new APK from Releases and install it over the old one (do not uninstall first — that removes your apps and settings).

## Setup

> Screenshots of the screens below, and what to do when the bar stops: [docs/ai-setup.md](docs/ai-setup.md#screenshots).

When you first open the app, a setup wizard guides you through:

0. **Language** — applied immediately.
1. **Display over other apps** — pick TraceDock and turn the switch on. If it is greyed out: *App info → ︙ (top right) → 2nd item “Allow restricted settings”*, then come back.
2. **Battery optimization** — choose “Allow”.
3. **Keep running in the background** — only on phones that need it (ColorOS, MIUI, Huawei, vivo, Samsung). The wizard shows the path for your manufacturer. The app cannot read this setting, so you confirm it yourself.
4. **“Manage app if unused” OFF** (Android 11 and later) — otherwise the phone may remove permissions after a while.
5. **Notifications** (Android 13 and later).
6. **The three gestures**, including how to enter edit mode.

Unfinished steps can be resumed any time from **Continue setup** on the home screen.

## Known limitations

- Whether auto-launch / background activity is allowed cannot be detected by the app.
- Manufacturer paths other than ColorOS have not been checked on real devices.
- When the bar is curved, the empty area inside its bounding box does not pass touches to the app below.
- Apps installed as clones (dual apps) are not listed.

## Build

```sh
./gradlew assembleDebug
```

JDK 17 and the Android SDK (compileSdk 35) are required.
Libraries: [ZXing core](https://github.com/zxing/zxing) 3.5.3 (Apache License 2.0, from Maven Central) and Google Play services Location 21.3.0 (Android Software Development Kit License). See [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

## License

[MIT](LICENSE) © otoritan
