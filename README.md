# Vinted Lite

A tiny, privacy-focused Android client for Vinted, about 40 KB instead of a 125 MB APK
(about 480 MB installed). It wraps the Vinted mobile website in a native shell. The shell
blocks ads and trackers, adds a native bottom navigation, and restyles the site to feel
like a native app.

Unofficial personal project. Not affiliated with Vinted.

## Features
- Native bottom navigation (Home, Search, Sell, Inbox, Profile); long-press Home to reload
- **Long-press Profile for Vinted Lite settings:** market (vinted.fr, vinted.co.uk, vinted.it, …),
  automatic "necessary cookies only" consent, third-party cookies, opening other websites in
  the browser, clearing the cache or all cookies and site data
- Dark mode through the site's own dark theme, which follows the system setting
- No white flash: the page stays hidden until the app styling is applied
- Photo upload from the camera or the gallery (multi-select), with no camera permission needed
- File downloads (e.g. shipping-label PDFs) via DownloadManager
- Host-based ad and tracker blocking (`assets/blocklist.txt`), including Vinted's own telemetry endpoints
- CSS/JS injection for the app look (`assets/inject.css`, `assets/inject.js`)
- Deep links for every Vinted market domain
- WebView metrics opt-out, no analytics, no third-party libraries

## Build (no Android SDK or Gradle required)
```bash
./setup_tools.sh                 # fetches aapt2, android.jar (API 34), dx, uber-apk-signer into ./tools
./build.sh                       # -> build/vinted-lite.apk (debug build, stable debug key)
adb install -r build/vinted-lite.apk
```
Requirements: Java 17+, curl, unzip, zip. minSdk 29, targetSdk 34, package `io.github.luminoowo.vintedlite`.
The version comes from `VERSION` (`1.2.3` becomes versionCode 10203). The build fails if the
APK goes over 100 KB.

Release build (the keystore stays outside the repo):
```bash
keytool -genkeypair -keystore ~/keys/vinted-lite.jks -alias vintedlite -keyalg RSA -keysize 4096 -validity 10000
RELEASE=1 KEYSTORE=~/keys/vinted-lite.jks KEY_ALIAS=vintedlite KEYSTORE_PASS=... ./build.sh
```
Release builds turn off WebView debugging and blocked-host logging.

CI (`.github/workflows/build.yml`) builds on every push and uploads the APK as an artifact. It also
builds a signed release when the `KEYSTORE_B64` (base64 of the .jks), `KEY_ALIAS`, `KEYSTORE_PASS`
and `KEY_PASS` repository secrets are set.

## Debugging
Debug builds only: the WebView is inspectable (with the phone connected over USB, open
`chrome://inspect` in desktop Chrome), and every blocked host is logged once
(`adb logcat -s VintedLite`). Crashes: `adb logcat -b crash -d`.

## Project layout
```
AndroidManifest.xml
src/io/github/luminoowo/vintedlite/MainActivity.java   single activity, no dependencies
res/                                      strings, colors (light/dark), theme, vector icons
assets/inject.css | inject.js             site restyling
assets/blocklist.txt                      blocked hosts
build.sh / setup_tools.sh / VERSION       dependency-free build
docs/                                     handoff, DOM map (dom-map.md), device test checklist
```
