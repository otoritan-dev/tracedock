## TraceDock {{VERSION}}

See [CHANGELOG.md](https://github.com/{{REPO}}/blob/v{{VERSION}}/CHANGELOG.md) for what changed and **permission changes** in this version.

TraceDock does not collect any data. Its only network connection is the update check, which reads this repository's public GitHub releases and downloads the APK from GitHub when you tap Install; nothing about you or your phone is sent, and it can be turned off in Settings (checked automatically when this APK was built: exact permission list, HTTPS only, update address). It only launches apps; it does not read or operate other apps. It is not affiliated with any delivery company. No warranty.

### File

| File | SHA-256 |
|---|---|
| `tracedock-v{{VERSION}}.apk` | `{{APK_SHA256}}` |

- Signing certificate SHA-256: `{{CERT_SHA256}}`
- Built by GitHub Actions from tag `v{{VERSION}}` (unsigned APK SHA-256 `{{UNSIGNED_SHA256}}`)
- Build provenance (when the repository is public): `gh attestation verify tracedock-v{{VERSION}}.apk --repo {{REPO}}`

### Check the file

- Windows (PowerShell): `Get-FileHash .\tracedock-v{{VERSION}}.apk -Algorithm SHA256`
- Windows (Command Prompt): `certutil -hashfile tracedock-v{{VERSION}}.apk SHA256`
- macOS / Linux: `shasum -a 256 tracedock-v{{VERSION}}.apk`
- All digits must match the value above. On a phone only, download directly from this page instead of receiving the file from someone.

### Install

1. Download the APK from this page and open it. Allow “Install unknown apps” for the browser or file app you used (you can turn it off again afterwards).
2. Google Play Protect may warn about an unknown app. Continue only if you downloaded the APK from this page and the checksum matches.
3. If the “Display over other apps” switch is greyed out or says “Restricted setting”: Settings → Apps → TraceDock → ︙ (top right) → “Allow restricted settings”, then turn the switch on again.
4. The setup wizard then guides you through display over other apps, battery optimization, background activity (some manufacturers), “Manage app if unused”, and notifications.

### Update

- From 2.2.3 on, TraceDock shows a notice on its home screen when a newer release is published here; tap Install. Or install the new APK over the old one by hand — do not uninstall first (uninstalling removes your apps and settings).
- If you see “App not installed” or “conflicts with an existing package”, the APK may not be official (signed with a different key). **Do not uninstall and retry** — check where the file came from first.
- Test builds made before the first release were signed with a different key. If you have one of those: take a screenshot of its settings QR (Share settings by QR), uninstall it, install this release, then Receive settings by QR → choose the screenshot.
