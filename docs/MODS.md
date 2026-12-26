# Mods

A mod changes how Vinted pages look or behave inside boltV. Each one is a folder with up to
three files. They're injected into every Vinted page, the same way as the app's own styling.

The app's own look and its optional features are built-in mods themselves (`assets/mods/`).
The ones marked *always on* are part of the app (`"permanent": true`): they aren't listed in the
settings and can't be turned off. The others can.

| id | What it does |
|---|---|
| `app-look` | *always on*: search on top without the logo row; no footer, app banners or breadcrumbs; no search bar on the sell form, inbox, notifications and item pages; a title bar with Back on other pages |
| `inbox-tabs` | *always on*: "Messages \| Notifications" tabs at the top of the inbox |
| `search-page` | *always on*: search results with a Back arrow and quick filter chips (Size, Brand, Condition, Colour, Price) |
| `animations` | each part with its own switch: loading outlines (where the page's photos, text and buttons were last time, measured by the app once a page is built, kept per kind of page, a set number of them) with a moving shine instead of a blank page; photos fading in; pages sliding; tabs fading; the tab icon bouncing; press feedback on items, buttons and chips; the heart popping. The app does the outlines, slides and tabs; its mod.js the rest, with Web Animations only (no CSS) |
| `fast-inbox` | app only (no CSS or JS of its own): the Inbox, Notifications and each chat show as a picture of how they last looked (taken from the screen with PixelCopy when left and 2.5 s after built, kept per page and account, a set number of them) until the live page has its content; chats also load while the finger rests on them |
| `hide-ads` | hides ad slots (ad requests are blocked by the app either way) |
| `infinite-scroll` | more items load as you near the end of a list: taps Home's "See more" for you, and adds the next page of a search or category under the list (one load at a time, only near the end, "Show more" after a number of loads) |
| `item-page` | the app's item page: 3:4 swipeable photos with dots, a top bar (Back, Share, Report), the details in the app's order, member's/similar items as tabs |
| `photo-save` | a save button in the photo viewer: the photo on screen or all photos of the item, to Download › boltV or a folder picked in its settings (optionally a folder per item). The app does the saving; the mod has no CSS or JS |
| `search-sizes` | off by default: the sizes you pick (women's and men's clothes and shoes) are set in the site's size filter of every new search from the search page. Changing them there sticks, and recent searches keep their own filters. The app adds them; the mod has no CSS or JS |
| `shoe-sizes` | off by default: hides shoes (items in men's/women's shoe categories, never clothes) in sizes you didn't pick, for all brands or per brand; can preset the site's own size filter in searches |
| `official-push` | off by default: with the official Vinted app installed too, its instant notifications are shown as boltV's (same categories, a tap opens the inbox or the notification list) and boltV's own 30-minute check stops. Needs notification access, asked for only when the mod is turned on; turning it off takes the access away. The app does the work; the mod has no CSS or JS |
| `fav-offline` | off by default: keeps all your favourites on the phone (the list's summary, each item page's details and photos, in their own folder with their own size limit), so their photos open at once; the favourites page gets a search field, chips and a filter list (sort, category, size, brand, condition, colour, price, only available). The list is read every 3 hours and soon after a heart is tapped; then one item page about every 12 seconds: always (boltV closed too, run by FavJob in a hidden page for a few minutes about every 15 minutes), while boltV is open (default) or only on the favourites page, on Wi-Fi unless turned off; with Catch up while charging, without breaks while the phone charges (FavJob runs back to back, a quiet progress notification); an item hearted on its own page is saved from that page; any "too many requests" or bot check pauses it for an hour, doubling up to six. Shows its progress on the favourites page (can be turned off) |
| `price-history` | off by default: notes the prices of items you see and shows drops on cards ("↓ was …") and item pages |
| `keyword-mute` | off by default: hides items whose title or brand contains words you choose |
| `real-price` | off by default: adds the cheapest shipping to prices, or for home delivery the cheapest plus an extra you set (the site shows home delivery prices only at checkout); estimates are marked with ≈. Its page "Moritz Real Prices" is another way to show prices: one price per item, always with the Vinted fee (the price without it is hidden), shipping added only if wanted, in pink if wanted |

Turn mods on or off under **Profile → boltV settings → Mods** (or long-press the Profile
tab). The page reloads with the new set.

## Format

```
<id>/
  mod.json   required  {"name": "...", "description": "...", "enabled": true, "settings": [...]}
  mod.css    optional  added to the app's stylesheet
  mod.js     optional  run on every page pass (see below)
```

- `id`: lowercase letters, digits and `-`, up to 41 characters.
- `enabled` is the default for built-in mods. Mods you add yourself always start off.
- `permanent: true` (built-in mods only) keeps a mod on and out of the settings list.
- Order: built-in mods by id, then user mods by id. Later CSS wins on equal specificity.

## Settings

A mod can have its own settings page in the app. `settings` in `mod.json` is a list of entries;
each value entry has a `key`, a `title` and optionally a `default` and a `sub` line. Values are stored
by the app and handed to the mod as `boltv.settings` (an object keyed by `key`).

| type | shows | value |
|---|---|---|
| `section` | a section heading (`title`) | — |
| `info` | a line of explanation (`text`) | — |
| `switch` | an on/off row | `true` / `false` |
| `choice` | a page with one choice of `options` (`[{"value": ..., "title": ..., "sub": ...}]`); with `"custom": {"unit": "MB", "min": 20, "max": 50000}` also a "Custom" row that asks for any whole number in that range (use it for every size a mod stores) | the chosen `value` (a custom one as a string of digits) |
| `multi` | a grid of chips (`options` as strings, `columns`; `short` names it in summaries), with "Clear selection" | list of strings |
| `words` | a list of texts typed in (`add` is the field's hint); tap one to remove it | list of strings |
| `folder` | a folder picked with Android's folder picker (`default_title` names the default, `info` explains it) | the folder's URI, `""` for the default |
| `page` | a row that opens a page of its own with its `fields` (any of the types here) and an optional `info` text on top; the row shows `sub`, or with `"state": "<key of a switch>"` that switch's On/Off | — (its fields' values are kept beside the others, so their keys must be unique in the mod) |
| `list` | a list of entries added with `add`; `source: "brands"` searches the site's brands (`search_hint`); each entry has its own `fields` (any of the types above) | list of objects |

See `assets/mods/shoe-sizes/mod.json` for a full example.

## Adding your own

In **boltV settings → Mods**, tap **Add a mod from a file** (a `.zip`) or **Add a mod from a
folder**. boltV copies `mod.json`, `mod.css` and `mod.js` (at the top of the zip or folder, or in one
folder inside it; nothing else is read, 1 MB per file at most). The id comes from `"id"` in
`mod.json`, else the folder or file name. Adding a mod with the same id again updates it.

It shows in the list as "(added by you)" and starts off; turning it on asks you to confirm once.
Its page has **Remove this mod**. The files live in
`Android/data/io.github.luminoowo.boltv/files/mods/<id>/` (other apps can't write there), so you can
also copy a folder there over USB or adb.

## Writing CSS

- The page has `html.boltv` and `html[data-boltv-page=...]` with one of `home`, `search` (search
  results), `catalog` (a category), `item`, `sell`, `inbox`, `notifications`, `member`, `settings`, `other`.
- Dark mode is the site's own theme: `html[data-theme="dark"]`. Use the site's colour tokens so
  both themes work, e.g. `rgb(var(--greyscale-level-6))` (page background),
  `rgb(var(--greyscale-level-1))` (text), `rgb(var(--primary-default))` (accent).
- Prefer `data-testid` selectors; hashed class names (`KFJIwq_item-photo`) change between deploys,
  so match them with `[class*="item-photo"]` if you must. See `docs/dom-map.md`.

## Writing JS

`mod.js` runs as the body of `function (boltv) { ... }` on every page commit, load and history
update, so it must be idempotent (check whether your element already exists before adding it).
Errors are caught per mod and logged to the console as `boltV mod <id>:`.

`boltv` has:

| | |
|---|---|
| `boltv.page` | the page kind (as in `data-boltv-page`) |
| `boltv.dark` | `true` in dark mode |
| `boltv.oled` | `true` when OLED black is on (in dark mode only): surfaces are black, not dark grey |
| `boltv.version` | the app version, e.g. `"1.1.0"` |
| `boltv.texts` | the app's own UI strings (`inbox`, `messages`, `notifications`, `share`, `report`, `back`, `more`, `description`, `protects`) |
| `boltv.settings` | this mod's settings values (see Settings) |
| `boltv.once(key, fn)` | runs `fn` once per document |
| `boltv.fetchPage(url)` | `fetch(url)` with the site's cookies, like opening the page. When the sign-in has to be renewed first (the site answers with its `/session-refresh` page), it renews it the way the site does and fetches again. Gives the `Response` |
| `boltv.ready(el)` | whether you can add to `el` now. The site's React takes over the page's HTML a while after it shows; adding inside a part it hasn't taken over yet makes it throw that part away and build it again (its loading skeleton flashes). When this says `false`, skip the change: the mods run again once `el` is ready. Adding to `document.body` is always fine |
| `boltv.onBack(fn)` | Back: `fn` is called before the app goes back; return `true` when it closed something of yours (a menu, a sheet) and Back stops there. Register once per page (in `boltv.once`) |
| `boltv.settled()` | `true` once every `boltv.ready` a mod asked has come true (or was given up on) and the site has taken the page over. The app keeps a new page covered until then, so a mod that waits with `boltv.ready` is in place when the page first shows. Item pages are the exception: they show as soon as the server-drawn page is styled, so a mod that adds to one after `boltv.ready` should keep its room with CSS until then (as real-price and item-page do) |

## Rules

- Mods run with the page's rights on Vinted pages. The page also has `window.boltvApp`, the app's
  small bridge: `open(url)` (a Vinted link as its own page), `back()`, `share(url, title)` (Android's
  share sheet), `photos(json, index)` (the photo viewer), `swipeTab(dir)` (moves to the next or previous tab at once, if the setting is on), `swipeOk(bool)` and `outline(url, json)`/`outlineOn()` and `chatPreload()` (used by the app itself), `search(text, members)` (the search page) and `preload(url)`/`cancelPreload()`; while Offline favourites is on also `favIndex()` (the saved favourites as JSON), `favSync(json, complete)`, `favHas(id)`, `favDetails(id, json)` and `favMetered()`, which that mod uses. It
  only acts for the page on screen and only for https Vinted links. Still, only install mods you
  have read or trust: a mod can do anything the signed-in website can.
- A mod must not touch checkout, payment or sign-in flows, captchas or Vinted's bot protection.
- Built-in mods follow the project's rules: no assets taken from the official app, no tracking,
  no third-party code.
