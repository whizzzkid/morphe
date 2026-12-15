# 👋🧩 wk-morphe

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

<!-- Do not modify this section by hand. The patch list is generated when release.yml creates a new release.

     This section shows one row for each app. The details of each patch are in PATCHES.md,
     which is generated at the same time.

     If you wish to manually keep this list updated then remove the PATCHES_START and PATCHES_END
     comment blocks entirely. -->

### Pending first release

A list of patches will automatically appear here after the first release is created by
[release.yml](.github/workflows/release.yml).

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
