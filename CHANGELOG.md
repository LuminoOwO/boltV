# Changelog

## 1.1.0 (2026-12-14): first release as boltV
- boltV settings are a native page in the app's style instead of a popup: grouped sections,
  switches for on/off settings, pages with choices for the Vinted site, check interval and
  colours, mods with descriptions, a link to Android's notification settings, and About
  (version, source code, license).
- License: GPL-3.0-or-later.
- Fix: crash on start on Android 14 and newer (the notification check's background job needs the
  `ACCESS_NETWORK_STATE` permission there). Scheduling problems no longer stop the app.
- Renamed to **boltV** (package `io.github.luminoowo.boltv`; installs as a new app, sign in again).
  New logo: two lightning bolts meeting in a V. The mod API is now `boltv` (was `vlite`) and the
  page attribute `html[data-boltv-page]`.
- boltV colours: the site's teal tokens are replaced by the logo's pink, each with the same
  luminance so the site's contrast is unchanged (assets/theme.css, made by scripts/theme.py);
  native accent, dialogs and notifications match. Settings → Colours switches back to Vinted's teal.
- Turning on a mod added from storage first shows what such a mod can do.
- Notification checks look like normal use of the site: requests are made by a hidden WebView
  with the headers the site itself sends (same browser engine, origin, referer and client hints
  as the website), not by separate native code. The Inbox badge reads the site's own unread-count
  requests instead of asking every minute. Lists are fetched only when something is unread or
  changed. Any refusal pauses the background check until the site works again in the app. The
  interval is a setting (off, 15, 30 or 60 min; 30 by default). The profile card's user request
  is made by the page too.
- Links and notifications opened while the Browse or Profile panel is showing now open on top of it.
- Search results like the official app: no "Items" heading, and the Filters button sits on the
  left. Mods can target the new `search` page kind.
- Mods: the optional looks (official-app look, ad hiding, inbox tabs, item page) are now built-in
  mods that can be switched off in settings, and user mods (CSS/JS folders in the app's storage)
  can be added and turned on. Mods get a small `boltv` API. See docs/MODS.md.
- Item page like the official app: no search bar, swipeable full-width photo carousel, details
  edge to edge instead of in a card.
- Browse tab like the official app: a search field, category tiles, then category lists down to
  the results ("All in …"). The category tree is read from the site's own page data once a day
  and cached per market; Back walks up the levels.
- Inbox has Messages | Notifications tabs like the official app, without the search bar; the
  notification list is full-width.
- Profile tab is a native menu like the official app's: your name and picture ("View my
  listings"), favourites, balance, orders, bundle discounts, holiday mode, help,
  Vinted settings and boltV settings. Back from a page opened there returns to the menu.
- Notifications without Google push: periodically (JobScheduler, network required) the app
  checks the same inbox and notification endpoints the website uses and posts new messages and
  notifications; tapping one opens it in the app. Unread count badge on the Inbox tab. Toggle in
  settings (on by default; Android 13+ asks for permission once you're signed in).
- Blocklist: `braze.eu` (marketing SDK endpoint).
- Looks closer to the official app: signed in, the logo/icon row is gone and search sits at the top
  (rounded, without the item/member switch); the sell form has no search bar; bottom nav reads
  Home, Browse, Sell, Inbox, Profile with outline icons that fill when selected.
- Market follows the site you're on (e.g. after picking a country in Vinted's chooser), so the
  app reopens there, signed in. A first start in a region without its own Vinted site asks for the
  market once instead of showing vinted.com's country chooser on every page.
- Fix: email login spun forever. `metrics.vinted.lt` is no longer blocked: besides telemetry it
  serves the config of Vinted's anti-bot check, which login waits for.
- Dark mode now uses the site's own `[data-theme=dark]` design tokens instead of algorithmic darkening.
- No more unstyled flash: the WebView stays hidden on cold start and on each page commit until
  the styling is in (with a timeout as a fallback).
- Settings dialog (long-press Profile): market picker for all Vinted domains (default from the
  system region), automatic "necessary only" cookie consent (on by default), third-party cookie
  toggle, opening other websites in the browser or a Custom Tab (off by default; payment and
  sign-in redirects always stay in the app), clear cache, clear cookies and site data.
- Deep links and `isVinted()` cover all Vinted market domains.
- Blocklist: Vinted's telemetry endpoints (`metrics-ingress-web.svc.vinted.com`,
  `logs-ingress.svc.vinted.com`) and `conn-check.icg-in.com`.
- CSS: hides ad slots, the app banner, the footer, the header sell/language buttons and the
  item-page breadcrumbs. Leaves the ad-block bait element alone.
- Profile tab: looks for your own profile link only in the header (it used to pick the seller on
  item pages) and remembers it per market.
- The offline page follows the theme and is localizable.
- Build: `VERSION` file, generated `BuildConfig` (`DEBUG`, version), release signing through
  environment variables, a 100 KB size check, and a GitHub Actions workflow.
- Release builds turn off WebView debugging; debug builds log blocked hosts.
- Accent colours match the site.

## 1.0.0
- First version: WebView shell, native bottom navigation, host blocking, CSS/JS injection, photo
  upload with camera, downloads, deep links.
