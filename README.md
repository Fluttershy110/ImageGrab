<div align="center">
  <img src="screenshots/banner.svg" alt="ImageGrab — Multi-page gallery extractor and resilient batch downloader for Android" width="100%" />

  <br /><br />

  <p>
    <a href="https://github.com/amirgamet1144-arch/ImageGrab/releases/latest">
      <img src="https://img.shields.io/badge/DOWNLOAD%20APK-v1.1.0-5CE1D8?style=for-the-badge&logo=android&logoColor=003535&labelColor=0D2324" alt="Download APK" />
    </a>
    <a href="#build">
      <img src="https://img.shields.io/badge/BUILD%20FROM%20SOURCE-GRADLE-7BD8C2?style=for-the-badge&logo=gradle&logoColor=003535&labelColor=0D2324" alt="Build from source" />
    </a>
  </p>

  <p>
    <a href="https://github.com/amirgamet1144-arch/ImageGrab/releases/latest">
      <img src="https://img.shields.io/github/v/release/amirgamet1144-arch/ImageGrab?style=flat-square&color=26B3A9&label=version" alt="Latest version" />
    </a>
    <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 7.0+" />
    <img src="https://img.shields.io/badge/Root-Not%20required-1E5656?style=flat-square" alt="No root required" />
    <img src="https://img.shields.io/badge/Telemetry-None-1E5656?style=flat-square" alt="No telemetry" />
    <a href="LICENSE">
      <img src="https://img.shields.io/github/license/amirgamet1144-arch/ImageGrab?style=flat-square&color=1E5656" alt="MIT license" />
    </a>
  </p>

  <p><strong>No root &middot; No account &middot; No tracking &middot; Open-source &middot; Universal APK</strong></p>

  <p>
    <a href="#whats-new">What's new</a> &middot;
    <a href="#screenshots">Screenshots</a> &middot;
    <a href="#install">Install</a> &middot;
    <a href="#features">Features</a> &middot;
    <a href="#build">Build</a>
  </p>
</div>

> [!IMPORTANT]
> ImageGrab runs entirely on your device with no accounts, no analytics, and no remote servers. Downloads go directly to your chosen folder, rate-limited sites (`HTTP 429` / `Error 1015`) pause cleanly so limits are respected, and protected pages can be opened once in the built-in Mini Browser to sync session cookies before scanning.

---

<a id="whats-new"></a>
## What's New in v1.1.0

- **Multi-Strategy Tap-to-Retry**: Manual retries on failed gallery cards clear stale sockets, bypass memory/disk cache, and step through standard fetch, HTTP/1.1 `Connection: close`, no-`Referer` fallback (`403`), and preview fallback URLs while aborting immediately on `429` / `1015`.
- **Network & VPN Change Handling**: Detects OS default network or VPN switches, evicts stale connection pools automatically, and resets local cooldowns belonging to the previous network.
- **Resumable Deep Scan Checkpoints**: Pause or stop a Deep Scan mid-run (`30 / 100`) without losing discovered images, then resume cleanly from the remaining items.
- **Mini Browser Session Guidance**: Recommends opening previously failing or verification-protected domains in the Mini Browser first so flushed cookies and the exact WebView `User-Agent` carry through to crawling, thumbnails, and downloads.
- **Diagnostic Logger & Multi-Format Export**: Persistent ring-buffer log with category filters, verbose toggle, and Storage Access Framework export to `.txt`, `.json`, or `.csv`.
- **Hardened WebView & Queue Stability**: Prevents overlapping WebView teardown crashes, caps oversized DOM HTML captures, fixes atomic queue state updates, and restores HTTP/1.1 safe mode safely via `finally`.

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

<a id="install"></a>
## Install

1. Open the [latest release page](https://github.com/amirgamet1144-arch/ImageGrab/releases/latest) and download `ImageGrab-vX.Y.Z.apk`.
   - Universal APK covering `arm64-v8a` and `armeabi-v7a` devices on **Android 7.0 (API 24)** or newer.
2. Open the downloaded file to install. If Android prompts you, allow installs from unknown sources for your browser or file manager.
3. For large background batches, exempt ImageGrab from battery optimization using the banner at the top of **Settings**.

<a id="features"></a>
## Features

- **Deep Gallery Scan & Pagination**: Walks linked gallery items across pages with configurable workers, timeouts, polite delays, checkpoints, and an optional unlimited link mode.
- **Original Resolver & JS Fallback**: Strips common thumbnail suffixes/resize params and falls back to an offscreen WebView when static HTML misses dynamically rendered images.
- **Built-in Mini Browser & Cookie Manager**: Load authenticated or protected pages inside the app, sync session cookies and `User-Agent`, and inspect, copy, import, or clear per-domain cookies from Settings.
- **Resilient Batch Downloads**: Foreground download service with HTTP/1.1 `Connection: close` recovery, configurable retries, original or sequential naming templates, and ZIP export.
- **Multi-URL Queue & Smart Profiles**: Queue several URLs with combined or per-URL folders, monitor progress from a floating live bar, and bind presets per domain.
- **Manual Proxy Routing**: Optional global or per-domain HTTP/SOCKS5 proxy configuration for geo-restricted hosts.
- **Material You & Bilingual UI**: Expressive, Minimalist, and true `#000000` OLED styles, dynamic wallpaper colors or curated palettes, and full English / Persian localization.
- **Built-in GitHub Updater**: Checks `amirgamet1144-arch/ImageGrab` releases manually from **About & Updates** using semantic version comparison.

<a id="build"></a>
## Build

<details>
<summary><strong>Building from source</strong></summary>

Requires JDK 17 and an Android SDK matching `compileSdk = 37`.

```bash
git clone https://github.com/amirgamet1144-arch/ImageGrab.git
cd ImageGrab
./gradlew :app:assembleDebug
```

Run local JVM unit tests:

```bash
./gradlew :app:testDebugUnitTest
```

Local builds default to `versionName = 1.0.0` and `versionCode = 1`. Override via Gradle properties when needed:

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

Tag builds pass `-PversionName="${GITHUB_REF_NAME}"` and `-PversionCode="${GITHUB_RUN_NUMBER}"`, name the artifact `ImageGrab-v1.1.0.apk`, and attach it to the GitHub Release.

</details>

## License

Licensed under the [MIT License](LICENSE).
