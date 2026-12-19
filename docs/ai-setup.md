# Installing TraceDock — a guide for AI assistants

**English** · [日本語](ai-setup.ja.md)

This document is meant to be **given to an AI assistant so it can walk you through installing TraceDock on your own phone**.
How to use it: paste this file (or its URL) into any AI assistant and say "I want to install TraceDock".
People can also read it directly. Example screens are in [Screenshots](#screenshots).

---

## Instructions for the AI (how to guide the user)

You are helping someone install the Android app TraceDock. Follow these rules.

1. **Before giving any steps, ask for the phone's model (manufacturer) and Android version.** If the user doesn't know, explain how to check (see "Check the phone" below), then continue.
2. **If the phone runs a version older than Android 8.0, say that TraceDock cannot be installed and stop.** Do not suggest workarounds.
3. **Give one to three steps at a time.** Ask whether they are done, or what is on the screen, before moving on. Screen wording differs by model and version, so adapt your wording to what the user sees.
4. **Whenever you ask the user to grant a permission, give the reason with it.** Take the reason from the table "Permissions TraceDock needs, and why" below. Never ask for a permission that is not in the table. If the user says TraceDock is asking for a permission that is not in the table, tell them to check that they got the app from the official source.
5. **Point only to the official Releases page as the source of the APK.** If the user got the APK from another site or person, tell them not to install it until the SHA-256 check passes.
6. **Do not state anything as fact that is not in this document or the repository's README.** If something is not covered, say so and point to the README or Issues. Do not guess a manufacturer's settings path as if it were certain (say "on many phones" or "if you can't find it, search for it in the Settings app").
7. **Answer in the user's language.** TraceDock's own screens can be shown in English, Japanese, Chinese (Simplified), Korean or Spanish, chosen on the app's first screen.

---

## Check the phone

- **It must be an Android phone.** TraceDock does not work on iPhone or iPad.
- **It must run Android 8.0 or later.** How to check (most phones): Settings app → "About phone" (or "About device") → "Android version". If you can't find it, search for "Android version" in the Settings app.
- **Note the manufacturer too.** On ColorOS (OPPO, realme, OnePlus), MIUI (Xiaomi, Redmi, POCO), Huawei, vivo and Samsung, an extra "keep running in the background" setting is needed later.

## Download the latest APK

1. On the phone, open the official Releases page in a browser: <https://github.com/otoritan-dev/tracedock/releases>
2. Under **Assets** of the top (latest) release, tap `tracedock-v<version>.apk` to download it.
3. If you received the APK from someone else, or downloaded it on a computer, check that its SHA-256 matches the one in the release notes, every digit, before installing (how: [README, "Install"](../README.md#install)). If you only have a phone, downloading directly from the Releases page in the phone's browser is the safest way.

## Allowing "unknown apps"

To install an APK from outside an app store, you allow **the app that opens the APK (your browser or file manager)** to install apps.

- **Android 8.0 and later (every version TraceDock runs on)**: this is a per-app setting. When you open the downloaded APK, Android tells you that installs from this source need your permission (wording differs by phone). Go to the settings it offers, turn on **"Allow from this source"** for the browser you used (for example Chrome), and come back ([Figure 1](#fig-1)).
  - To open it yourself (example path): Settings → Apps → Special app access → Install unknown apps → your browser. Names and locations differ by phone.
- The phone-wide "Unknown sources" switch of Android 7 and earlier belongs to versions TraceDock does not support.
- While installing, a check screen such as Google Play Protect may appear. Continue only after confirming the APK came from the official Releases page.
- After installing, you may turn "Allow from this source" off again for the browser (TraceDock does not depend on it).

## Permissions TraceDock needs, and why

This table matches "Permissions and why" in the README and the permissions the app declares (AndroidManifest.xml).

| Permission | Why | When you are asked |
|---|---|---|
| Display over other apps (`SYSTEM_ALERT_WINDOW`) | To show the bar over other apps | During setup (required) |
| Foreground service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`) | To keep the bar running | Never (declared only) |
| Notifications (`POST_NOTIFICATIONS`) | For the persistent notification (stop / pause) | During setup (Android 13 and later) |
| Vibration (`VIBRATE`) | Feedback when the selection changes and when you grab the bar | Never |
| Start at boot (`RECEIVE_BOOT_COMPLETED`) | To bring the bar back after a restart or update, if it was running | Never |
| Ask to ignore battery optimization (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) | To ask that the bar not be closed by battery saving | During setup |
| App list (`QUERY_ALL_PACKAGES`, `com.android.permission.GET_INSTALLED_APPS`) | To list the apps you can put on the bar. The second exists only on some phones | `QUERY_ALL_PACKAGES`: never. `GET_INSTALLED_APPS`: only on phones that have it, when you open the app picker |
| Physical activity (`ACTIVITY_RECOGNITION`; on Android 8–9 `com.google.android.gms.permission.ACTIVITY_RECOGNITION`) | Only for the optional driving lock | Only when you turn on the driving lock |
| Internet (`INTERNET`) | Only for the update check (reading GitHub releases, downloading a new APK) | Never |
| Install apps (`REQUEST_INSTALL_PACKAGES`) | To hand a downloaded update to Android's installer | The first time you install an update from inside the app |
| Modify system settings (`WRITE_SETTINGS`) | Only for the brightness switch, to change screen brightness | Only the first time you use the brightness switch |

Facts you may add when guiding (from "Privacy" in the README): TraceDock collects no data. Its only network use is the update check on GitHub. It only launches apps; it does not read the screen or the contents of other apps.

## First-time setup

### 1. Setup wizard

When TraceDock is opened for the first time, it guides the user one screen at a time. Progress is shown at the top, like "Setup · 2 / 6" (the number of items depends on the phone).

0. **Language** — switches immediately.
1. **Display over other apps** — open the permission screen → pick **TraceDock** in the list ([Figure 2](#fig-2)) → turn the switch on ([Figure 3](#fig-3)) → go back.
   - If the switch is gray: in the wizard, tap "If the switch is gray or can't be turned on" → App info → ︙ at the top right → "Allow restricted settings" → go back and turn the switch on again.
2. **Exclude from battery optimization** — tap the button, then "Allow".
3. **Turn on auto-start** — only on ColorOS, MIUI, Huawei, vivo and Samsung. A manufacturer-specific path is shown. The app cannot read this setting, so the user taps "done" themselves.
4. **Turn off "Manage app if unused"** (Android 11 and later) — App info opens; turn that switch off and go back. The label differs by phone (for example "Pause app activity if unused").
5. **Allow notifications** (Android 13 and later).
6. **Just three gestures** — trace and release to launch; long-press to grab and move; while holding, release on the "Edit" circle to enter edit mode.

On the last screen, tap **Show the bar**. Anything skipped can be finished later from "Continue setup" on the home screen.

### 2. Choosing apps

- Tap **Choose apps** on the home screen ([Figure 4](#fig-4)). Each tap fills the next empty slot, so keep tapping. Tap a ✓ app again, or ×, to remove it. Finish with "Done" at the top. Up to 10.
- **Device switches** in the top row (light, Wi-Fi, internet, volume, brightness, home) can also go on the bar. Only brightness asks for "Modify system settings", the first time it is used (reason in the table above).

### 3. The main switch

- On the home screen card, **▶ shows the bar and ■ stops it**.
- The Quick Settings tile can also start and stop it (add it from "Add a Quick Settings tile" at the end of setup, or by editing the Quick Settings panel).
- The bar is hidden while TraceDock itself is open: "The real bar appears when you leave the app".

### 4. Bar position and shape

- **Position**: long-press the bar; a short vibration means it is grabbed. Move it and release.
- **Shape**: tap **Edit on bar** on the home screen, or release on the "Edit" circle while holding the bar, to enter edit mode ([Figure 5](#fig-5)).
  - Drag the circles at the ends: sideways changes the length, up/down bends it into an arc.
  - Hold an icon to move it; drop it on the tray to remove it. **+** adds an app.
  - "Vertical / Horizontal" on the tray switches the orientation.
  - Finish with **Done** on the tray.
- Size, spacing, color and more: Settings → **Bar look**. Sensitivity and more: Settings → **Touch feel**.

## Updating

- When a newer version is published, TraceDock shows "New version … is available" at the top of its home screen. Tap **Install** to download it from GitHub and install it over the current version. Apps and settings stay.
- The first time, it asks you to "Allow installs from TraceDock": open the settings, turn on "Allow from this source", come back, and tap Install again.
- To check by hand: Settings → Safety & app → Updates → **Check now**.
- Manual update also works: download the new APK from Releases and install it **over** the old one without uninstalling (uninstalling deletes your apps and settings).
- If Android says "App not installed" or "conflicts with an existing package", the APK may have been signed with a different key, which means it may not be official. **Do not uninstall and reinstall**; first check where the APK came from.

## Troubleshooting

- **The bar disappears when the Settings app is open**: this is how Android works. On the Settings app and some other screens, Android hides other apps' overlays. It is not a fault; the bar comes back when you leave Settings.
- **The bar disappears or stops after a while (battery management)**:
  - Open Settings → Safety & app → Troubleshooting → **Run setup again** and check battery optimization, auto-start and "Manage app if unused".
  - Example from the phone's settings (Android 16, Pixel wording): Settings → Apps → TraceDock → **App battery usage** → **Allow background usage** → **Unrestricted**. Names and locations differ by manufacturer (a ColorOS example is in "What it does" in the README).
- **The "Display over other apps" switch can't be turned on**: see step 1 of the setup wizard above (Allow restricted settings).
- **Reporting a problem**: Settings → Safety & app → Troubleshooting → **Report a problem**. Describe what happened, then **Open an issue on GitHub** (needs a GitHub account), or copy or share the text. The app never sends anything by itself. Reports are received in this repository's [Issues](https://github.com/otoritan-dev/tracedock/issues).
- **Security problems**: do not post them in Issues; use the channel in [SECURITY.md](../SECURITY.md).
- Known limitations: [README, "Known limitations"](../README.md#known-limitations).

---

<a id="screenshots"></a>

## Screenshots

Taken on an Android 16 emulator **set to Japanese**, with TraceDock 2.2.25. The look and wording differ by phone, version and language; the English names of each screen are given in the captions.

<a id="fig-1"></a>

**Figure 1 — Install unknown apps** (turn on "Allow from this source" for the browser that opens the APK)

<img src="images/setup/01-install-unknown-apps.png" alt="Install unknown apps screen (Japanese UI): the Allow from this source switch for Chrome" width="360">

<a id="fig-2"></a>

**Figure 2 — Display over other apps (list)** — pick TraceDock in the list

<img src="images/setup/02-overlay-list.png" alt="Display over other apps list (Japanese UI); TraceDock shows Not allowed" width="360">

<a id="fig-3"></a>

**Figure 3 — Display over other apps (TraceDock)** — turn the switch on and go back

<img src="images/setup/03-overlay-switch.png" alt="TraceDock's Allow display over other apps switch turned on (Japanese UI)" width="360">

<a id="fig-4"></a>

**Figure 4 — Choose apps** — each tap fills the next empty slot; the top row has the device switches

<img src="images/setup/04-app-picker.png" alt="App picker (Japanese UI): app for slot 6, Done (5), device switches and the app list" width="360">

<a id="fig-5"></a>

**Figure 5 — Edit mode** — the tray (remove, Vertical, Done), the end circles (length and bend), and + (add)

<img src="images/setup/05-edit-mode.png" alt="Bar edit mode (Japanese UI): tray with remove area, Vertical and Done; circles on the bar's ends and top; add button" width="480">
