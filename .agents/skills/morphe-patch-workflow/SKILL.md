---
name: morphe-patch-workflow
description: End-to-end authoring, boot-safety, verification, and PR workflow for adding or updating Morphe patches in wk-morphe. Always run morphe-patch-viability first.
---

# 🧩 Morphe Patch Authoring Workflow

Follow this workflow whenever adding a new app target, extending shared patches, or fixing a patch in `wk-morphe`.

```mermaid
flowchart TD
    A[🔍 Run morphe-patch-viability] -->|No-Go| B[🛑 Stop & report blocker]
    A -->|Go / Caution| C[♻️ Reuse common patches via SUPPORTED_APPS]
    C --> D[🛡️ Apply boot-safety invariants]
    D --> E[🧪 Run Gradle build + API 26 + README dry-run]
    E --> F[🚀 Open PR to dev & test CI .mpp artifact]
```

## 1️⃣ Mandatory Pre-Check

Invoke `morphe-patch-viability` **first**. Do not edit Kotlin source files or `Constants.kt` until the target app
passes anti-tamper screening and SDK inventory.

## 2️⃣ Reuse Shared Patches First

All reusable patches live under `patches/src/main/kotlin/dev/whizzzkid/patches/common/`:

- `common/ads/RemoveAdsPatch.kt` — ad permissions, ad `<activity>` stripping, banner/bid suppression, readiness `false`
- `common/tracking/DisableTrackingPatch.kt` — attribution/analytics SDKs, opt-out `<meta-data>`, UMP/CMP consent bypass
- `common/telemetry/DisableTelemetryPatch.kt` — Crashlytics, Firebase Performance, and Sessions suppression
- `common/clone/ChangePackageNamePatch.kt` — opt-in (`default = false`) package & launcher name cloning

To onboard a new viable app:
1. Add a `COMPATIBILITY_<APP>` entry to `patches/src/main/kotlin/dev/whizzzkid/patches/shared/Constants.kt`.
2. Append it to `SUPPORTED_APPS`.
3. Add any newly discovered ad/analytics/telemetry SDK package prefixes to the existing lists in `common/`.
4. Only create an app-specific subpackage (`dev.whizzzkid.patches.<app>`) for genuinely app-specific fingerprints.

## 3️⃣ Boot-Safety Invariants

> ⚠️ **Important:** Every rule below came from real on-device boot hangs or startup crashes. Do not violate them.

- **Never strip `<provider>` elements** from `AndroidManifest.xml`. ContentProviders such as `FirebaseInitProvider`,
  `MobileAdsInitProvider`, and `AppLovinInitProvider` initialize SDK singletons during `Application.onCreate()`;
  removing them causes startup exceptions or splash-screen hangs.
- **Never neutralize awaited startup callbacks:**
  - Do not short-circuit `InstallReferrerClient.startConnection`, `AdvertisingIdClient.getAdvertisingIdInfo`,
    `onCreate`/`onResume`/`onPause`, or fullscreen ad `load*`/`show*` methods whose callbacks are awaited on boot.
  - Stick to fire-and-forget event/upload methods, non-blocking banner calls, and boolean readiness getters (`false`).
- **Never set `com.facebook.sdk.AutoInitEnabled=false`** on apps bundling Facebook Login — doing so throws
  `FacebookSdkNotInitializedException` on startup. Use `AutoLogAppEventsEnabled=false` and
  `AdvertiserIDCollectionEnabled=false` instead.
- **Always expand relative manifest class names** (`android:name=".Foo"`, `android:targetActivity=".Bar"`) before
  changing `<manifest package>` in cloning patches.
- **Keep Android API 26 compatibility:** `:patches:checkAndroidApi` (AnimalSniffer) fails the build on non-API-26 JDK
  calls.

## 4️⃣ Local Verification

Run the full verification suite before committing:

```bash
./gradlew :patches:buildAndroid :patches:check :patches:generatePatchesList --no-daemon
cp README.md /tmp/README.verify.md
python3 .github/scripts/generate_patches_readme.py \
  whizzzkid/morphe dev patches-list.json /tmp/README.verify.md /tmp/PATCHES.verify.md
rm -f /tmp/README.verify.md /tmp/PATCHES.verify.md
git checkout -- patches-list.json
```

> 📌 **Note:** Never commit generated files (`patches-list.json`, `patches-bundle.json`, `PATCHES.md`, `CHANGELOG.md`).
> `release.yml` updates them automatically on release.

## 5️⃣ Branching, Commits & PR Testing

- Base all feature/fix PRs on **`dev`** (never push directly to `main`).
- Use Conventional Commits:
  - `feat:` — minor pre-release on `dev`
  - `fix:` — patch pre-release on `dev`
  - `chore:` — no release triggered
- Download the `patches-bundle` `.mpp` artifact from the PR's **CI** check run to smoke-test on-device before merging.
- After merging to `dev`, `release.yml` publishes `vX.Y.Z-dev.N` and `open_pull_request.yml` opens the `dev` -> `main`
  promotion PR (merge via regular merge commit, never squash).
