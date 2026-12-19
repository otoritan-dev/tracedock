# TraceDock — a guide for AI assistants (installing and using)

> **About this file**: the TraceDock guide for AI assistants (installing, using, troubleshooting, and getting problems to the developer) in one file. Give it to any AI assistant as it is, or send it to someone. Built from `docs/ai-setup.md` in otoritan-dev/tracedock. Latest version: https://github.com/otoritan-dev/tracedock/raw/main/docs/download/tracedock-ai-guide.md

**English** · [日本語](https://github.com/otoritan-dev/tracedock/raw/main/docs/download/tracedock-ai-guide.ja.md)

This document is meant to be **given to an AI assistant so it can walk you through installing TraceDock on your own phone and answer your questions about using it**.
How to use it: paste this file (or its URL) into any AI assistant and ask, for example, "I want to install TraceDock" or "How do I stick the bar to the edge of the screen?".
People can also read it directly. Example screens are in [Screenshots](#screenshots).
If a problem isn't solved, your AI assistant can write a report for the developer ([Getting it to the developer](#report)).
A single-file version of this guide, usable without a GitHub account, is also available: [tracedock-ai-guide.md](https://github.com/otoritan-dev/tracedock/blob/main/docs/download/tracedock-ai-guide.md) (save it and give it to an AI, or send it by DM).

Contents:

- **Part 1 — Install**: [Check the phone](#check-the-phone) · [Download the APK](#download-the-latest-apk) · [Unknown apps](#allowing-unknown-apps) · [Permissions](#permissions-tracedock-needs-and-why) · [First-time setup](#first-time-setup) · [Updating](#updating)
- **Part 2 — Use**: [Three gestures](#what-the-three-gestures-do) · [Editing](#editing-the-bar) · [Sticking to the edges](#sticking-to-the-edges) · [Device switches](#device-switches) · [Home screen](#the-home-screen) · [Every setting](#every-setting)
- **Part 3 — Troubleshooting**: [By symptom](#troubleshooting-by-symptom) · [Known limitations](#known-limitations) · [Getting it to the developer](#report)

---

## Instructions for the AI (how to guide the user)

You are helping someone install and use the Android app TraceDock. Follow these rules.

1. **Before giving any steps, ask for the phone's model (manufacturer) and Android version.** If the user doesn't know, explain how to check (see "Check the phone" below), then continue.
2. **If the phone runs a version older than Android 8.0, say that TraceDock cannot be installed and stop.** Do not suggest workarounds.
3. **Give one to three steps at a time.** Ask whether they are done, or what is on the screen, before moving on. Screen wording differs by model and version, so adapt your wording to what the user sees.
4. **Whenever you ask the user to grant a permission, give the reason with it.** Take the reason from the table "Permissions TraceDock needs, and why" below. Never ask for a permission that is not in the table. If the user says TraceDock is asking for a permission that is not in the table, tell them to check that they got the app from the official source.
5. **Point only to the official Releases page as the source of the APK.** If the user got the APK from another site or person, tell them not to install it until the SHA-256 check passes.
6. **Do not state anything as fact that is not in this document or the repository's README.** If something is not covered, say so and point to the README or Issues. Do not guess a manufacturer's settings path as if it were certain (say "on many phones" or "if you can't find it, search for it in the Settings app").
7. **Answer in the user's language.** TraceDock's own screens can be shown in English, Japanese, Chinese (Simplified), Korean or Spanish, chosen on the app's first screen.
8. **Answer questions about using the app from Part 2 and Part 3.** When pointing to a setting, give its path (for example Settings → Touch feel → Scrolling feel → Swipe sensitivity) and its default, and say in a few words what changes. Never say the app has a feature that is not in this document.
9. **When the user says something "doesn't work" or "doesn't open", go through the checks in Part 3 in order.** Do not jump to reinstalling (uninstalling deletes the user's apps and settings).
10. **If a problem isn't solved, or looks like a bug, offer once to help get it to the developer.** How, and the report's shape: [Getting it to the developer](#report). Don't push; if the user declines, don't ask again.

---

# Part 1 — Install

## Check the phone

- **It must be an Android phone.** TraceDock does not work on iPhone or iPad.
- **It must run Android 8.0 or later.** How to check (most phones): Settings app → "About phone" (or "About device") → "Android version". If you can't find it, search for "Android version" in the Settings app.
- **Note the manufacturer too.** On ColorOS (OPPO, realme, OnePlus), MIUI (Xiaomi, Redmi, POCO), Huawei, vivo and Samsung, an extra "keep running in the background" setting is needed later.

## Download the latest APK

1. On the phone, open the official Releases page in a browser: <https://github.com/otoritan-dev/tracedock/releases>
2. Under **Assets** of the top (latest) release, tap `tracedock-v<version>.apk` to download it.
3. If you received the APK from someone else, or downloaded it on a computer, check that its SHA-256 matches the one in the release notes, every digit, before installing (how: [README, "Install"](https://github.com/otoritan-dev/tracedock/blob/main/README.md#install)). If you only have a phone, downloading directly from the Releases page in the phone's browser is the safest way.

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

---

# Part 2 — Use

## What the three gestures do

Everything on the bar can be explained with three gestures.

- **Trace and release** — the app under your finger lights up; lift your finger to launch it. Release outside the bar to cancel. While you trace, the selected app is shown large above the bar (Large preview; can be turned off). A short vibration marks each change of selection (Vibration setting).
  - The launch timing can be changed to "On passing" (launch as soon as you enter another button).
- **Long-press to grab** — a short vibration means the bar is grabbed. Move it and release; it stays there. Released near the left, right or bottom edge, it sticks to that edge ([Sticking to the edges](#sticking-to-the-edges)).
- **Release on "Edit"** — while you hold the bar, an **Edit** circle (the tray) appears beside it. Release there to enter edit mode (the bar is placed where you release it; it stays under your finger even over the circle). Release anywhere else to just move the bar.

**When the apps don't fit (carousel)**: with many apps, when the buttons would get too small, the whole strip scrolls sideways. The middle app is selected and launches on release (in this layout it is always the middle app on release, whatever the launch timing setting). The feel of the scrolling is set in Settings → Touch feel → **Scrolling feel**. What a tap does is set by "Bring tapped apps to the center" (on: the tapped app first glides to the center and opens when tapped again or on swipe-and-release; off: it opens right away).

## Editing the bar

**Entering edit mode**: tap **Edit on bar** on the home screen, or grab the bar and release it on the "Edit" circle. In edit mode the icons wiggle and the notification says "Editing (tap Done on the tray to finish)".

| To do this | Do this |
|---|---|
| Add apps | Tap **+** on the bar → the app picker. Each tap fills the next empty slot, so keep tapping. The search box is at the top. Up to 10. **Choose apps** on the home screen does the same |
| Reorder | Hold an icon and move it (one at a time) |
| Remove | Drop the icon on the tray ("Drop here to remove"). In the app picker, tap a ✓ app again or tap × |
| Change the length | Pull an end circle along the bar |
| Bend | Pull an end circle outward to bend that end. Pull the middle circle to lift the middle into an arc. Lowering the left end gives an arc for the right thumb; lowering the right end, for the left thumb |
| Switch vertical / horizontal | **Vertical / Horizontal** on the tray (or Settings → Bar look → Position and shape → Bar direction) |
| Finish | **Done** on the tray |
| Undo the shape | Settings → Bar look → Position and shape → **Reset position**, **Auto length**, **Straighten** |

- With automatic length, the bar grows with the number of apps, up to half the screen width.
- When the bar is bent, the empty area inside the box around the bent shape does not pass touches to the app underneath ([Known limitations](#known-limitations)).

## Sticking to the edges

- **You see the stuck shape while you are still moving the bar; it is decided when you release it.** Bring the bar to the left, right or bottom edge and it takes the shape it will have along that edge right away (if the direction changes, the turned shape). Release there and it sticks in the shape you saw. Move it away from the edge before releasing and it stays where you released it, unstuck. **The top edge does not stick.**
- **The direction can change**: bring a horizontal bar to the left or right edge and it turns vertical; bring a vertical bar to the bottom edge and it turns horizontal — already while you move it. Release to keep that direction.
- **Pushing into an edge straightens the bar**: just touching the edge makes a bent bar's arc shallower all along so it lies along the edge. The deeper you push, the more of the bar lies along the edge; push all the way and the whole bar runs straight along the edge (also while the turned shape is shown). The shape you release with is kept.
- **Corners**: keep a vertical bar stuck to its edge and move it down to the bottom edge, or a horizontal bar along the bottom to the left or right edge, and its end folds into the corner.
- A short vibration marks sticking to an edge. When the direction changes, it vibrates once as the turned shape appears.
- To unstick, grab and move the bar again. To put it back where it started: Settings → Bar look → Position and shape → **Reset position**.

## Device switches

In the app picker, the top row "Device switches" can be put on the bar like apps. Trace and release on one to use it.

| Switch | What it does | Permission |
|---|---|---|
| Flashlight | Turns the camera light on or off right away | None (it does not use the camera permission either) |
| Wi-Fi | Opens the Wi-Fi panel (on Android 8–9, the Wi-Fi settings screen) | None |
| Internet | Opens the internet connectivity panel. **Android 10 and later only** | None |
| Volume | Opens the volume panel (on Android 8–9, the sound settings screen) | None |
| Brightness | Each trace-and-release cycles screen brightness: Auto → 30% → 60% → 100% → Auto (including turning adaptive brightness on or off) | "Modify system settings". The first time, an explanation appears and you turn TraceDock on in Android's settings. Without it, the other switches and app launching still work. You can withdraw it in Android's settings at any time |
| Home | Goes to the home screen | None |

## The home screen

- The **Running / Stopped** card: ▶ on the right shows the bar, ■ stops it.
- **Your apps** (how many are set), **Choose apps**, **Edit on bar**.
- **Setup** (how many steps are done) and **Continue setup**.
- **How to use** (the three gestures).
- **Settings**, **Share settings by QR**, **Receive settings by QR**, **Add a Quick Settings tile**.
- **Layout presets** (3 slots): tap an empty slot to save the current position, direction, length and bend. Tap a saved slot to switch to that layout (a label such as "Horizontal" or "Vertical・snapped right" shows what it holds). Long-press for "Overwrite with the current layout" or "Empty this slot". "Reset settings to default" keeps them.
- When a newer version exists, "New version … is available" and **Install** at the top.
- While TraceDock's own screens are open, the real bar is hidden (it appears when you leave the app).

**Sharing settings by QR**: "Share settings by QR" shows your apps, their order, the bar's position and shape as a QR code. The other person uses "Receive settings by QR" and either takes a photo or reads the QR from an image (such as a screenshot). The phone's camera app takes the photo; TraceDock does not use the camera permission. Receiving replaces the current apps, order, position, shape and touch settings (language and the driving lock are not copied; apps missing on the receiving phone are skipped). The QR contains your list of apps (no names or contacts), so choose who sees it.

**Notification and tiles**: while the bar runs, a persistent notification is shown. **Stop** in the notification stops the bar. While the driving lock is active, **Unlock for now** appears. A Quick Settings tile starts and stops the bar; another tile, "Rain / glove", switches rain/glove mode (add tiles from "Add a Quick Settings tile", or with the pencil (edit) in the Quick Settings panel).

## Every setting

Settings has three groups: **Bar look**, **Touch feel** and **Safety & app**. In Bar look, a sample bar at the top shows the result as you change things.

### Bar look

| Section | Setting | Values (default) | What changes |
|---|---|---|---|
| Button size and spacing | Button size | 36–80 dp (52) | Size of the icon circles. Bigger is easier to hit, but the apps are more likely not to fit and scroll |
| | Button spacing | 0–32 dp (8) | Gap between icons. If you set the length yourself, the length grows or shrinks with size and spacing |
| Bar color | Color inside the bar | 9 colors: navy (default), black, gray, blue, teal, green, orange, red, purple | The strip's color. White icons stay readable on all of them |
| | Background opacity | 0–100% (70%) | How see-through the strip is. Lower shows more of the screen below |
| When idle | Dim after | Never, 1–10 s (3 s) | Dims the bar after this long without a touch. A touch brings it back at once |
| | Opacity when dimmed | 10–80% (35%) | How faint it gets. It never dims while editing or while the driving lock is on |
| Position and shape | (explanation) | — | Long-press the bar to move it (near the left, right or bottom edge it sticks). Pull the circles while editing for length and bend |
| | Bar direction | Horizontal (default), Vertical | Turns the bar horizontal or vertical; same as "Vertical / Horizontal" on the tray |
| | Reset position · Auto length · Straighten | Buttons | Back to the starting place (unsticks it) / length set automatically from the number of apps / removes the bend |

### Touch feel

| Section | Setting | Values (default) | What changes |
|---|---|---|---|
| Launch and feedback | Launch timing | On release (default), On passing | On release: launch when you lift your finger. On passing: launch as soon as you enter another button. When the bar scrolls sideways, it is always the middle app on release |
| | Vibration | Off, Light (default), Strong | Feedback on each button change, stronger at the ends. Choosing one plays it once |
| | Large preview | On (default), Off | While tracing, shows the selected app large above the bar |
| Scrolling feel (only when the apps don't fit and the bar scrolls sideways; otherwise the app under your finger is always chosen) | Swipe sensitivity | 40–160%, steps of 10% (100%) | How far the selection moves for the same finger movement. Lower it if the apps change too quickly |
| | Swipe multiplier | ×1.0 (default), ×1.4, ×1.8, ×2.2 | Multiplies the sensitivity. Higher travels farther with a shorter swipe and keeps more momentum after you let go (×1.0 is the original motion) |
| | Gliding to the center | Classic, Calm, Smooth, Lively (default) | How the bar comes to rest after a swipe, or when a tapped app glides to the center. Classic: the original glide; it does not carry your swipe's speed. Calm: stops promptly without bouncing. Smooth: eases in gently. Lively: follows your swipe's momentum and swings slightly past before settling. The app that opens is always the one in the center when you let go |
| | Bring tapped apps to the center | On (default), Off | On: tapping an app that is not in the center first brings it there (it opens on a second tap or swipe-and-release). Off: the tapped app opens right away |
| | Wrap around at the ends | Off (default), On | On: the first app appears after the last, so you can keep swiping round. Off: the bar stops at the ends |
| Touch range | Touch range | 0–60 dp (16 dp) | How far outside the bar your finger still counts as on a button. Smaller is more precise; widen it for gloves or rough handling. A yellow band around the sample shows the range |
| | Rain / glove mode | Off (default), On | Wider targets, keeps the selection if you drift, ignores very short touches. "+ Add a Quick Settings tile" adds a tile to switch it |

If you upgraded from 2.2.12 or earlier, "Gliding to the center" now defaults to Lively. To get the old motion back, choose Classic (your apps, order and other settings stay).

### Safety & app

| Section | Setting | Values (default) | What it is |
|---|---|---|---|
| Safety | Lock the bar while driving | Off (default), On | When you are detected moving by car or bike, the bar dims and ignores touches (they pass through to the app below). Turning it on asks for the "Physical activity" permission. Detection uses the phone's physical-activity feature (Google Play services), may lag by tens of seconds to minutes and may not trigger, so treat it as an aid. "Unlock for now" in the notification releases it. Not available on phones without Google Play services |
| Language | Language | Phone language, English, 日本語, 中文（简体）, 한국어, Español | Language of TraceDock's screens; it can differ from the phone's |
| Updates | Check for new versions on start | On (default), Off | Only reads GitHub's public release list, at most once every 12 hours. Off: no automatic checks |
| | Check now (Install, when a new version was found) | Button | Checks by hand and shows the result (up to date / version … is available / couldn't check) |
| Troubleshooting | Run setup again | Button | Reopens the setup wizard; shows how many steps are done |
| | Swipe log | Screen | One line per swipe: what TraceDock received when you lifted your finger (last 50, kept only on this phone, sent nowhere). If a swipe didn't open the app, take a screenshot of it right away. "Report this record" on an entry opens a report with it; "Clear the log" deletes all entries |
| | Report a problem | Screen | Writes a problem report ([Getting it to the developer](#report)) |
| | Reset settings to default | Button | After a confirmation, size, color, feel, position, shape and the other settings go back to how they were when installed. Your apps and their order, layout presets and language are kept |
| About | Version, license, network | Display only | TraceDock's version, MIT License, and that it only connects to check for updates |

---

# Part 3 — Troubleshooting

## Troubleshooting by symptom

| Symptom | Likely cause and what to do |
|---|---|
| The bar doesn't appear | (1) If the home screen card says "Stopped", tap ▶. (2) The bar is hidden while TraceDock's own screens are open; leave the app. (3) Check that "Display over other apps" is allowed (Settings → Safety & app → Troubleshooting → Run setup again shows it). (4) It never shows over the Settings app (next row) |
| The bar disappears when the Settings app is open | **This is how Android works.** On the Settings app and some other screens, Android hides other apps' overlays. It is not a fault; the bar comes back when you leave Settings |
| The bar disappears or stops after a while | Battery management stopped it. (1) Run setup again and check "Exclude from battery optimization", "Turn on auto-start" and "Turn off Manage app if unused". (2) Example in the phone's settings (Android 16, Pixel): Settings → Apps → TraceDock → **App battery usage** → **Allow background usage** → **Unrestricted**. Names and places differ by manufacturer (a ColorOS example is in "What it does" in the README). (3) After a restart or an update, a bar that was running comes back by itself |
| The "Display over other apps" switch is gray | In the wizard, tap "If the switch is gray or can't be turned on" → App info → ︙ at the top right → "Allow restricted settings" → go back and turn the switch on |
| The bar is faint and ignores touches | (1) The driving lock is on (the notification says "Locked while moving") → "Unlock for now" in the notification. (2) If it is only dimmed because it was idle, a touch brings it back |
| The apps change too fast to stop on the one I want | When the bar scrolls: Settings → Touch feel → Scrolling feel → lower **Swipe sensitivity**, set **Swipe multiplier** to ×1.0, set **Gliding to the center** to Calm or Classic |
| A tap opens the app at once / a tap doesn't open the app | When the bar scrolls, this is "Bring tapped apps to the center" (on: glides to the center first; off: opens at once) |
| A slight slip loses the selection / gloves don't work | Widen **Touch range**, turn on **Rain / glove mode** |
| Touching near the bar hits the bar instead of the app below | Narrow **Touch range** |
| Touching inside a bent bar doesn't reach the app below | Known limitation (the empty area inside the box around the bent shape doesn't pass touches). Straighten the bar or move it |
| I traced and released but the app didn't open | Right away, open Settings → Safety & app → Troubleshooting → **Swipe log** and take a screenshot. You can add the entry to a report |
| The brightness switch does nothing | It needs "Modify system settings". Allow it from the explanation shown the first time you use the switch |
| There is no Internet switch | It does not exist on Android 8–9 (Android 10 and later only) |
| An app is missing from the app picker | Dual (cloned) apps are not listed. Otherwise, please report it |
| Updating says "App not installed" or "conflicts with an existing package" | The APK may have been signed with a different key, so it may not be official. **Do not uninstall and reinstall**; check where it came from |
| "Couldn't check" for updates | Offline, for example. The app works as usual. Try again in Settings → Safety & app → Updates → Check now |
| The driving lock can't be used | Not available on phones without Google Play services, or when the "Physical activity" permission was refused |

**Reinstalling is the last resort.** Uninstalling deletes your apps and settings (if you saved the QR from "Share settings by QR" as an image beforehand, you can restore apps, order, position, shape and touch settings).

If none of this solves it, [there is a way to get it to the developer](#report) — your AI assistant can write the report.

## Known limitations

- The bar does not show over the Settings app and some other screens; this is Android's behavior.
- The app cannot read whether auto-start or background permission is on (in setup you tap "done" yourself).
- Paths for manufacturers other than ColorOS have not been checked on real phones.
- When the bar is bent, the empty area inside its bounding box doesn't pass touches to the app below.
- Dual (cloned) apps are not listed.
- Driving-lock detection may lag by tens of seconds to minutes, and may not trigger.
- Up to 10 apps.

<a id="report"></a>

## Getting it to the developer (reports and requests)

TraceDock is improved through reports from the people who use it. When something doesn't work the way you expect, or is hard to understand, there is a way for it to reach the developer — and if you ask, your AI assistant will write the report for you.

### How the AI should help with a report

1. **First, try to solve it with this document.** Usage questions: Part 2. Something not working: [Troubleshooting by symptom](#troubleshooting-by-symptom).
2. **If it is still not solved, or the behavior looks like a bug, offer once.** For example: "If you like, I can write a report for the developer — you would only need to paste it." If the user declines, don't ask again. If the problem was solved, there is no need to offer (at most, mention that unclear parts of the docs can be reported too).
3. **Collect what the report needs from the conversation, and ask only for what is missing.**
   - TraceDock version (shown at the very bottom of the app's home screen as "TraceDock 2.2.32 · …")
   - Phone maker, model and Android version
   - Steps to reproduce (numbered)
   - What the user expected and what actually happened
   - Related settings (rain/glove mode, driving lock, curved bar, Quick Settings tile, QR share, update check, etc.)
   - Where the APK came from (this repository's Releases or not)
   - If a trace-and-release didn't open an app: whether there is a screenshot of Settings → Safety & app → Troubleshooting → Swipe log
4. **Keep personal information out.** No names, phone numbers, addresses or work area, and no screenshots showing notifications, other apps' content or location. If the user's words include any, remove them before writing the report.
5. **Give the report in the template below, as a single code block** so the user can copy it in one go. Write it in the user's language (the issue form's field names are in English and Japanese).
6. **Suggest one way to send it, matching the user's situation** (see "How to send it").

### Report template

The order matches the fields of the "Bug report" issue form on GitHub.

```text
■ TraceDock version
2.2.32

■ Phone maker and Android version
(e.g.) Google Pixel 8 / Android 16

■ Steps to reproduce
1. (e.g.) Put the bar vertically on the right edge
2. (e.g.) Trace from bottom to top
3. (e.g.) Release on the maps app

■ What you expected and what happened
Expected: (e.g.) the maps app opens
Happened: (e.g.) nothing opens; the bar stays

■ Related settings
(e.g.) Rain / glove mode on, curved bar

■ Where did you get the APK?
From this repository's Releases page

■ Anything else
(e.g.) Screenshot of the swipe log (attached)
```

For a request or "this part is hard to understand", "What I want to do" and "What's in the way" are enough in place of the steps and expected/actual.

### How to send it

- **With a GitHub account**: open <https://github.com/otoritan-dev/tracedock/issues/new/choose>.
  - For a bug, choose **Bug report** and paste each part of the report into the field with the same name.
  - For requests or unclear parts (not a bug), open a blank issue and paste the report as it is.
- **From the app**: Settings → Safety & app → Troubleshooting → **Report a problem**. Paste the report into "What happened", "Steps to reproduce" and "What you expected" (the app adds the phone model, Android version and TraceDock version itself; you can remove each). You can attach one swipe-log entry. **Open an issue on GitHub** opens an issue form with the text filled in (needs a GitHub account). The app never sends anything by itself.
- **Without a GitHub account**: **Copy** the report into a notes app, or **Share** it to yourself (the app's "Report a problem" screen also has Copy and Share). The developer receives reports in this repository's [Issues](https://github.com/otoritan-dev/tracedock/issues), so a GitHub account is needed for it to reach them. If you keep the text, you can paste it as it is once you have an account.
- **Security problems** (weaknesses others could abuse): do not post them in Issues; use the private channel in [SECURITY.md](https://github.com/otoritan-dev/tracedock/blob/main/SECURITY.md).

---

<a id="screenshots"></a>

## Screenshots

Taken on an Android 16 emulator **set to Japanese**, with TraceDock 2.2.25. The look and wording differ by phone, version and language; the English names of each screen are given in the captions.

<a id="fig-1"></a>

**Figure 1 — Install unknown apps** (turn on "Allow from this source" for the browser that opens the APK)

[Image: Install unknown apps screen (Japanese UI): the Allow from this source switch for Chrome](https://github.com/otoritan-dev/tracedock/blob/main/docs/images/setup/01-install-unknown-apps.png)

<a id="fig-2"></a>

**Figure 2 — Display over other apps (list)** — pick TraceDock in the list

[Image: Display over other apps list (Japanese UI); TraceDock shows Not allowed](https://github.com/otoritan-dev/tracedock/blob/main/docs/images/setup/02-overlay-list.png)

<a id="fig-3"></a>

**Figure 3 — Display over other apps (TraceDock)** — turn the switch on and go back

[Image: TraceDock's Allow display over other apps switch turned on (Japanese UI)](https://github.com/otoritan-dev/tracedock/blob/main/docs/images/setup/03-overlay-switch.png)

<a id="fig-4"></a>

**Figure 4 — Choose apps** — each tap fills the next empty slot; the top row has the device switches

[Image: App picker (Japanese UI): app for slot 6, Done (5), device switches and the app list](https://github.com/otoritan-dev/tracedock/blob/main/docs/images/setup/04-app-picker.png)

<a id="fig-5"></a>

**Figure 5 — Edit mode** — the tray (remove, Vertical, Done), the end circles (length and bend), and + (add)

[Image: Bar edit mode (Japanese UI): tray with remove area, Vertical and Done; circles on the bar's ends and top; add button](https://github.com/otoritan-dev/tracedock/blob/main/docs/images/setup/05-edit-mode.png)
