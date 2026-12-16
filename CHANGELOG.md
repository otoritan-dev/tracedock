# Changelog

## 2.2.3

First release published from this repository.

### Added

- Floating app-switcher bar: slide and release to launch, long-press to move, drop on the edit spot to edit. Up to 10 apps, carousel when they do not fit, adjustable length and arc, any screen edge, portrait and landscape.
- Look of the bar: size, spacing, band color, fading when unused (how faint and after how many seconds).
- Touch reach setting (how far outside the bar a finger still counts).
- Setup wizard (language first, one setting per screen, manufacturer-specific background-activity paths).
- Quick Settings tiles (start/stop the bar, rain/glove mode).
- Rain / glove mode.
- Optional lock while driving (Activity Recognition, through Google Play services).
- Device switches on the bar (flashlight; Wi-Fi, Internet and Volume panels).
- Share settings by QR code.
- **Update check**: when a newer release is published here, the home screen shows a notice; tap Install to download it from GitHub and install it over the current version. Checked when you open the app, at most every 12 hours, and by hand in Settings. Can be turned off.
- English, Japanese, Simplified Chinese, Korean and Spanish.

### Changed

- —

### Fixed

- —

### Permission changes

First release, so every permission is new. The full list (checked by CI on every release build):

- `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `VIBRATE`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
- `QUERY_ALL_PACKAGES`, `com.android.permission.GET_INSTALLED_APPS` (app list)
- `ACTIVITY_RECOGNITION`, and `com.google.android.gms.permission.ACTIVITY_RECOGNITION` on Android 8–9 (only used when the driving lock is turned on)
- `INTERNET` — only for the update check (GitHub releases, HTTPS only)
- `REQUEST_INSTALL_PACKAGES` — to hand a downloaded update to Android's installer
- No network-state permissions (`ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`).

### Install notes

- New install. Test builds made before this release were signed with a different key and cannot be updated in place. To keep your apps and layout: in the test build, open “Share settings by QR” and take a screenshot of the QR; uninstall the test build; install this release; then “Receive settings by QR” → choose the screenshot. (Language is not included in the QR; choose it again.)
