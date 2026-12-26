# Changelog

## 1.17.1 (2026-12-26)
- Fast inbox: a picture could show the next screen instead of the page it belongs to (the screen
  is copied one frame later, so pictures taken while leaving a page caught what came next). Now a
  picture only counts if the same page is still in view when it is taken; they are taken a moment
  after a page is shown, every 15 seconds while it stays, and when the app goes to the background.
- Fast inbox: a near-empty Inbox ("No messages yet") is no longer taken for a page not drawn yet.

## 1.17.0 (2026-12-26)
**Real price** mod (off by default; its current behaviour stays the default):
- **How prices are shown → One price only:** each item shows one price, what you pay, in place of
  the site's price and its "incl." line, on cards and item pages (also in the item's loading
  cover). Tap a card's price to see what it is made of. Items without a price keep the site's.
- **Add shipping** (on): turned off, only the Vinted fee is added, so One price only shows the
  price with the fee.
- **Coloured prices** (off): the mod's prices in the colour scheme's colour.
- Idea and first version by Moritz Nickel (#2).

## 1.16.0 (2026-12-25)
New built-in mod **Fast inbox** (on), each part with its own switch:
- **Show chats at once:** the Inbox, Notifications and every chat you opened show as they looked
  when you last left them, at once, while the page loads again. The live page takes over as soon
  as its messages are in (no spinner or placeholder of the site's left). The pictures stay on the
  phone only, one per page and account, 30 by default (settable, with a custom number); signing
  out, clearing data or turning them off deletes them.
- **Load chats on touch:** a chat starts loading while the finger rests on it, as items do.

## 1.15.1 (2026-12-24)
- Conversations: the site's legal links under the message field (privacy centre, cookie notes and
  settings, terms) are hidden, like the site's other footer. Cookie settings stay in Profile.

## 1.15.0 (2026-12-23)
- **OLED black** (boltV settings → Appearance, off by default): in dark mode, black instead of
  dark grey on the site's pages, boltV's own screens (Browse, Profile, Search, Settings, loading
  outlines) and the system bars. Bands between sections stay a shade lighter and lines stay
  visible; the colour scheme's accent is unchanged. Idea and first version by Moritz Nickel (#1).
- Cookies are written to storage after a page load off the UI thread (#1).
- Build: the version file may have Windows line endings; `COMMITS` can be set from outside (#1).

## 1.14.0 (2026-12-23)
New built-in mod **Animations** (on), every animation with its own switch:
- **Loading outlines:** instead of a blank page while a page loads (the app's start too), its
  outline: where its photos, lines of text, fields and buttons were the last time that kind of page
  was shown, with a **moving shine** over it (its own switch). Only where things are is kept, never
  what they show; one outline per kind of page, 40 by default (settable, with a custom number),
  deleted when outlines or the mod are turned off. Lists of items never seen yet get a plain grid.
- **Photos fade in** when they arrive after the page shows, instead of popping up.
- **Pages slide** in and out (as before, now with a switch), **tabs fade** in when switched, and
  the tapped **tab icon bounces**.
- **Press feedback:** items, buttons and chips shrink a little under the finger (a quick tap gets
  a whole press too; a finger that scrolls presses nothing).
- **Heart pop** when an item goes into your favourites.

Fix: a page loading itself again (a reload, the pages reloading after a mod change) showed a blank
page until it was built; the snapshot meant to stay on screen came out empty. Now the page's
outline shows then.

## 1.13.1 (2026-12-23)
- Item cover: its text follows the phone's font size setting as the page does. With a smaller (or
  larger) font size it was drawn at the standard size, so the words were bigger than on the page
  and the lines further apart.

## 1.13.0 (2026-12-23)
Opening an item looks the same from the first frame to the finished page:
- The item's first screen, shown at once from the tapped card, is now drawn to the page's own
  measurements: the same scale as the page (it was up to a fifth too big on some phones), the
  title right under the photo, "size · condition · brand" with the brand as a link, the prices,
  the favourites button with its count on the photo, the buy bar's colours and line. When the last
  item page had the shipping-discount banner under the photo, its room is kept too.
- The item page shows as soon as it is laid out, without waiting for the site to finish taking it
  over: about half a second sooner. What it adds then (the price with shipping, the buyer
  protection link) comes in at its own place; the room for it is kept, so nothing moves.
- The tapped card's photo can be opened full screen at once, while the page loads. Once the page
  is there, its full-size photos replace it in the viewer, and the others can be swiped to.
- The card's photo stays in the page's photo until the full-size one has loaded, and once the first
  photo is in, the others load at once instead of only when swiped to.
- When the page on screen loads itself again (the site renewing a sign-in), its last look stays
  on screen until the new one is built, instead of the site's grey placeholders.
- Mods: docs/MODS.md says how to keep room on item pages (`boltv.settled`).

## 1.12.1 (2026-12-22)
Fixes found by screen-recording every page:
- A tab's first page (Sell, Inbox, ...) is covered until it is built too, as other pages already
  were: Sell showed the site's footer and grey placeholders first, Inbox one black frame.
- A page also counts as unfinished while the site's grey placeholders or its spinner are on screen,
  and until it holds still for a moment (Account settings showed the Settings menu for an instant).
- Home: the next batch of items loads earlier and while the list is at rest, so flinging no longer
  stops for about 0.2 seconds when more items come in. On search pages new items join the same way.
- Back closes what is open on the page first: the item page's menu, the favourites filter sheet and
  the site's own sheets (filters, a level at a time), instead of leaving the whole page.
- The category icons in filter sheets are in the colour scheme's accent instead of Vinted's teal.
- Dark mode: the "Bump your items" banner on your profile is dark with readable text.
- The site's saved-searches list no longer stays open over Home after a search (the app's search
  page shows recent and saved searches itself).

## 1.12.0 (2026-12-22)
- Pages no longer show up half built. A new page stays covered until the site has taken it over
  and every mod has done its part (at most 3 seconds after it shows), then appears finished in one
  step. Before, the site's original layout could show for a moment and then rearrange.
- Opening an item from a card shows the item page's first screen at once, drawn by the app from
  what the card already has: the card's photo where the page's photo will be, Back and More over
  it, the title, size, condition and brand, the prices and the buy buttons, in the page's own
  positions and colours. The page takes over when it is ready.
- Search results show their outline, and other pages a plain page, until they are built.
- The site's scripts, styles, fonts and icons are kept by the app (Settings: Speed: **Space for
  site files**, 100 MB by default, or Custom). They never change under the same name, so they load
  from the phone every time, also after Android has cleared the WebView's own cache.

## 1.11.0 (2026-12-22)
- Offline favourites: **Catch up while charging** (off by default). While the phone charges, the
  download keeps going without breaks, also with boltV closed, instead of a few minutes every
  quarter of an hour. It is still one item about every 12 seconds, so Vinted sees nothing unusual;
  for 870 favourites that is about 3½ hours on the charger. A quiet notification shows the progress
  (turned off with Show progress). Once everything is saved it only looks again every half hour.

## 1.10.0 (2026-12-22)
- Offline favourites: **Download** setting with three choices:
  - **Always**: also while boltV is closed. Android lets it run a few minutes about every 15
    minutes (on Wi-Fi unless you turn that off, and not on low battery). It fetches the same way
    and at the same pace as the open app, and stops as soon as you open boltV.
  - **While boltV is open** (the default, as before): in the background while you browse.
  - **Only on the favourites page**.
- Offline favourites: an item you heart on its item page is saved from that page right away, with
  no extra request; its photo follows at once.

## 1.9.0 (2026-12-21)
- Every place that keeps things on the phone now has a **Custom** size besides the fixed choices:
  the photo cache (Settings › Photos), Offline favourites, and two new settings, **Space for
  prices** in Price history and **Space for known items** in Shoe sizes. Both used to keep a fixed
  number of items; now they keep as much as the space allows and forget the oldest first.
- Offline favourites:
  - The favourites page shows the progress ("Saving favourites on this phone: 12 of 30 · next in
    8 s", or why it waits: paused by Vinted, or waiting for Wi-Fi). You can turn it off with
    **Show progress**.
  - "Only the first photo" is now the default (about 150 KB per item instead of about 1 MB).
  - After "Delete saved favourites", the list is read again within a minute, instead of only at
    the next 3-hourly check. A download that was still going no longer fetches the deleted items.
  - Photos left over by items that are no longer favourites are removed.

## 1.8.0 (2026-12-21)
- New mod, off by default: **Offline favourites.** All your favourites are kept on the phone with
  their details (description, category, colour...) and photos, also those you added on another
  phone or the website. Their photos then load from the phone, so the favourites page and their
  item pages open at once. The favourites page gets a search field (it also searches the
  descriptions) and chips and a filter list like a search: sort, category, size, brand, condition,
  colour, price and only available items.
- The download is slow on purpose so Vinted's bot protection never sees anything unusual: the list
  is read every 3 hours and shortly after you tap a heart, then one item page about every 12
  seconds, only while boltV is open and (unless you turn it off) only on Wi-Fi. If Vinted asks
  boltV to slow down, it waits an hour, then two, up to six. The favourites have their own space
  (500 MB by default, 100 MB to 2 GB), apart from the photo cache; about 1 MB per item with all
  photos, or choose only the first photo.

## 1.7.3 (2026-12-21)
- Dark mode: light boxes that the site shows a moment after the page (such as "Get this item checked
  with Electronics Verification" on item pages) get a dark background too, so their text is
  readable. They were checked once while still hidden and then never again.

## 1.7.2 (2026-12-21)
- Official app's notifications: Vinted's logo no longer comes along. The official app shows it
  when a notification has no photo or avatar; boltV now leaves the picture out then. Item photos
  and avatars still show.

## 1.7.1 (2026-12-21)
- Infinite scroll no longer stops at the first page with page numbers below it. Once the site's
  sign-in token had expired (after the app sat for a while), loading the next page got the site's
  "session refresh" page instead, and the list stayed at its first page. boltV now renews the
  sign-in the way the site does and loads the page again. If the site draws the list again, the
  loaded items come back too. The shoe size filter and Real price had the same problem with their
  look-ups and are fixed too.

## 1.7.0 (2026-12-20)
- New mod, off by default: **Official app's notifications.** If the official Vinted app is installed
  too, its instant notifications show up as boltV's, in the same categories, and a tap opens boltV
  (your inbox for messages, your notifications for everything else). boltV's own check every 30
  minutes stops then, so nothing comes twice. Android's notification access is asked for only when
  you turn the mod on; boltV only looks at the Vinted app's notifications, and turning the mod off
  takes the access away again.

## 1.6.10 (2026-12-20)
- Much faster on long lists. After a long scroll on Home, every change on the page (a tap, a heart,
  a new batch of items) took about 160 ms because of a few of boltV's own style rules; it now takes
  about 5 ms. Cards far off screen are no longer laid out and painted, and boltV's dark-mode checks
  only look at what changed, so scrolling a long feed runs at about twice the frame rate.
- Shoe size filter: a search filtered to one of your brands now uses Vinted's own size filter with
  your sizes (men's and women's), so the results are only your sizes, with no gaps. Change the sizes
  in the Size filter and the mod leaves that search alone.
- Shoe size filter: shoes are no longer held back. Cards in other sizes are hidden, and a shoe that
  turns out to fit is moved to a place below the screen, so nothing appears or disappears where
  you are looking. The "Checking sizes…" note is gone.

## 1.6.9 (2026-12-20)
- Shoe size filter: the list no longer jumps. Nothing below a shoe that is still being checked
  shows until it is, so items only ever appear at the bottom and no shoe can turn up above where
  you have already scrolled. "Checking sizes…" shows at the bottom meanwhile.

## 1.6.8 (2026-12-20)
- Shoe size filter: shoes in other sizes no longer show for a moment before they disappear. New
  cards are checked as the site adds them, before they are drawn; a card whose category is still
  being looked up stays out of sight until it is known, then shows only if it fits. Lookups are
  faster too (two at a time, top of the page first).

## 1.6.7 (2026-12-17)
- Pages scroll again. 1.6.5's guard against sideways panning stopped the site's pages from
  scrolling at all; it is gone (the filter row that caused the panning stays fixed).

## 1.6.6 (2026-12-17)
- Notification categories as in the official app: New messages, New feedback, Reduced items,
  Favourited items, A favourite item is sold, New followers, New items and Other. Each is its own
  Android notification category, so you can turn each off or give it its own sound. Settings →
  Push notifications lists them with On/Off; tap one to change it. The site's notifications are
  sorted into them by their kind (offers and order updates count as messages).

## 1.6.5 (2026-12-16)
- Search results no longer move a little from side to side: the filter row stuck out past the
  screen edges. Pages never pan sideways now, like app screens.

## 1.6.4 (2026-12-16)
- Smoother, checked frame by frame on screen recordings:
  - Opening an item shows the tapped photo at once, sliding in, until the page is there (no blank
    page). Search results and categories show the list's outline while they load.
  - The item page no longer blanks part of itself for a moment after it shows: mods now wait until
    the site's page is ready before they add to it (new `boltv.ready(el)` for mods, see
    docs/MODS.md).
  - Inbox opens at once: it is loaded quietly in the background after start.
  - Opening and leaving an item page no longer squeezes the page while the bottom bar comes or goes.
  - Pages opened from Settings appear over the Settings menu, without Profile or a blank page
    showing first.
  - Dark mode: photos that are still loading show a dark hint of their colour, not a light box.

## 1.6.3 (2026-12-16)
- App shortcuts, as in the official app: long-press the boltV icon for Inbox, Add item and Your
  searches.

## 1.6.2 (2026-12-16)
- Profile like the app's: Balance shows your balance on the right, Settings shows "Action needed"
  when the site asks for something (as the site's own account menu shows them), a Legal
  information row (Impressum, where the site has one) and "Favourite Items" spelled as in the app.
- Settings: a Language row ("Your app's language") showing the site's language; it opens Edit
  profile at its Language field.
- Home: "Shipping fees will be added at checkout" is a bar at the bottom of the screen, as in the
  app, instead of a box above the items.

## 1.6.1 (2026-12-16)
- Settings look like the official app's: the Inter typeface (as in the app), the app's toggles
  and radio buttons, grey group names, dark bands between groups, short values on the right of a
  row, thinner back and chevron icons.
- New Settings menu like the app's (Profile → Settings): Profile details, Account settings,
  Payments, Postage, Security, Push notifications, Email notifications, Dark mode, Privacy
  settings, Log out and the app version. Back on a page opened from it returns to the menu.
- The site's settings pages are laid out like the app's: no second settings menu and phone
  banner on top, full-width groups on the dark band, the app's page titles ("Postage", "Edit
  profile"), and a ✓ in the title bar instead of the Save button at the bottom.
- Dark mode: On, Off or System setting (Settings → Dark mode).
- More colour schemes (boltV settings → Colours): Hot pink, Rose gold, Ruby, Sunset, Amber,
  Gold, Ice, Electric blue, Violet, Pearl and Silver, next to boltV pink and Vinted's teal.
  "Icon matches colours" (on by default) gives the app icon the scheme's colours once you leave
  boltV. Some launchers remove the icon from the home screen when it changes; add it again from
  the app list.

## 1.6.0 (2026-12-15)
- Fix: after signing in (or out), the Profile page and the other open pages kept showing the old
  state until the app was restarted. They follow the change now.
- Real price: new setting "Shipping I use". With "Home delivery", prices use the cheapest shipping
  plus an extra you set ("Home delivery costs more by", + 0.50 to + 7.00), since the site shows
  the home delivery price only at checkout. Those prices are estimates, shown with ≈ and
  "with home delivery".

## 1.5.3 (2026-12-15)
- Search with nothing typed (the keyboard's search button on an empty field) opens all items,
  so you can filter by brand, size and so on from there. Default sizes are set in it too.

## 1.5.2 (2026-12-15)
- Fix: Default sizes only worked for searches typed on the search page. A brand link (for
  example the brand on an item page) starts a new search too and gets your sizes now.

## 1.5.1 (2026-12-15)
- Save photos: the default folder is Download › boltV now (was Pictures › boltV).
- Fix: when a seller made you a lower offer, the item page shows two prices (the offer, and the
  item's price struck through). Real price added them up in its text ("€140.45€140.00 with
  shipping"), and Price history took the offer for a price change, so the price seemed to jump
  back and forth. Real price now uses your offer price; Price history keeps the item's own price
  and mentions the offer. Prices recorded wrongly that way are cleaned up once.
- Price history on item pages is a small table now: the dates and prices seen, with the change
  in % beside each price, and "Now" for the current one.

## 1.5.0 (2026-12-15)
- New mod **Save photos** (on): a save button in the photo viewer saves the photo on screen or all
  photos of the item, as JPEG, to Pictures › boltV or a folder you choose in the mod's settings,
  optionally with a folder per item.
- New mod **Default sizes** (off): pick your women's and men's clothes and shoe sizes, and every
  new search from the search page starts with them set in the site's size filter. Remove or change
  them there and that search stays as you left it; recent searches keep their own filters.
- Official-app look, Inbox tabs and Search page are part of the app now: always on and no longer
  in the mods list.
- Fix: a recent search counted the site's currency parameter as a filter ("1 filter").

## 1.4.9 (2026-12-15)
- Fix: items with more than 5 photos only showed 5 (the last pale, with "+ 6"); the others couldn't
  be seen at all. All photos are in the swipeable strip and the photo viewer now, taken from the
  page's own data.

## 1.4.8 (2026-12-15)
- Fix: the brand on an item page (and brand links in general) opened the site's brand page; it
  now opens the search for that brand, as in the app. A quick filter chip whose filter is set
  (Size, Brand, Condition, Colour, Price) is shown as on.

## 1.4.7 (2026-12-15)
- The addresses without www (vinted.at, …) are back in boltV's supported links, so links written
  that way open in boltV again. Android lists them separately, so the list has 56 entries again.

## 1.4.6 (2026-12-15)
- Android's "Open by default → supported links" list for boltV had every site twice (with and
  without www, 56 entries). Only the www addresses are left (28): shared links use them, and the
  short names only redirect there.

## 1.4.5 (2026-12-15)
- **Pull to refresh on Home:** drag down at the top of the feed; a circle follows your finger, let
  go once it turns pink and Home loads again with new items.
- Fix (dark mode): the loading layer at checkout was still light the first time. It's in the page
  all along and only shown by a class, which wasn't watched; it's dark now before it ever shows.
- Fix (dark mode): the light "You saved … with an offer" bar at checkout is dark now, like other
  boxes that bring their own light colour.

## 1.4.4 (2026-12-15)
- Fix (dark mode): the loading layer at checkout was still light the first time it showed (it fades
  in, and was checked before it had its colour). It's now checked again while it fades in.

## 1.4.3 (2026-12-15)
- Dark mode: the loading placeholders (grey blocks while a page loads, e.g. an item page) were
  light; they're dark now. The light see-through layer over the screen while something loads (e.g.
  checkout after changing the delivery option) is dark as well.
- The logo row no longer flashes at the top while a page loads, and a logo-only row under the
  title bar (checkout) is gone.

## 1.4.2 (2026-12-15)
- Item page: "Item Verification" now sits with "Shop and sell safely" below the seller, as in the
  app, instead of above the title. In dark mode the "Item Verification available" band under the
  photos is grey with white text and the two icons are on dark circles (they were light).

## 1.4.1 (2026-12-15)
- Fix (dark mode): boxes that bring their own light colour (the Showcase and Bump banners on your
  profile, the "Invite friends" banner in search) showed light text on a light box. They now get a
  dark surface with a hint of their colour.

## 1.4.0 (2026-12-15)
- **Search page like the app:** tapping a search field (Home, results, Browse) opens a page of
  its own without the bottom bar: the search field, Items | Members, your recent searches and,
  while typing, the site's own suggestions (the arrow puts one in the field). A search from a
  results page loads there, so Back returns to the earlier results.
- **Recent searches can be deleted:** the × on each one, or "Clear all". They're kept on the
  device per Vinted site (up to 25), and remember the filters you set on the results page.

- New mod **Infinite scroll** (on by default): more items load as you near the end of the list,
  instead of "See more" on Home and page numbers in search and categories. One load at a time and
  only while the end is near; after 10 loads (a setting) a "Show more" button goes on.
- **Swipe between tabs follows your finger:** the page moves with it and the next tab slides in
  beside it; let go past a third of the screen (or flick) to switch, otherwise it slides back.
- Fix: a page could stay stuck halfway after opening it (the page under it showing at the
  side), e.g. in the account settings.
- Fix: "View my listings" on Profile went back to Home. Your profile is now read from the page
  the site already shows (the request the app used before is refused by the site now).

## 1.3.0 (2026-12-15)
- **Add mods in the app:** boltV settings → Mods → "Add a mod from a file" (.zip) or "from a
  folder". Mods you added have "Remove this mod" on their page.
- New mod **Price history** (off by default): notes the prices of the items you see (no extra
  requests) and shows drops: "↓ was €20.00" on cards and the prices with dates on item pages.
- New mod **Keyword mute** (off by default): hides (or fades) items whose title or brand contains
  a word or phrase you choose; `word*` matches the beginning of words. On Home, in search and
  elsewhere, each switchable.
- **Swipe between tabs** (setting, off by default): a quick sideways swipe goes to the next or
  previous tab; parts of pages that scroll sideways (photos, chip rows) keep their own swipe.
- Fix: the **Shoe sizes** mod hid clothes with number sizes (suits, belts, hats, "38"). Item cards
  don't show the category, so an item now only counts as shoes once its category is known: from
  shoe-category pages, from items you opened, or by looking up the cards on screen one at a time
  (a setting, on by default). The men's or women's sizes are used by the item's category.
- "Open other websites in your browser" is on by default.
- Mod settings: new `words` type (a list of typed texts).

## 1.2.0 (2026-12-15)
- **Back keeps the page under it.** Every page you open is its own layer, so Back shows the page
  as you left it (same Home feed, same scroll position) instead of loading new items. Each tab
  keeps its own pages; the pages are restored after Android closes the app in the background.
- **Native full-screen photo viewer** for item photos: uses the whole screen, swipe between
  photos, pinch or double-tap to zoom, swipe down or Back to close.
- **Item page like the app:** 3:4 photos with dots, a top bar over the photo with Back and a menu
  (Share, Report) that turns solid with the title as you scroll, the details in the app's order
  (summary and price, description, seller with a small "Ask seller", buyer protection, postage),
  Member's items | Similar items tabs, and "Vinted protects every purchase" under the buy buttons.
- **Search results like the app:** a Back arrow beside the search field and quick filter chips
  (Size, Brand, Condition, Colour, Price) that open the filter list at that section.
- Other pages (favourites, orders, balance, settings, help, member profiles) get a title bar with
  Back instead of the search field.
- Profile menu like the app: thin outline icons, Personalisation, Cookie settings and Our platform
  rows, and the legal links at the bottom.
- The bottom bar is as tall as the app's (52 dp).
- **Speed and storage** settings: photos are downloaded in parallel by the app (as fast as the
  official app) and kept for the session only by default, deleted when you close the app; or
  keep them on the device (100 MB to 1 GB) or turn the photo cache off. Keep site files between
  sessions (on by default), prepare pages while your finger rests on an item (on by default),
  and clear the cache with the space used shown.
- **Mod settings:** mods can have their own settings pages (switches, choices, chip grids, lists
  with brand search). See docs/MODS.md.
- New mod **Shoe sizes** (off by default): pick your men's and women's shoe sizes, for all brands
  and per brand; shoes in other sizes are hidden (or faded) on Home and, if you want, in search.
  In shoe categories the site's own size filter is preset once, so you can still change it.
- New mod **Real price** (off by default): prices with the cheapest shipping (and the buyer fee)
  added. Item pages are exact; on item cards an estimate from shipping prices seen before is
  marked with ≈ and a dashed underline (tap it for an explanation), or can be looked up exactly.
- **Update check** (off by default, About section): asks GitHub once a day whether there is a
  newer release.
- Versioning: the versionCode grows with every commit, and builds between releases are named
  `1.2.0-dev.N`, so every newer build installs as an update.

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
