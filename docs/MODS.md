# Mods

A mod changes how Vinted pages look or behave inside Vinted Lite. Each one is a folder with up to
three files. They're injected into every Vinted page, the same way as the app's own styling.

The app's optional looks are built-in mods themselves (`assets/mods/`), so each can be turned off:

| id | What it does |
|---|---|
| `app-look` | search on top without the logo row; no footer, app banners or breadcrumbs; no search bar on the sell form, inbox, notifications and item pages |
| `hide-ads` | hides ad slots (ad requests are blocked by the app either way) |
| `inbox-tabs` | "Messages \| Notifications" tabs at the top of the inbox |
| `item-page` | swipeable full-width photos and edge-to-edge details on item pages |

Turn mods on or off under **Profile → Vinted Lite settings → Mods** (or long-press the Profile
tab). The page reloads with the new set.

## Format

```
<id>/
  mod.json   required  {"name": "...", "description": "...", "enabled": true}
  mod.css    optional  added to the app's stylesheet
  mod.js     optional  run on every page pass (see below)
```

- `id`: lowercase letters, digits and `-`, up to 41 characters.
- `enabled` is the default for built-in mods. Mods you add yourself always start off.
- Order: built-in mods by id, then user mods by id. Later CSS wins on equal specificity.

## Adding your own

Until the app has an import screen, copy the folder to the app's own storage over USB or adb:

```bash
adb push mymod/ /sdcard/Android/data/io.github.luminoowo.vintedlite/files/mods/mymod/
```

Then turn it on in the Mods list (it shows as "(added by you)"). Other apps can't write to that
folder (Android 11+). Deleting the folder removes the mod.

## Writing CSS

- The page has `html.vlite` and `html[data-vlite-page=...]` with one of `home`, `search` (search
  results), `catalog` (a category), `item`, `sell`, `inbox`, `notifications`, `member`, `settings`, `other`.
- Dark mode is the site's own theme: `html[data-theme="dark"]`. Use the site's colour tokens so
  both themes work, e.g. `rgb(var(--greyscale-level-6))` (page background),
  `rgb(var(--greyscale-level-1))` (text), `rgb(var(--primary-default))` (accent).
- Prefer `data-testid` selectors; hashed class names (`KFJIwq_item-photo`) change between deploys,
  so match them with `[class*="item-photo"]` if you must. See `docs/dom-map.md`.

## Writing JS

`mod.js` runs as the body of `function (vlite) { ... }` on every page commit, load and history
update, so it must be idempotent (check whether your element already exists before adding it).
Errors are caught per mod and logged to the console as `Vinted Lite mod <id>:`.

`vlite` has:

| | |
|---|---|
| `vlite.page` | the page kind (as in `data-vlite-page`) |
| `vlite.dark` | `true` in dark mode |
| `vlite.version` | the app version, e.g. `"1.1.0"` |
| `vlite.texts` | the app's own UI strings (`inbox`, `messages`, `notifications`) |
| `vlite.once(key, fn)` | runs `fn` once per document |

## Rules

- Mods run with the page's rights on Vinted pages and nothing more: there is no bridge to the app
  and no access to other sites. Still, only install mods you have read or trust: a mod can do
  anything the signed-in website can.
- A mod must not touch checkout, payment or sign-in flows, captchas or Vinted's bot protection.
- Built-in mods follow the project rules in `docs/HANDOFF.md` (no assets from the official app,
  no tracking).
