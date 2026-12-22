<div align="center">
  <img src="screenshots/icon.svg" alt="ImageGrab icon" width="96" height="96" />
  <h1>ImageGrab</h1>
  <p>A native Android image and multi-page gallery extractor built with Kotlin and Jetpack Compose.</p>

  <p>
    <a href="https://github.com/amirgamet1144-arch/ImageGrab/releases/latest">
      <img src="https://img.shields.io/github/v/release/amirgamet1144-arch/ImageGrab?style=flat-square" alt="Latest release" />
    </a>
    <a href="https://github.com/amirgamet1144-arch/ImageGrab/actions/workflows/build-apk.yml">
      <img src="https://img.shields.io/github/actions/workflow/status/amirgamet1144-arch/ImageGrab/build-apk.yml?style=flat-square&label=build" alt="Build status" />
    </a>
    <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 7.0+" />
    <a href="LICENSE">
      <img src="https://img.shields.io/github/license/amirgamet1144-arch/ImageGrab?style=flat-square" alt="MIT license" />
    </a>
  </p>

  <p>
    <a href="https://github.com/amirgamet1144-arch/ImageGrab/releases/latest"><strong>Download Latest APK</strong></a>
    &nbsp;&bull;&nbsp;
    <a href="https://github.com/amirgamet1144-arch/ImageGrab/issues/new">Report a Bug</a>
  </p>
</div>

---

## Screenshots

<table align="center">
  <tr>
    <td align="center"><img src="screenshots/01-home.jpg" alt="Home screen" width="220" /></td>
    <td align="center"><img src="screenshots/02-settings.jpg" alt="Settings hub" width="220" /></td>
    <td align="center"><img src="screenshots/03-deep-scan.jpg" alt="Deep Gallery Scan settings" width="220" /></td>
  </tr>
  <tr>
    <td align="center"><sub>Home</sub></td>
    <td align="center"><sub>Settings</sub></td>
    <td align="center"><sub>Deep Scan</sub></td>
  </tr>
</table>

## Features

- **Deep Gallery Scan & Pagination**: Follows linked gallery items across pages with configurable workers, timeouts, polite delays, and an unlimited link mode.
- **Original Resolver & JS Fallback**: Strips common thumbnail suffixes/resize params and optionally renders SPA/JavaScript pages off-screen via WebView when static HTML falls short.
- **Built-in Mini Browser & Cookies**: Browse authenticated pages inside the app, then view, copy, import, or clear per-domain cookies directly from Settings.
- **Resilient Batch Downloads**: Foreground download service with automatic HTTP/1.1 `Connection: close` fallback for connection-reset errors, configurable retries, and original or sequential naming templates.
- **Per-Gallery Overrides & Diagnostics**: Inline banners call out exactly which limit or network rule affected a scan and let you tune a single gallery without changing global defaults.
- **Multi-URL Queue & Smart Profiles**: Queue several URLs with folder/naming rules, monitor progress from a floating live bar, and auto-apply saved site presets per domain.
- **Material You & Bilingual UI**: Expressive, Minimalist, and true `#000000` OLED styles, dynamic colors or curated palettes, and automatic English (LTR) / Persian (RTL) localization.
- **In-App GitHub Updater**: Manual release checks inside **About & Updates** using numeric segment-by-segment version comparison.

## Installation

1. Open the [latest release page](https://github.com/amirgamet1144-arch/ImageGrab/releases/latest) and download `ImageGrab-vX.Y.Z.apk`.
   - The APK is a universal build supporting `arm64-v8a` and `armeabi-v7a` devices running **Android 7.0 (API 24)** or higher.
2. Tap the downloaded APK to install it. If prompted, allow installation from unknown sources for your browser or file manager.
3. For large background batches, exempt ImageGrab from battery optimizations using the banner at the top of **Settings**.

<details>
<summary><strong>Building locally</strong></summary>

Requires JDK 17 and an Android SDK matching `compileSdk = 37`.

```bash
git clone https://github.com/amirgamet1144-arch/ImageGrab.git
cd ImageGrab
./gradlew :app:assembleDebug
```

Run the local unit tests (including release version comparison checks):

```bash
./gradlew :app:testDebugUnitTest
```

Local builds default to `versionName = 1.0.0` and `versionCode = 1`. Override them via Gradle properties if needed:

```bash
./gradlew :app:assembleDebug -PversionName=v1.1.0 -PversionCode=2
```

</details>

<details>
<summary><strong>Release workflow</strong></summary>

GitHub Actions (`.github/workflows/build-apk.yml`) builds every push to `main` and publishes a versioned APK whenever a lowercase `v*` tag is pushed:

```bash
git tag v1.1.0
git push origin v1.1.0
```

Tag builds pass `-PversionName="${GITHUB_REF_NAME}"` and `-PversionCode="${GITHUB_RUN_NUMBER}"`, rename the output to `ImageGrab-v1.1.0.apk`, and attach it directly to the GitHub Release. **About & Updates** reads `BuildConfig.VERSION_NAME`, so the app version always matches the release tag without the leading `v`.

</details>

## License

Licensed under the [MIT License](LICENSE).
