# 3 Things

[Development plan and cloud build commands](PLAN.md)

## Install or update with Obtainium

Install [Obtainium](https://github.com/ImranR98/Obtainium/releases), choose **Add app**, and enter
`https://github.com/smrik/App_3Things`. The repository is public and does not require a GitHub token.
Once the first signed [GitHub release](https://github.com/smrik/App_3Things/releases) appears, install
the APK through Obtainium. Later releases update in place when the package and signing certificate
match. Keep the existing app installed to preserve its local data.

## Configure release signing

If 3 Things is already installed on your phone, use the keystore that signed that APK. Confirm its
certificate with `apksigner verify --print-certs existing.apk` before publishing. If no installations
need in-place updates, create and securely back up a dedicated release keystore for 3 Things.

In **Settings → Secrets and variables → Actions**, add the following repository secrets:

| Name | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded release keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_PASSWORD` | Signing key password |
| `ANDROID_KEY_ALIAS` | Signing key alias |

Add an Actions repository variable named `ANDROID_SIGNING_CERT_SHA256` with the signing certificate's
SHA-256 digest. The variable enables publishing and lets CI reject a key that would break in-place
updates. If you have the keystore, get the digest with `keytool -list -v -keystore /path/to/keystore -alias your-alias`.
Save the certificate fingerprint separately from the private keystore. Keep the signing key and
passwords out of commits, release assets, and chat.

After merging the workflow and configuring signing, run **Actions → Build → Run workflow → main**
for the first release. Later pushes to `main` run the same workflow. It runs host and device tests,
signs the non-debuggable APK in a separate job, and publishes the APK and `SHA256SUMS`. Android
version codes use the first-parent commit count plus one. Keep `main` history forward-only and keep
the package ID and release certificate stable across releases.

## Visual design

Use [Stark Tonal Precision](design/DESIGN.md) for the Android app, widget and design mockups. On the daily board, keep the three numbered tasks, a subtle fill behind the selected date, and a centred Inbox button with a separate quick-capture action. The board starts in Stark Light. Tap DARK or LIGHT in the date header to switch the board and system bars. The app remembers the selection.
