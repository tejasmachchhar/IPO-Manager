# Release Checklist — IPO Manager

Distribution is via **GitHub Releases** (signed release APK + SHA-256 checksum
+ release notes). There is no Play Store pipeline.

## 1. Release identity

| Item | Value |
|---|---|
| Version | `1.0.0` (`versionCode = 1`, `versionName = "1.0.0"` in `app/build.gradle.kts`) |
| Package | `com.ipomanager.app` |
| Min / target SDK | 26 (Android 8.0) / 35 |
| Tag format | `vX.Y.Z` (current: `v1.0.0`) |
| Release assets | `IPO-Manager-X.Y.Z.apk`, `SHA256SUMS.txt` |
| Release URL | https://github.com/tejasmachchhar/IPO-Manager/releases/tag/v1.0.0 |

## 2. Signing

The release keystore is **never committed**. It is kept outside the repository
on the maintainer host:

- Keystore: `/root/keystores/ipo-manager-release.jks` (PKCS12, RSA 2048, alias
  `ipomanager`, validity 10000 days)
- Credentials file: `/root/keystores/ipo-manager-release-credentials.txt`
  (`key=value`, `chmod 600`)

`keystore.properties` in the project root is gitignored and only read by
`app/build.gradle.kts` when it exists. Without it, `assembleRelease` produces an
unsigned APK; `assembleDebug` is unaffected.

GitHub Actions secrets (Settings → Secrets and variables → Actions):

| Secret | Content |
|---|---|
| `KEYSTORE_BASE64` | `base64 -w0 /root/keystores/ipo-manager-release.jks` |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | `ipomanager` |
| `KEY_PASSWORD` | Key password |

Back up the keystore and credentials somewhere safe outside the repo. Losing
them means future releases cannot upgrade existing installs (Android requires
the same signing key for updates).

### Local signed release build

Create `/root/projects/IPO-Manager/keystore.properties` (mode 600, never commit):

```properties
storeFile=/root/keystores/ipo-manager-release.jks
storePassword=<keystore password>
keyAlias=ipomanager
keyPassword=<key password>
```

Then:

```bash
./gradlew :app:lintRelease :app:assembleRelease --console=plain --no-daemon
BUILD_TOOLS="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"
"$BUILD_TOOLS/apksigner" verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
"$BUILD_TOOLS/zipalign" -c 4 app/build/outputs/apk/release/app-release.apk
```

Release build settings: `isMinifyEnabled = true` (R8), `isShrinkResources = true`,
`proguard-rules.pro` keeps the Application/Worker classes and enum values,
`isDebuggable = false`.

## 3. CI pipeline (`.github/workflows/android.yml`)

Runs on push to `master`, pull requests, `v*` tags and `workflow_dispatch`:

| Job | When | Steps |
|---|---|---|
| **Unit tests, lint & debug build** | always | `testDebugUnitTest`, `lintDebug`, `assembleDebug`, upload reports |
| **Instrumented & Compose UI tests (emulator)** | always | API 35 `google_apis` x86_64 Pixel 6 emulator: `connectedDebugAndroidTest` (11 runtime tests + 3 `CoreFlowUiTest` Compose UI tests) |
| **Signed release APK, smoke test & GitHub Release** | `master` push and `v*` tags (needs both jobs above) | write signing config from secrets, `lintRelease`, `assembleRelease`, `apksigner verify`, `zipalign -c 4`, SHA-256, emulator smoke test of the signed APK (`scripts/smoke_release_apk.sh`), upload `release-apk` artifact; **publish GitHub Release only for `v*` tags** |

A `master` push therefore dry-runs the exact signed release build and smoke
test without creating a release. A tag push builds, smoke tests and publishes
the release in one run.

## 4. Cutting a release

1. Ensure `master` CI is green (all three jobs, including the signed release
   smoke test).
2. Bump `versionCode` / `versionName` in `app/build.gradle.kts` and update
   `CHANGELOG.md`, `README.md`, `IMPLEMENTATION_STATUS.md`, `TEST_REPORT.md`.
   Commit and push; wait for CI to pass.
3. Tag and push:

   ```bash
   git tag -a v1.0.0 -m "IPO Manager 1.0.0"
   git push origin v1.0.0
   ```

