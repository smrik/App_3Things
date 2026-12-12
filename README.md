# 3 Things

Choose up to three priorities for a day. Start with one. The Android planner works offline without an account.

[Project docs](docs/index.md) · [Install and run](docs/getting-started.md) · [Roadmap](PLAN.md) · [Design](design/DESIGN.md#android-today-decision-log)

## Open the live docs

With Node.js 22 or 24 and npm installed, open the launcher in a local checkout. Use [Windows](docs/launch/Open%20Docs.cmd) or [macOS and Linux](docs/launch/Open%20Docs.command). From a terminal, run `node docs/launch/open-docs.mjs`.

The first run installs VitePress inside `docs/`. Keep the terminal open for live updates. Press Ctrl+C to stop the server. [Build the site](docs/writing.md#run-the-docs).

<!-- #region android -->
## Install or update with Obtainium

Install [Obtainium](https://github.com/ImranR98/Obtainium/releases), choose **Add app**, and enter
`https://github.com/smrik/App_3Things`. The repository is public and does not require a GitHub token.
Install the signed APK from the [latest release](https://github.com/smrik/App_3Things/releases/latest)
through Obtainium. Keep the existing app installed to preserve its local data. In-place updates
require the same package and signing certificate.

## Configure release signing

If 3 Things is already installed on your phone, use the keystore that signed that APK. Confirm its
certificate with `apksigner verify --print-certs existing.apk` before publishing. If no installations
need in-place updates, create and securely back up a dedicated release keystore for 3 Things.

In **Settings → Secrets and variables → Actions**, add these repository secrets.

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

A push to `main` or a manual Build run on `main` can publish the signed APK and `SHA256SUMS`
after host and device tests. The version code is the first-parent commit count plus one. Keep
`main` history forward-only and follow the [release checks](docs/project/workflow.md#ship).

<!-- #endregion android -->

## Visual design

The daily board starts in Stark Light. The sun or moon button in the date rail switches themes and remembers the choice. Three numbered priorities share one card. The bottom rail holds Inbox on the left and quick capture on the right. [Design system and Today decision log](design/DESIGN.md#android-today-decision-log)
