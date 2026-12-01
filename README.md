# Vinted Lite

A tiny, privacy-focused Android client for Vinted, about 30 KB instead of a 125 MB APK
(about 480 MB installed). It wraps the Vinted mobile website in a native shell. The shell
blocks ads and trackers, adds a native bottom navigation, and restyles the site to feel
like a native app.

Unofficial personal project. Not affiliated with Vinted.

## Features
- Native bottom navigation (Home, Search, Sell, Inbox, Profile); long-press Home to reload
- Photo upload from the camera or the gallery (multi-select), with no camera permission needed
- File downloads (e.g. shipping-label PDFs) via DownloadManager
- Host-based ad/tracker blocking (`assets/blocklist.txt`)
- CSS/JS injection for the app look (`assets/inject.css`, `assets/inject.js`), re-applied on SPA navigation
- Follows the system dark mode
- Deep links for `https://(www.)vinted.fr/*`
- WebView metrics opt-out, no analytics, no third-party libraries

## Build (no Android SDK or Gradle required)
```bash
./setup_tools.sh                 # fetches aapt2, android.jar (API 34), dx, uber-apk-signer into ./tools
TOOLS=$PWD/tools ./build.sh      # -> build/vinted-lite.apk (debug-signed, stable debug key)
adb install -r build/vinted-lite.apk
```
Requirements: Java 17+, curl, unzip, zip. minSdk 29, targetSdk 34, package `io.github.luminoowo.vintedlite`.

## Debugging
The WebView is inspectable: with the phone connected over USB, open `chrome://inspect` in
desktop Chrome. Crashes: `adb logcat -b crash -d`.

## Project layout
```
AndroidManifest.xml
src/io/github/luminoowo/vintedlite/MainActivity.java   single activity, no dependencies
res/                                      strings, colors (light/dark), theme, vector icons
assets/inject.css | inject.js             site restyling
assets/blocklist.txt                      blocked hosts
build.sh / setup_tools.sh                 dependency-free build
docs/                                     handoff and notes
```
