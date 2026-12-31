<div align="center">
  <img src="screenshots/banner.svg" alt="ImageGrab — Multi-page gallery extractor and batch downloader for Android" width="100%" />

  <br /><br />

  <p>
    <a href="https://github.com/Fluttershy110/ImageGrab/releases/latest">
      <img src="https://img.shields.io/badge/DOWNLOAD%20APK-v1.2.0-5CE1D8?style=for-the-badge&logo=android&logoColor=003535&labelColor=0D2324" alt="Download APK" />
    </a>
    <a href="#build">
      <img src="https://img.shields.io/badge/BUILD%20FROM%20SOURCE-GRADLE-7BD8C2?style=for-the-badge&logo=gradle&logoColor=003535&labelColor=0D2324" alt="Build from source" />
    </a>
  </p>

  <p>
    <a href="https://github.com/Fluttershy110/ImageGrab/releases/latest">
      <img src="https://img.shields.io/github/v/release/Fluttershy110/ImageGrab?style=flat-square&color=26B3A9&label=version" alt="Latest version" />
    </a>
    <a href="https://github.com/Fluttershy110/ImageGrab/actions/workflows/build-apk.yml">
      <img src="https://img.shields.io/github/actions/workflow/status/Fluttershy110/ImageGrab/build-apk.yml?style=flat-square&label=build" alt="Build status" />
    </a>
    <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 7.0+" />
    <a href="LICENSE">
      <img src="https://img.shields.io/github/license/Fluttershy110/ImageGrab?style=flat-square&color=1E5656" alt="MIT license" />
    </a>
  </p>

  <p>
    <a href="#whats-new">What's new</a> &middot;
    <a href="#screenshots">Screenshots</a> &middot;
    <a href="#install">Install</a> &middot;
    <a href="#features">Features</a> &middot;
    <a href="#build">Build</a>
  </p>
</div>

ImageGrab runs entirely on-device with no accounts, analytics, or backend servers. Files save directly to your chosen folder, and protected pages can be opened once in the built-in Mini Browser to sync session cookies before scanning.

<a id="whats-new"></a>
## What's New in v1.2.0

- **Magic-byte validation & extension correction**: Inspects downloaded file headers (`JPEG`, `PNG`, `GIF`, `WebP`, `AVIF`, `HEIC`, `BMP`, `TIFF`, `ICO`, `SVG`), rejects HTML/JSON/text error responses, and fixes mismatched extensions automatically (for example, WebP or AVIF served from a `.jpg` URL).
- **Streaming downloads & OOM-safe processing**: Streams files directly to disk in 32 KB chunks with atomic `IS_PENDING` MediaStore writes (cleaned up on failure or cancellation), streams ZIP entries via `PushbackInputStream`, and uses power-of-2 `inSampleSize` decoding with fallback to the original file if resizing runs out of memory.
- **Better gallery extraction**: Upgrades tiny LQIP/blurred placeholders when higher-resolution candidates exist and reads `<picture><source srcset>` entries properly.
- **SVG support, site recipes & UI polish**: Adds Coil SVG decoding, importable site recipes, Netscape cookie import/export helpers, filename template formatting, Liquid Glass / floating capsule navigation bar, custom theme studio, and adjusted bottom padding in Settings.
- **Version 1.2.0**: Default Gradle `versionName` is now `1.2.0` (`versionCode = 1`). This is the final planned release.

<a id="screenshots"></a>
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

<p align="center">
  <img src="screenshots/demo.webp" alt="ImageGrab demo" width="260" />
</p>

<a id="install"></a>
## Install

1. Download `ImageGrab-v1.2.0.apk` from the [latest release page](https://github.com/Fluttershy110/ImageGrab/releases/latest).
   - Universal APK for `arm64-v8a` and `armeabi-v7a` devices on **Android 7.0 (API 24)** or newer.
2. Open the APK to install. If prompted, allow installs from unknown sources for your browser or file manager.
3. For large background batches, exempt ImageGrab from battery optimization using the banner at the top of **Settings**.

<a id="features"></a>
## Features

- **Deep Gallery Scan & Pagination**: Follows linked gallery items across pages with configurable workers, timeouts, polite delays, checkpoints, and an optional unlimited link mode.
- **Original Resolver & JS Fallback**: Strips common thumbnail suffixes/resize params and falls back to an offscreen WebView when static HTML misses dynamically rendered images.
- **Built-in Mini Browser & Cookie Manager**: Load authenticated or protected pages inside the app, sync session cookies and `User-Agent`, and inspect, copy, import, or clear per-domain cookies from Settings.
- **Batch Downloads & ZIP Export**: Foreground download service with HTTP/1.1 `Connection: close` fallback, multi-strategy retries, original or sequential naming templates, and streaming ZIP export.
- **Multi-URL Queue & Site Profiles**: Queue multiple URLs with combined or per-URL folders, track progress from the live status bar, and apply saved presets per domain.
- **Manual Proxy Routing**: Optional global or per-domain HTTP/SOCKS5 proxy configuration.
- **Material You & Bilingual UI**: Expressive, Minimalist, and true `#000000` OLED styles, dynamic colors or curated palettes, and full English (LTR) / Persian (RTL) localization.
- **In-App GitHub Updater**: Checks `Fluttershy110/ImageGrab` releases manually from **About & Updates** using numeric version comparison.

<a id="build"></a>
## Build

<details>
<summary><strong>Building from source</strong></summary>

Requires JDK 17 and an Android SDK matching `compileSdk = 37`.

```bash
git clone https://github.com/Fluttershy110/ImageGrab.git
cd ImageGrab
./gradlew :app:assembleDebug
```

Run local JVM unit tests:

```bash
./gradlew :app:testDebugUnitTest
```

Local builds default to `versionName = 1.2.0` and `versionCode = 1`. Override via Gradle properties if needed:

```bash
./gradlew :app:assembleDebug -PversionName=v1.2.0 -PversionCode=2
```

</details>

<details>
<summary><strong>Release workflow</strong></summary>

GitHub Actions (`.github/workflows/build-apk.yml`) builds every push to `main` and publishes a versioned APK whenever a lowercase `v*` tag is pushed:

```bash
git tag v1.2.0
git push origin v1.2.0
```

Tag builds pass `-PversionName="${GITHUB_REF_NAME}"` and `-PversionCode="${GITHUB_RUN_NUMBER}"`, name the artifact `ImageGrab-v1.2.0.apk`, and attach it to the GitHub Release.

</details>

## License

Licensed under the [MIT License](LICENSE).
