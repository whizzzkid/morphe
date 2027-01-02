---
name: morphe-patch-viability
description: Pre-patch viability and risk assessment gate for Android apps in wk-morphe. Run this BEFORE writing any new app patch to screen for anti-tamper shields (LIAPP, Pairip, AppSealing, DexGuard), server-side enforcement, SDK/tracker inventory, and reuse potential.
---

# 🔍 Morphe Patch Viability Assessment

Run this skill **before** writing or modifying any patch for a new Android app in `wk-morphe`. Never write patch code
until the target passes the viability gate below.

```mermaid
flowchart TD
    A[🎯 Target app & version] --> B[📦 Phase 1: Metadata & APK type]
    B --> C[🛡️ Phase 2: Anti-tamper & packer screen]
    C -->|Native shield detected| D[❌ NO-GO: Recommend DNS/network blocking]
    C -->|Clean or standard APK| E[🔒 Phase 3: Client vs. server check]
    E -->|Paid/server-enforced feature| F[⚠️ Scope out server-gated asks]
    E -->|Client-side ads/tracking/telemetry| G[🔎 Phase 4: Exodus & SDK inventory]
    F --> G
    G --> H[📊 Phase 5: Viability scorecard & Go/No-Go]
```

## 📦 Phase 1: Metadata & Distribution Check

Collect and verify the exact app metadata before touching `Constants.kt`:

1. **Package name & version:** Confirm exact Android `packageName` and target `version` (e.g., `1.11.0`).
2. **Distribution format (`ApkFileType`):** Check APKMirror or Uptodown to determine whether the release is `APK`,
   `APKM`, or `XAPK`. Mismatched `apkFileType` breaks Morphe Manager's download redirect.
3. **Minimum SDK & launcher name:** Note `minSdk` (especially if `retainOriginalV2Signature()` might be needed, which
   requires `minSdk >= 28`) and the launcher display name + primary icon hex color (`appIconColor`).

## 🛡️ Phase 2: Anti-Tamper & Packer Screening (Hard Stop Gate)

> ⚠️ **Warning:** Never skip this phase. Patching an app protected by a commercial native anti-tamper shield wastes
> build/release cycles and produces unrunnable APKs.

Check **both** public signals and (when an APK/XAPK is available locally) binary artifacts:

### Public signals (always run)

- Search the Play Store description and recent reviews for phrases such as:
  - *"Rooted devices cannot access..."*
  - *"Please only download from Google Play"*
  - Mentions of `LIAPP`, `AppSealing`, `Pairip`, `DexGuard`, or *"tampered app"* alerts.
- Search web/GitHub for `<packageName> pairip OR liapp OR appsealing OR dexguard OR revanced OR morphe`.

### Local APK/XAPK inspection (when the binary is provided)

Extract the base APK (`unzip -l`) and check for known native protectors:

| Protector | Tell-tale artifacts in APK / `AndroidManifest.xml` | Viability |
|---|---|---|
| **LIAPP** | `libliapp*.so`, `assets/LIAPP*`, `LIAPP ALERT` strings | ❌ **No-Go** |
| **AppSealing** | `libcovault*.so`, `assets/sealed*`, `appsealing` classes | ❌ **No-Go** |
| **Google Pairip** | `libpairipcore.so`, `com.pairip.*` application wrapper | ❌ **No-Go** (unless stripped externally) |
| **DexGuard / Promon / Arxan** | Obfuscated tamper-check native libs + manifest hash checks | ❌ **No-Go** |
| **Simple signature check only** | Reads APK cert in Java/JNI without manifest/DEX hashing | ⚠️ **Caution** (`retainOriginalV1/V2Signature`) |

If a native anti-tamper shield is confirmed:
- **STOP immediately** — do not add the app to `Constants.kt` or author patches.
- Report the exact blocker to the user and recommend network-layer alternatives (Android **Private DNS** via
  NextDNS/AdGuard DNS, or **RethinkDNS**) that block ad/tracker domains without modifying the APK.

## 🔒 Phase 3: Client-Side vs. Server-Side Feature Check

Classify every requested capability before scoping patches:

- ✅ **Viable (client-side):** Ad SDK display/bidding, analytics/attribution uploads, crash/performance telemetry,
  UMP/CMP consent banners, side-by-side package cloning.
- ❌ **Not viable / out of scope:** Paid currency/token bypasses, server-validated subscriptions, paywalled API
  entitlements, or DRM/anti-tamper bypasses. Flag these up front so expectations are clear before implementation.

## 🔎 Phase 4: Tracker, Ad & Telemetry Inventory

Query Exodus Privacy's public report to enumerate bundled SDKs and permissions:

```bash
curl -sL --max-time 10 "https://reports.exodus-privacy.eu.org/en/reports/<packageName>/latest/" \
  | grep -oE '(Version [^<]+|class="link black"[^>]*>[^<]+|android\.permission\.[A-Z0-9_]+|com\.google\.android\.gms\.permission\.[A-Z0-9_]+)' \
  | sort -u
```

Check specifically for:
- **Ad & mediation SDKs:** Compare against `AD_SDK_PACKAGES` in `common/ads/RemoveAdsPatch.kt`.
- **Analytics & attribution SDKs:** Compare against `TRACKING_SDK_PACKAGES` in
  `common/tracking/DisableTrackingPatch.kt`.
- **Crash/telemetry SDKs:** Compare against `TELEMETRY_SDK_PACKAGES` in `common/telemetry/DisableTelemetryPatch.kt`.
- **Auth/Login SDKs (critical boot-safety check):** Note if the app bundles **Facebook Login**, **Google Sign-In**,
  or **Install Referrer** so startup-critical providers and initialization hooks are preserved.

## 📊 Phase 5: Viability Scorecard & Decision Gate

Present this concise scorecard to the user before writing code:

| Check | Finding | Verdict |
|---|---|---|
| Anti-tamper / packer | None detected / `<protector>` | Go / No-Go |
| Requested features | Client-side SDKs / Server-enforced | Go / Scoped |
| APK binary available | Yes (exact fingerprints) / No (SDK-level only) | Go / Caution |
| Shared patch reuse | Covered by `SUPPORTED_APPS` / Needs new SDK prefixes | Reuse / Extend |

- **Go:** Proceed to the `morphe-patch-workflow` skill.
- **Caution (no local APK):** Clearly note that patches are SDK-level until tested on-device or inspected with the APK.
- **No-Go:** Stop, explain the blocker, and suggest network-layer alternatives.