4. Watch the tag run to completion:

   ```bash
   gh run list --workflow=android.yml --limit=3
   gh run watch <run-id> --exit-status
   ```

5. Verify the GitHub Release and assets:

   ```bash
   gh release view v1.0.0
   gh release download v1.0.0 -p 'IPO-Manager-*.apk' -p 'SHA256SUMS.txt' -D /tmp/ipo-release
   cd /tmp/ipo-release && sha256sum -c SHA256SUMS.txt
   ```

6. If a tag run fails before publishing, fix on `master`, verify CI, then delete
   and recreate the tag:

   ```bash
   git push origin :refs/tags/v1.0.0
   git tag -d v1.0.0
   # after fix is green on master:
   git tag -a v1.0.0 -m "IPO Manager 1.0.0"
   git push origin v1.0.0
   ```

   If a release was already published and must be replaced:

   ```bash
   gh release delete v1.0.0 --yes
   ```

## 5. Verify a downloaded APK on a device

- Install: `adb install -r IPO-Manager-1.0.0.apk`
- Check checksum: `sha256sum IPO-Manager-1.0.0.apk` matches `SHA256SUMS.txt`.
- Signature: `apksigner verify --print-certs IPO-Manager-1.0.0.apk` shows the
  release certificate (V2 scheme; certificate SHA-256 digest
  `a6e528dc459b1d5578046e4e46198d4c7882ce8656269440c4e9709092e8bc28`).

### Debug → release install caveat

The debug APK is signed with the Android debug key and the release APK with the
release key, so Android refuses an in-place update between them
(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). Before switching from a debug build to
the release APK:

1. Open **More → Backup & Import** and export a `.ipobak` backup if the data
   matters (uninstalling clears app data; `allowBackup="false"` and no cloud
   backup exist).
2. `adb uninstall com.ipomanager.app` (or uninstall from Android settings).
3. `adb install IPO-Manager-1.0.0.apk` and restore the `.ipobak` file if needed.

## 6. Manual device smoke checklist (NOT YET EXECUTED)

CI covers JVM tests, 14 emulator instrumented/Compose UI tests, and release APK
launch/home render. The following flows need a **physical device with the
installed release APK** and have **not** been executed end-to-end yet. Record
Pass/Fail and device/Android version when run; do not mark PASS in
`TEST_REPORT.md` until executed.

| # | Area | Steps | Expected | Result |
|---|---|---|---|---|
| 1 | Fresh install & launch | Install release APK, open app | Home dashboard renders, no crash, bottom nav Home/IPOs/Applications/Funds/More works | ☐ |
| 2 | Sample data | More → Settings → Load sample data | Confirmation dialog, sample ledger loads, dashboard totals and reconciliation show balanced ₹0.00 | ☐ |
| 3 | Manual backup (SAF) | More → Backup & Import → create backup → choose file via system picker | `.ipobak` written to chosen location; valid file appears in picker; success message | ☐ |
| 4 | Restore (SAF) | Change some data, restore the `.ipobak` via system picker | Validation passes, live DB replaced, activity recreates, restored data/sequences visible | ☐ |
| 5 | CSV export (SAF) | More → Backup & Import → export CSV → choose destination | CSV saved to chosen location, opens and contains headers/rows | ☐ |
| 6 | CSV import (SAF) | More → Backup & Import → import CSV → pick file → preview → Apply | Preview classifies New/Update/Warning/Error/Duplicate; errors excluded; Apply imports valid rows | ☐ |
| 7 | PDF export (SAF) | More → Reports → export PDF → choose destination | PDF saved, opens, shows selected report | ☐ |
| 8 | Scheduled backup (WorkManager + SAF) | Settings → pick scheduled backup destination via SAF, enable schedule; trigger/await a run; reboot and check persistence | Persisted URI permission retained; periodic job runs; last backup time/result updates; backup file written after reboot | ☐ |
| 9 | Offline / permissions | Inspect app info / manifest | No INTERNET permission; app fully usable in airplane mode | ☐ |

## 7. Rollback

To withdraw a release: unpublish it with `gh release edit v1.0.0 --draft`
(or delete it), and delete the git tag if needed (`git push origin
:refs/tags/v1.0.0`). Because installs cannot be downgraded easily, cut a new
patch tag (e.g. `v1.0.1`) with a fix rather than reusing `v1.0.0`.
