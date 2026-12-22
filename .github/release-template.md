## TraceDock {{VERSION}}

**English** · [日本語](#日本語)

TraceDock is a floating app-switcher bar for Android. Slide along the bar and let go to open the app under your finger — made for one-handed use, for example while working deliveries. It only launches apps; it does not read the screen or operate other apps.

### Main features

- A bar on any screen edge, portrait or landscape. Up to 10 apps; it scrolls like a carousel when they do not fit. Adjustable length, curve, size, spacing, color and fading.
- Long-press to move the bar. It snaps to the screen edges and bends along them; the length and curve are remembered separately for portrait and landscape.
- Device switches on the bar: flashlight, screen brightness (Auto → 30% → 60% → 100%), Home, and the Wi-Fi, Internet and Volume panels.
- Scrolling feel for the carousel: how the bar glides to the center (Classic, Calm, Smooth or Lively), a swipe multiplier, bringing a tapped app to the center, and wrap-around at the ends.
- Settings in three groups: Bar look, Touch feel, and Safety & app.
- Preview: the bar itself stays on screen while you adjust it, so changes can be checked on the spot.
- Quick Settings tiles (start / stop, rain / glove mode), rain / glove mode, and an optional lock while driving.
- Share your layout with a QR code. Report a problem as text that you copy or share yourself, or open as an issue on GitHub.
- A setup wizard that asks for one setting per screen. English, Japanese, Simplified Chinese, Korean and Spanish.
- Update check: when a newer release is published here, the home screen shows a notice and you can install it over the current version.

See [CHANGELOG.md](https://github.com/{{REPO}}/blob/v{{VERSION}}/CHANGELOG.md) for what changed and permission changes.

### What's new in {{VERSION}} (since 2.2.32)

**Preview: see the bar you are setting up (2.2.34–2.2.37)**
- A preview mode (on the home screen, just above Settings) shows the bar itself while you change its settings, so size, color, glass style and touch feel can be checked on the spot instead of going back to another app. In preview, tapping an app does not open it.
- The wording inside the preview was unified (2.2.35), and the large preview now works as expected (2.2.36).
- The preview is now only about the bar's look and feel. Sections that do not change the bar on the spot — bar direction, Safety & app, language, and Update — were moved out of the preview (2.2.36, 2.2.37). They are still in Settings as before.

**Glass style (2.2.33)**
- A glass-style frame for the bar: the chosen color turns into frosted glass, the color swatches switch to how they look in glass, and the wallpaper behind the bar blurs through it (Android 12 and later, while the bar is straight; otherwise frosted color without blur).

**Touch range limit (2.2.36)**
- The maximum touch area around the bar is now 24dp (was 60dp), so a wide touch area can no longer cover the apps around the bar.

**Notices (2.2.36)**
- The cancellation notice is shown on its own line again, separate from the other notices.

No permission changes (still 14).

### File

| File | SHA-256 |
|---|---|
| `tracedock-v{{VERSION}}.apk` | `{{APK_SHA256}}` |

- Signing certificate SHA-256: `{{CERT_SHA256}}`
- Built by GitHub Actions from tag `v{{VERSION}}` (unsigned APK SHA-256 `{{UNSIGNED_SHA256}}`). The build checked the exact permission list, that the APK is not debuggable, HTTPS only, and the update address.
- Build provenance (when the repository is public): `gh attestation verify tracedock-v{{VERSION}}.apk --repo {{REPO}}`

### Install

Requires Android 8.0 or later.

**Recommended: ask your own AI assistant (for example Claude on your computer) to download it from this page and install it.**

Why we recommend this:
- It downloads the APK only from this official Releases page, not from a file someone sent you.
- Before installing, it checks the two values above — the APK's SHA-256 and the signing certificate — every time. These are the checks people most often skip by hand.
- It installs over USB with `adb`, so you do not have to allow your browser or file app to install unknown apps.

What you need: a computer where the assistant can run commands, Android's SDK platform-tools (`adb`, `apksigner`), a USB cable, and **USB debugging** turned on in the phone's Developer options (turn it off again afterwards). Example request:

> Download `tracedock-v{{VERSION}}.apk` and `SHA256SUMS.txt` from https://github.com/{{REPO}}/releases/tag/v{{VERSION}}. Check that the APK's SHA-256 matches SHA256SUMS.txt, and that `apksigner verify --print-certs` shows the certificate SHA-256 `{{CERT_SHA256}}`. Only if both match, install it on my phone with `adb install -r`. If anything does not match, stop and tell me.

**By hand:**

1. On the phone, open this page in the browser and download `tracedock-v{{VERSION}}.apk`. (If you download on a computer instead, check the SHA-256 first: Windows PowerShell `Get-FileHash .\tracedock-v{{VERSION}}.apk -Algorithm SHA256`, Command Prompt `certutil -hashfile tracedock-v{{VERSION}}.apk SHA256`, macOS / Linux `shasum -a 256 tracedock-v{{VERSION}}.apk`. All digits must match the table above.)
2. Open the APK. Allow “Install unknown apps” for the browser or file app you used (you can turn it off again afterwards).
3. Google Play Protect may warn about an unknown app. Continue only if you downloaded the APK from this page.
4. If the “Display over other apps” switch is greyed out or says “Restricted setting”: Settings → Apps → TraceDock → ︙ (top right) → “Allow restricted settings”, then turn the switch on again.
5. The setup wizard then guides you through display over other apps, battery optimization, background activity (some manufacturers), “Manage app if unused”, and notifications.

### Update

- TraceDock shows a notice on its home screen when a newer release is published here; tap Install. Or install the new APK over the old one by hand — do not uninstall first (uninstalling removes your apps and settings).
- If you see “App not installed” or “conflicts with an existing package”, the APK may not be official (signed with a different key). **Do not uninstall and retry** — check where the file came from first.
- Test builds made before the first release may be signed with a different key. If you have one of those: take a screenshot of its settings QR (Share settings by QR), uninstall it, install this release, then Receive settings by QR → choose the screenshot.

### Permissions and why

| Permission | Why |
|---|---|
| Display over other apps (`SYSTEM_ALERT_WINDOW`) | To show the bar on top of other apps |
| Foreground service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`) | To keep the bar on screen |
| Notifications (`POST_NOTIFICATIONS`) | For the ongoing notification (Stop, Unlock for now) |
| Vibration (`VIBRATE`) | Haptic feedback when the selection changes and when you grab the bar |
| Start at boot (`RECEIVE_BOOT_COMPLETED`) | To bring the bar back after a restart or an update, if it was running |
| Battery optimization request (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) | To ask you to exclude the app from battery optimization so the bar is not closed |
| App list (`QUERY_ALL_PACKAGES`, `com.android.permission.GET_INSTALLED_APPS`) | To list the apps you can put on the bar. The second one exists only on some devices |
| Physical activity (`ACTIVITY_RECOGNITION`; on Android 8–9 `com.google.android.gms.permission.ACTIVITY_RECOGNITION`) | Only for the optional driving lock, requested when you turn it on |
| Internet (`INTERNET`) | Only for the update check (reading this repository's GitHub releases and downloading the new APK). HTTPS and GitHub only |
| Install apps (`REQUEST_INSTALL_PACKAGES`) | To hand the downloaded update to Android's installer. Android asks you to allow it the first time |
| Modify system settings (`WRITE_SETTINGS`) | Only for the brightness switch (screen brightness and auto-brightness). Android asks you to allow it the first time you use the switch |

14 permissions in total. TraceDock does not collect any data. The only network connection is the update check; nothing about you or your phone is sent. Turning off the automatic check in Settings stops it; then TraceDock connects only when you tap “Check now”, or “Install” on a new version it already found.

### Known limitations

- When you go back from the TraceDock app to the home screen, the bar reappears once Android has finished the switch; with gesture navigation this can take up to about a second.
- Limitations that apply to this version are listed under “Known limitations” in [CHANGELOG.md](https://github.com/{{REPO}}/blob/v{{VERSION}}/CHANGELOG.md) and in the README.

### License

MIT. Third-party software included in the APK: [THIRD-PARTY-NOTICES.md](https://github.com/{{REPO}}/blob/v{{VERSION}}/THIRD-PARTY-NOTICES.md). No warranty. Operate your phone only where it is safe. TraceDock is not affiliated with any delivery company.

---

## 日本語

TraceDock は Android の画面に浮かぶアプリ切り替えのバーです。バーをなぞって指を離すと、離した位置のアプリが開きます。配達の仕事中など、片手で使うために作りました。アプリを起動するだけで、画面を読んだり他のアプリを操作したりはしません。

### 主な機能

- 画面のどの辺にも置けるバー（縦置き・横置き）。アプリは 10 個まで、入りきらない時は流れるように送れます。長さ・曲げ・大きさ・間隔・色・使わない時の薄さを変えられます
- 長押しでバーを動かせます。画面の端に吸い付いて端に沿って曲がり、長さと曲げは縦置き・横置きで別々に覚えます
- 端末のスイッチをバーに置けます：ライト、画面の明るさ（自動 → 30% → 60% → 100%）、ホーム、Wi-Fi・インターネット・音量のパネル
- 流れる並びの手触りを選べます：中心へ寄る動き（従来の動き・落ち着いた・なめらか・いきおい）、なぞりの倍率、押したアプリを中心へ寄せる、端から反対の端へつなげる
- 設定は 3 つに分類：バーの見た目・操作の感覚・安全と管理
- プレビュー：バーを出したまま設定を変え、その場で確かめられます
- クイック設定のタイル（開始・停止、雨・手袋モード）、雨・手袋モード、運転中のロック（使う時だけ）
- QR コードで並びを受け渡し。不具合の報告は文を作るだけで、送るのは自分でコピー・共有した時か、GitHub で起票した時だけ
- 1 画面に 1 つずつの初期設定。英語・日本語・中国語（簡体）・韓国語・スペイン語
- 更新の確認：ここで新しい版が出ると、ホームの画面に知らせが出て、上書きで入れられます

変更点と権限の変化は [CHANGELOG.md](https://github.com/{{REPO}}/blob/v{{VERSION}}/CHANGELOG.md) にあります。

### {{VERSION}} の変更点（2.2.32 から）

**プレビュー：設定中のバーそのものが見える（2.2.34〜2.2.37）**
- プレビューが出るようになりました（ホームの画面、「設定」のすぐ上）。大きさ・色・ガラス風・操作の感覚を変えると、その場でバーに反映されます。他のアプリへ戻って確かめる必要がありません。プレビューの中では、アプリを押しても開きません
- プレビューの文言を統一し（2.2.35）、大きなプレビューが正しく働くよう直しました（2.2.36）
- プレビューは「バーの見た目と手触りを確かめる場所」に寄せました。その場で変わらない項目（バーの向き・安全と管理・言語・更新）はプレビューから外しました（2.2.36・2.2.37）。設定の中にはこれまでどおりあります

**ガラス風（2.2.33）**
- バーにガラス風の枠が付きました。選んだ色がすりガラスになり、色の見本もガラス仕様の見え方に切り替わります。バーの後ろの壁紙がぼけて透けます（Android 12 以降で、バーがまっすぐな時。それ以外はぼかしなしのすりガラスの色）

**タッチ範囲の上限（2.2.36）**
- バーの周りのタッチ有効範囲の最大を 24dp に下げました（これまでは 60dp）。広げすぎて周りのアプリを覆ってしまうことがなくなります

**知らせ（2.2.36）**
- キャンセルの知らせだけを、ほかの知らせと分けて別の行に出す形に戻しました

権限の変更はありません（14 件のまま）。

### ファイル

上の「File」の表の SHA-256 と、署名の証明書の SHA-256 を照らしてください（`tracedock-v{{VERSION}}.apk`：`{{APK_SHA256}}`、証明書：`{{CERT_SHA256}}`）。GitHub Actions がタグ `v{{VERSION}}` から作って署名した物です。

### 入れ方

Android 8.0 以上で動きます。

**一番のおすすめ：自分の AI アシスタント（パソコンの Claude など）に、このページから落として入れてもらう**

おすすめする理由：
- APK をこの公式のリリースのページからだけ落とします。人から送られてきたファイルを使いません
- 入れる前に、上の 2 つの値（APK の SHA-256 と署名の証明書）を毎回照らします。手作業では一番飛ばされやすい確かめです
- USB で `adb` を使って入れるので、ブラウザやファイルのアプリに「不明なアプリのインストール」を許さなくて済みます

要るもの：アシスタントがコマンドを動かせるパソコン、Android の SDK Platform-Tools（`adb`・`apksigner`）、USB ケーブル、スマホの開発者向けオプションの **USB デバッグ** を ON（終わったら OFF に戻してください）。頼み方の例：

> https://github.com/{{REPO}}/releases/tag/v{{VERSION}} から `tracedock-v{{VERSION}}.apk` と `SHA256SUMS.txt` を落として。APK の SHA-256 が SHA256SUMS.txt と一致すること、`apksigner verify --print-certs` の証明書の SHA-256 が `{{CERT_SHA256}}` であることを確かめて、両方合った時だけ `adb install -r` で私のスマホに入れて。どちらかが合わなければ、入れずに教えて。

**手で入れる場合：**

1. スマホのブラウザでこのページを開き、`tracedock-v{{VERSION}}.apk` を落とします（パソコンで落とした場合は先に SHA-256 を確かめます：Windows の PowerShell `Get-FileHash .\tracedock-v{{VERSION}}.apk -Algorithm SHA256`、コマンドプロンプト `certutil -hashfile tracedock-v{{VERSION}}.apk SHA256`、Mac・Linux `shasum -a 256 tracedock-v{{VERSION}}.apk`。全桁が上の値と一致すること）
2. APK を開きます。使ったブラウザかファイルのアプリに「不明なアプリのインストール」を許可します（後で OFF に戻せます）
3. Google Play プロテクトが「不明なアプリ」と警告することがあります。このページから落とした時だけ続けてください
4. 「他のアプリの上に重ねて表示」のスイッチが灰色・「制限付き設定」と出る時：設定 → アプリ → TraceDock → 右上の︙ →「制限付き設定を許可」のあと、もう一度スイッチを ON
5. あとは初期設定が、重ね表示・電池の最適化・バックグラウンドの動作（一部のメーカー）・「使用されていないアプリを管理」・通知の順に案内します

### 更新

- ここで新しい版が出ると、TraceDock のホームの画面に知らせが出ます。「入れる」を押してください。手で新しい APK を上から入れても構いません。先にアンインストールしないでください（登録したアプリと設定が消えます）
- 「アプリはインストールされていません」「既存のパッケージと競合」と出たら、公式でない（別の鍵で署名された）APK かもしれません。**アンインストールしてやり直さず**、まずファイルの出どころを確かめてください
- 初めての公開より前の試しのビルドは、別の鍵で署名されていることがあります。その場合は、試しのビルドの「設定を QR で渡す」の QR を画面に写して保存 → アンインストール → この版を入れる →「QR で設定を受け取る」でその画像を選ぶ、の順で並びを持ち越せます

### 権限とその理由

| 権限 | 理由 |
|---|---|
| 他のアプリの上に表示（`SYSTEM_ALERT_WINDOW`） | バーを他のアプリの上に出すため |
| フォアグラウンドサービス（`FOREGROUND_SERVICE`・`FOREGROUND_SERVICE_SPECIAL_USE`） | バーを出し続けるため |
| 通知（`POST_NOTIFICATIONS`） | 常駐の通知（停止・今だけ解除）のため |
| バイブレーション（`VIBRATE`） | 選んでいる物が替わった時・バーを掴んだ時の振動 |
| 起動時の開始（`RECEIVE_BOOT_COMPLETED`） | 再起動・更新のあと、動かしていたバーを戻すため |
| 電池の最適化の除外の依頼（`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`） | バーが止められないよう、最適化から外すことをお願いするため |
| アプリの一覧（`QUERY_ALL_PACKAGES`・`com.android.permission.GET_INSTALLED_APPS`） | バーに置けるアプリを並べるため。後者は一部の端末だけにある権限です |
| 身体活動（`ACTIVITY_RECOGNITION`。Android 8〜9 は `com.google.android.gms.permission.ACTIVITY_RECOGNITION`） | 運転中のロックだけに使います。ロックを ON にした時に求めます |
| インターネット（`INTERNET`） | 更新の確認だけ（この GitHub のリリースを読み、新しい APK を落とす）。HTTPS・GitHub だけ |
| アプリのインストール（`REQUEST_INSTALL_PACKAGES`） | 落とした更新を Android のインストーラーに渡すため。初回に Android が許可を求めます |
| システム設定の変更（`WRITE_SETTINGS`） | 明るさのスイッチだけに使います（画面の明るさと自動調整）。スイッチを初めて使う時に許可を求めます |

全部で 14 件です。TraceDock はデータを集めません。通信は更新の確認だけで、あなたや端末についての情報は送りません。設定で自動の確認を OFF にすると自動では確かめず、自分で「今すぐ確かめる」や、見つかった新しい版の「入れる」を押した時だけつなぎます。

### 既知の制限

- TraceDock のアプリからホームの画面へ戻ると、Android が画面の切り替えを終えた時にバーが戻ります。ジェスチャで戻る時は、この切り替えに 1 秒ほどかかることがあります
- この版に当てはまる制限は、[CHANGELOG.md](https://github.com/{{REPO}}/blob/v{{VERSION}}/CHANGELOG.md) の「Known limitations」と README にも載せています

### ライセンス

MIT ライセンスです。APK に含まれる他のソフトウェア：[THIRD-PARTY-NOTICES.md](https://github.com/{{REPO}}/blob/v{{VERSION}}/THIRD-PARTY-NOTICES.md)。無保証です。スマホの操作は安全な場所でだけ行ってください。TraceDock はどの配達の会社とも関係がありません。
