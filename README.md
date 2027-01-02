<p align="center">
  <img src="patches-bundle.png" width="180" alt="wk-morphe">
</p>

# 👋🧩 wk-morphe

<p align="center">
  <a href="https://github.com/whizzzkid/morphe/releases"><img src="https://img.shields.io/github/v/release/whizzzkid/morphe?include_prereleases&style=for-the-badge" alt="Latest Release"></a>
  <a href="https://github.com/whizzzkid/morphe/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/whizzzkid/morphe/ci.yml?style=for-the-badge&label=CI" alt="CI Status"></a>
  <a href="https://github.com/whizzzkid/morphe/actions/workflows/release.yml"><img src="https://img.shields.io/github/actions/workflow/status/whizzzkid/morphe/release.yml?branch=dev&style=for-the-badge&label=Release" alt="Release Status"></a>
  <a href="https://github.com/whizzzkid/morphe/blob/main/LICENSE"><img src="https://img.shields.io/github/license/whizzzkid/morphe?style=for-the-badge" alt="License"></a>
  <a href="https://github.com/whizzzkid/morphe/stargazers"><img src="https://img.shields.io/github/stars/whizzzkid/morphe?style=for-the-badge" alt="GitHub Stars"></a>
  <a href="https://github.com/whizzzkid/morphe/issues"><img src="https://img.shields.io/github/issues/whizzzkid/morphe?style=for-the-badge" alt="GitHub Issues"></a>
</p>

Custom Android app patches compatible with [Morphe](https://github.com/MorpheApp).

## ❓ About

Personal collection of patches for Android apps I use, built on top of the Morphe patcher toolchain.

### 📲 How to use these patches

Click the button below, or manually add this repository URL as a patch source in Morphe Manager:
<https://github.com/whizzzkid/morphe>

<a href="https://morphe.software/add-source?github=whizzzkid/morphe">
  <img src=".github/assets/add-to-morphe.svg" alt="Add to Morphe" height="48">
</a>

## 🩹 Patches list

<!-- PATCHES_START -->
> **[v1.0.0-dev.11](https://github.com/whizzzkid/morphe/releases/tag/v1.0.0-dev.11)**&nbsp;&nbsp;&middot;&nbsp;&nbsp;`dev`&nbsp;&nbsp;&middot;&nbsp;&nbsp;**32 patches** across **5 apps**&nbsp;&nbsp;&middot;&nbsp;&nbsp;[Full details](PATCHES.md)

| # | App | Patches | Version | Package |
|---|---|---|---|---|
| 1 | [**Brick Blast - Ball Breaker**](PATCHES.md#brick-blast---ball-breaker-comeasybrainbrickballsblast) | 7 | `1.11.0` | [`com.easybrain.brick.balls.blast`](https://play.google.com/store/apps/details?id=com.easybrain.brick.balls.blast) |
| 2 | [**HouseSigma**](PATCHES.md#housesigma-comhousesigmaandroid) | 6 | `7.44.0` | [`com.housesigma.android`](https://play.google.com/store/apps/details?id=com.housesigma.android) |
| 3 | [**Shoppers Drug Mart**](PATCHES.md#shoppers-drug-mart-comloblawshoppersdrugmart) | 6 | `26.10.23` | [`com.loblaw.shoppersdrugmart`](https://play.google.com/store/apps/details?id=com.loblaw.shoppersdrugmart) |
| 4 | [**VeSync**](PATCHES.md#vesync-cometekcityvesyncplatform) | 6 | `6.0.30` | [`com.etekcity.vesyncplatform`](https://play.google.com/store/apps/details?id=com.etekcity.vesyncplatform) |
| 5 | [**Wayfair**](PATCHES.md#wayfair-comwayfairwayfair) | 7 | `7.49.6` | [`com.wayfair.wayfair`](https://play.google.com/store/apps/details?id=com.wayfair.wayfair) |
<!-- PATCHES_END -->

## 🧑‍💻 Development

### 🛠️ Building locally

- Run `./gradlew :patches:buildAndroid` to compile the patches bundle and verify Android API compatibility.
- The built `.mpp` bundle is written to `patches/build/libs/patches-*.mpp`.
- Apply the bundle locally using [Morphe Desktop](https://github.com/MorpheApp/morphe-desktop) like any other patch
  bundle.

### 🚀 Release workflow

- **Make all changes against the `dev` branch.**
- Use [Conventional Commits](https://www.conventionalcommits.org/):
  - `feat: ...` — triggers a minor pre-release on `dev`
  - `fix: ...` — triggers a patch pre-release on `dev`
  - `chore: ...` — does not trigger a release
- Enable `pre-release` in Morphe Manager patch sources to test `dev` releases.
- When `dev` is ready for a stable release, merge `dev` into `main` (merge commit only; do not squash).
- Releases are automated by [release.yml](.github/workflows/release.yml) and [.releaserc](.releaserc). Do not manually
  edit or commit generated files (`patches-list.json`, `patches-bundle.json`, `PATCHES.md`, `CHANGELOG.md`).

### 📚 Documentation & references

- [Morphe Development Setup](https://github.com/MorpheApp/morphe-documentation/blob/main/docs/morphe-development/README.md)
- [Morphe Patcher Documentation](https://github.com/MorpheApp/morphe-patcher/blob/main/docs/1_patcher_intro.md)
- [Issue Tracker](https://github.com/whizzzkid/morphe/issues)
- [Project Name & License Notice](NOTICE)

## 📜 License

wk-morphe is licensed under the [GNU General Public License v3.0](LICENSE).
