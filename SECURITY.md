# Security

## Reporting a problem

Please report security problems privately through **Security → Report a vulnerability** on this repository (GitHub private vulnerability reporting), not in a public issue.

Ordinary bugs can go to [Issues](../../issues). Do not include personal information or screenshots that show your notifications, other apps or your location.

## What TraceDock does and does not do

- The only network connection is the update check: it reads this repository's public GitHub releases (`api.github.com`) and, when you tap Install, downloads the APK from GitHub. No account, token or information about you or your phone is sent (fixed User-Agent `TraceDock-update-check`). The automatic check can be turned off in Settings; then TraceDock connects only when you tap “Check now”, or “Install” on a new version it already found.
- HTTPS only, GitHub hosts only (`api.github.com`, `github.com`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com`). Redirects are followed one by one and stopped if they leave these hosts. Every release build is checked by CI: the permission list must match exactly, cleartext traffic must be off, and the update address must be this repository.
- Updates are installed through Android's installer only after TraceDock checks that the package name, version and signing certificate match the installed app. Android itself refuses an update signed with a different key.
- No analytics, ads, crash reporting or remote configuration.
- It launches apps; it does not read the screen or operate other apps (no accessibility service).
- Settings are stored only on the phone (`allowBackup=false`).

## Signing key

Official APKs are signed with one release key. Its certificate SHA-256 is:

`3D:08:B6:31:5F:66:C8:6D:23:D6:0A:CB:57:D1:C5:58:E9:1E:6B:A8:E9:C6:11:1A:D2:04:5C:46:68:CC:0C:06`

## If the signing key ever has to change

This is the notice that will be posted at the top of this README and of the latest release if the key is lost or leaked:

> **Signing key changed (from version X.Y.Z).** The previous key was [lost / possibly leaked] on YYYY-MM-DD.
> - Do not install TraceDock APKs from anywhere other than this repository's Releases.
> - Versions from X.Y.Z are signed with a new key (certificate SHA-256: `…`). They cannot be installed over older versions: uninstall the old version first, then install the new one and set up your apps again.
> - If you were offered an update that installs over your current version without uninstalling after YYYY-MM-DD, do not install it.
