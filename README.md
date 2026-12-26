<img src="docs/logo.svg" width="96" alt="boltV logo">

# boltV

A tiny, privacy-focused Android client for Vinted, under 200 KB instead of a 125 MB APK
(about 480 MB installed). It wraps the Vinted mobile website in a native shell. The shell
blocks ads and trackers, adds a native bottom navigation, and restyles the site to feel
like a native app.

Unofficial project, not affiliated with Vinted. You use it with your own Vinted account and
under Vinted's terms; ad and tracker blocking and the app's restyling are not something Vinted
supports.

## Download
Get the APK from [Releases](https://github.com/LuminoOwO/boltV/releases) (Android 10 or newer).
Release builds are signed with the project's key; its certificate SHA-256 is
`17:7C:90:A9:12:89:B4:A6:02:A2:1B:C9:8D:3D:C2:F1:DF:04:B6:2F:42:69:D3:B3:10:05:6C:98:28:90:C5:FB`.
Updates only install over a build signed with that key.

## Features
- Looks like the official app: native bottom navigation (Home, Browse, Sell, Inbox, Profile;
  long-press Home to reload), search on top, Messages | Notifications tabs in the inbox, the app's
  item page (3:4 photos with dots, Back/Share/Report bar, member's/similar items tabs), a search
  page of its own (recent searches you can delete, suggestions, Items | Members), quick filter chips
  on search results
- **Back keeps the page under it**: every opened page is its own layer, so going back shows the
  page exactly as you left it (same items, same scroll position), also after Android closed the app
- Native **full-screen photo viewer**: swipe, pinch or double-tap to zoom, swipe down to close
- **Speed and storage**: photos are downloaded in parallel and kept for the session (deleted when
  you close the app) or kept on the device up to a size you choose; the site's scripts, styles,
  fonts and icons are kept by the app (up to a size you choose) or cleared; pages can be prepared
  while your finger rests on an item
- **No half-built pages**: a new page shows once it is finished; an item opened from a card shows
  its photo, title, prices and buttons at once, where the page will have them
- **Update check** (off by default): asks GitHub once a day whether a newer release exists
- **Swipe between tabs** (off by default): the screen follows your finger
- Native **Browse** (category tiles and lists, from the site's own category tree) and **Profile**
  (favourites, balance, orders, settings, help, …) screens
- **Notifications without Google push** (Vinted's push only reaches its own app): a background
  check every 30 minutes (15/30/60 or off) makes the same unread-count requests the site makes on
  every page load, from a hidden WebView with the site's own headers, and pauses after any refusal.
  The Inbox badge reads the site's own requests and sends nothing extra. With the official
  Vinted app installed too, the **Official app's notifications** mod (off by default) shows its
  instant notifications as boltV's instead (needs notification access, asked when you turn it on)
- **Mods:** optional features are mods you can switch off, and you can add your own CSS/JS mods
  (`docs/MODS.md`). Mods can have their own settings pages. Built in and on: **Animations** (outlines of pages while they load with a moving shine instead of a blank page, photos fading in, slides, tab fades, press feedback, a heart pop; each one can be turned off), **Fast inbox** (the Inbox, Notifications and chats show at once as they last looked while they load; chats load on touch), **Infinite scroll**
  (more items load as you near the end of Home or a search, instead of "See more" or page
  numbers) and **Save photos** (a save button in the photo viewer: this photo or all of the item,
  to Download › boltV or a folder you choose). Built in, off by default:
  **Default sizes** (your sizes picked in the size filter of every new search),
  **Shoe sizes** (hide shoes in sizes you don't wear, per brand, men's and women's),
  **Real price** (prices with the cheapest shipping added, or an estimate for home delivery; estimates marked with ≈;
  or, with "Moritz Real Prices", one price per item: always with the Vinted fee, with shipping if you want, in pink),
  **Offline favourites** (all your favourites kept on the phone with details and photos, fetched slowly in the background, also while the app is closed if you want; the favourites page gets a search field and filters like a search),
  **Price history** (shows price drops of items you've seen) and **Keyword mute** (hide items by
  words). Add mods from a .zip or folder right in the app
- **boltV settings**, a native page (Profile → boltV settings, or long-press Profile): Vinted
  site, automatic "necessary cookies only" consent, third-party cookies, opening other websites
  in the browser, notifications and how often they are checked, colours, mods on/off, clearing
  the cache or all cookies and site data, version, source code and license
- **Settings menu** like the official app's (Profile → Settings): profile, account, payments,
  postage, security, notifications, dark mode, privacy, log out. The site's settings pages it
  opens are laid out like the app's (no second menu, full-width groups, a ✓ in the title bar to save)
- **Colour schemes**: boltV pink (default), Vinted's teal, Hot pink, Rose gold, Ruby, Sunset,
  Amber, Gold, Ice, Electric blue, Violet, Pearl and Silver. Each replaces the site's teal with the
  same contrast; the app icon follows the scheme ("Icon matches colours", on by default)
- **Dark mode** On, Off or System setting, through the site's own dark theme
- **OLED black** (off by default): in dark mode, black surfaces instead of dark grey, on the site
  and boltV's own screens
- The official app's look: the Inter typeface, its toggles, radio buttons, rows and group bands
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
./build.sh                       # -> build/boltv.apk (debug build, stable debug key)
adb install -r build/boltv.apk
```
Requirements: Java 17+, curl, unzip, zip. minSdk 29, targetSdk 34, package `io.github.luminoowo.boltv`.
The version comes from `VERSION`. The versionCode is 20000 plus the number of commits, so every
build installs over the one before; builds not exactly at the release tag are named
`<version>-dev.<commits>`. The build fails if the APK grows over 300 KB (a bloat check).

Release build (the keystore stays outside the repo):
```bash
keytool -genkeypair -keystore ~/keys/boltv.jks -alias boltv -keyalg RSA -keysize 4096 -validity 10000
RELEASE=1 KEYSTORE=~/keys/boltv.jks KEY_ALIAS=boltv KEYSTORE_PASS=... ./build.sh
```
Release builds turn off WebView debugging and blocked-host logging.

CI (`.github/workflows/build.yml`) builds on every push and uploads the APK as an artifact. It also
builds a signed release when the `KEYSTORE_B64` (base64 of the .jks), `KEY_ALIAS`, `KEYSTORE_PASS`
and `KEY_PASS` repository secrets are set.

## Debugging
Debug builds only: the WebView is inspectable (with the phone connected over USB, open
`chrome://inspect` in desktop Chrome), and every blocked host is logged once
(`adb logcat -s boltV`). Crashes: `adb logcat -b crash -d`.

## Project layout
```
AndroidManifest.xml
src/io/github/luminoowo/boltv/
  MainActivity.java                       the single activity: WebView, bottom nav, settings
  BrowsePanel.java | ProfilePanel.java    native Browse and Profile tabs (Panel.java)
  Notifier.java | NotifyJob.java | WebFetch.java   notifications and unread counts
  OfficialPush.java | PushListener.java   the official app's notifications as boltV's (mod)
  FavStore.java | FavJob.java             saved favourites and their photos, background download (Offline favourites mod)
  Mods.java                               mod loader (docs/MODS.md)
res/                                      strings, colors (light/dark), theme, vector icons
assets/inject.css | inject.js             core restyling and the mod API
assets/themes/                            colour schemes (generated by scripts/theme.py)
assets/mods/<id>/                         built-in mods (app look, ads, inbox tabs, item page, …)
assets/blocklist.txt                      blocked hosts
build.sh / setup_tools.sh / VERSION       dependency-free build
docs/                                     DOM map (dom-map.md), mods (MODS.md), ideas, device test checklist
scripts/theme.py                          builds the schemes (CSS, accents, icons) from the site's colour tokens
```

## License
boltV is free software: you can redistribute it and/or modify it under the terms of the
[GNU General Public License](LICENSE) as published by the Free Software Foundation, either
version 3 of the License, or (at your option) any later version (SPDX: `GPL-3.0-or-later`).
It comes with no warranty. Anyone who distributes a modified boltV has to publish its source.

## Credits
- UI icons: shapes after [Material Icons](https://fonts.google.com/icons) by Google, Apache License 2.0.
- The boltV logo is original artwork made for this project.
- Vinted is a trademark of Vinted UAB. boltV is an independent, unofficial client and is not
  affiliated with, endorsed or sponsored by Vinted.
