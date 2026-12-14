# Ideas

Ideas for later, not planned work. Add new ones at the end.

- **Optional caching of information and images.** Off by default; when on, keep things such as
  item pages, profile data and photos for a while, with settings for what is kept and for how
  long (and a size limit). Notes: the WebView already has an HTTP cache; this would go further
  (e.g. offline viewing of favourites, faster back navigation). Needs care with stale prices and
  sold items, and with storage use.
- **Official mods by the maintainer, shipped in the app.** Mods written and reviewed by the maintainer,
  bundled and safe by default, as opposed to user mods from storage. Notes: the built-in mods in
  `assets/mods/` (app-look, hide-ads, inbox-tabs, item-page) already work this way; this would add
  more of them, maybe an "official" label in the Mods dialog, and a warning for user mods.
- **Optional Gecko build.** A separate build option (not the default) that uses GeckoView,
  Firefox's engine, instead of Android's WebView. Low priority: the default build stays small
  (GeckoView adds roughly 50-100 MB), and the app's own blocking already covers the one site it
  shows. Notes: would need its own request blocking, cookie handling and injection paths.
- **More marketplaces (parked).** Turn the app into a shell
  for several second-hand marketplaces, each a "site pack" (domains, blocklist, CSS/JS, search URL
  template), suggested by the user's shipping country, with Vinted as the first pack. A search
  would open each site's own search page rather than merge results (no scraping). Open question:
  most classifieds (Kleinanzeigen, Leboncoin, ...) have no buyer protection like Vinted's.
- **Basic theming.** A few colour schemes to pick from in settings (e.g. the site's teal, amber,
  violet, blue, red; plus light/dark/system). Notes: the site's colours are CSS variables
  (`--primary-default` and friends, RGB triplets), so a theme is a small CSS override plus the
  native colours (nav bar, panels, badge). Could later match the launcher icon to the theme via
  activity-alias icons, and the icon already has a monochrome layer for Android's themed icons.
