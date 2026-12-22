# ImageGrab

ImageGrab is an Android app written in Kotlin and Jetpack Compose for extracting and batch-downloading images from web galleries.

It handles multi-page galleries, linked full-size images, flaky connections, and per-site quirks without forcing you to change global settings every time.

## What It Does

- **Gallery extraction & deep scanning**: Pulls direct images, follows linked gallery pages, and supports an optional JavaScript WebView fallback and built-in Mini Browser when a page needs cookies or rendering.
- **Resilient downloads**: Foreground batch downloader with automatic HTTP/1.1 `Connection: close` fallback for connection-reset errors, retry controls, configurable concurrency, and sequential or original file naming.
- **Per-gallery overrides & diagnostics**: When a scan hits a limit or error pattern, inline banners explain which setting caused it and let you adjust that gallery without overwriting your global defaults.
- **Multi-URL batch queue**: Paste multiple URLs, apply folder/naming rules, and monitor progress from a floating status bar.
- **Domain profiles & cookies manager**: Save per-site settings (auto-applied with a quick-switch indicator) and view, import, or clear cookies per domain.
- **Material You & bilingual UI**: Supports `Expressive`, `Minimalist`, and true `#000000` `OLED` themes, dynamic color or curated palettes, and Persian (RTL) / English (LTR) with device-default locale detection.
- **Manual GitHub Releases updater**: Checks the configured GitHub repository on demand from **About & Updates** and compares tags numerically segment-by-segment.

## Screenshots

Screenshots will be added here soon.

| Home & Queue | Gallery & Diagnostics | Look & Feel |
| :---: | :---: | :---: |
| _TBD_ | _TBD_ | _TBD_ |

## Requirements

- Android 7.0 (`minSdk = 24`) or newer
- JDK 17 and Android SDK (to build locally)

## Building Locally

```bash
./gradlew :app:assembleDebug
```

To test the unit test suite (including version comparison tests):

```bash
./gradlew :app:testDebugUnitTest
```

By default, local and branch builds use `versionName = 1.0.0` and `versionCode = 1`. You can override them with Gradle properties:

```bash
./gradlew :app:assembleDebug -PversionName=v1.1.0 -PversionCode=2
```

## Releases

Pushing a version tag triggers `.github/workflows/build-apk.yml`, which builds the APK with that tag's version and run number, renames it to `ImageGrab-vX.Y.Z.apk`, and attaches it to the matching GitHub Release:

```bash
git tag v1.1.0
git push origin v1.1.0
```

Inside the app, **About & Updates** reads `BuildConfig.VERSION_NAME` directly so the displayed version matches the release tag (with the leading `v` stripped).

## License

Add your preferred open-source license file (for example, MIT or GPL-3.0) before publishing if you want others to redistribute or modify the code.

---

## معرفی کوتاه (فارسی)

**ImageGrab** یک اپلیکیشن بومی اندروید (Kotlin و Jetpack Compose) برای استخراج و دانلود دسته‌ای تصاویر از گالری‌های وب است. این برنامه از اسکن عمیق گالری‌های چندصفحه‌ای، صف دانلود چندآدرسی، پروفایل‌های هوشمند دامنه‌محور، مدیریت کوکی، fallback خودکار HTTP/1.1 برای رفع خطای Connection Reset، سه سبک ظاهری Material You (از جمله مشکی خالص OLED) و زبان فارسی (RTL) و انگلیسی (LTR) پشتیبانی می‌کند. با زدن تگ مثل `v1.1.0` روی مخزن، گیت‌هاب اکشنز فایل `ImageGrab-v1.1.0.apk` را می‌سازد و همراه با شماره نسخه همگام‌سازی‌شده در صفحه «درباره و به‌روزرسانی»، به همان Release متصل می‌کند.
